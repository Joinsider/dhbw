/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.services.notifications

import de.fampopprol.dhbwhorb.core.error.AppError
import de.fampopprol.dhbwhorb.core.error.Outcome
import de.fampopprol.dhbwhorb.data.dualis.remote.DualisApiClient
import de.fampopprol.dhbwhorb.data.dualis.remote.services.AuthenticationService
import de.fampopprol.dhbwhorb.data.dualis.remote.services.DualisLectureService
import de.fampopprol.dhbwhorb.data.dualis.remote.services.DualisPageGateway
import de.fampopprol.dhbwhorb.data.dualis.remote.session.ReAuthenticator
import de.fampopprol.dhbwhorb.data.dualis.remote.session.SessionManager
import de.fampopprol.dhbwhorb.data.storage.credentials.FakeSecureStorage
import de.fampopprol.dhbwhorb.data.storage.credentials.SecureStorageInterface
import de.fampopprol.dhbwhorb.data.storage.database.dao.SyncMetadataDao
import de.fampopprol.dhbwhorb.data.storage.database.entities.SyncMetadataEntity
import de.fampopprol.dhbwhorb.data.storage.database.entities.timetable.LectureEventEntity
import de.fampopprol.dhbwhorb.data.storage.preferences.NotificationPreferences
import de.fampopprol.dhbwhorb.data.storage.preferences.NotificationPreferencesInteractor
import de.fampopprol.dhbwhorb.data.storage.settings.SettingsStorage
import de.fampopprol.dhbwhorb.domain.model.LectureCheck
import de.fampopprol.dhbwhorb.domain.model.LectureCheckOutcome
import de.fampopprol.dhbwhorb.domain.model.ServiceStatus
import de.fampopprol.dhbwhorb.domain.model.TimetableChangeKind
import de.fampopprol.dhbwhorb.services.reminders.LectureReminder
import de.fampopprol.dhbwhorb.services.reminders.LectureReminderPlanner
import de.fampopprol.dhbwhorb.services.reminders.LectureReminderScheduler
import de.fampopprol.dhbwhorb.testutil.MockAppDatabase
import de.fampopprol.dhbwhorb.testutil.MockLectureEventDao
import de.fampopprol.dhbwhorb.testutil.TestPlatformSettings
import de.fampopprol.dhbwhorb.testutil.fakes.FakeServiceStatusRepository
import de.fampopprol.dhbwhorb.testutil.fakes.FakeTimetableChangeRepository
import io.ktor.client.HttpClient
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * [NotificationManager] wires four collaborators together; the interesting behaviour is which of
 * them get called for a given combination of preferences, permission and monitoring outcome - not
 * any parsing or matching logic of its own, which is what [LectureChangeMonitorTest] already covers.
 */
class NotificationManagerTest {

    // Wednesday, so the current-week check and the "is a sweep due" check both have a fixed answer.
    private val now = LocalDateTime(2026, 3, 4, 9, 0)

    private class NoOpSecureStorage : SecureStorageInterface {
        override fun setString(key: String, value: String) {}
        override fun getString(key: String, defaultValue: String): String = defaultValue
        override fun remove(key: String) {}
        override fun clear() {}
    }

    /** A [SyncMetadataDao] that never remembers a previous sweep, so a future sweep is always due. */
    private class InMemorySyncMetadataDao : SyncMetadataDao {
        private val entries = mutableMapOf<String, SyncMetadataEntity>()
        override suspend fun insert(syncMetadataEntity: SyncMetadataEntity) {
            entries[syncMetadataEntity.key] = syncMetadataEntity
        }
        override suspend fun insertAll(syncMetadataEntities: List<SyncMetadataEntity>) =
            syncMetadataEntities.forEach { insert(it) }
        override suspend fun update(syncMetadataEntity: SyncMetadataEntity) = insert(syncMetadataEntity)
        override suspend fun delete(syncMetadataEntity: SyncMetadataEntity) {
            entries.remove(syncMetadataEntity.key)
        }
        override suspend fun getSyncMetadata(key: String): SyncMetadataEntity? = entries[key]
        override suspend fun clearAllSyncMetadata() = entries.clear()
        override suspend fun getAllSyncMetadata(): List<SyncMetadataEntity> = entries.values.toList()
        override suspend fun deleteByKey(key: String) {
            entries.remove(key)
        }
    }

    /**
     * A [DualisLectureService] whose three network-facing methods are replaced outright - the
     * constructor dependencies below are never exercised, only type-checked.
     */
    private class FakeLectureService(
        private val currentWeekLectures: List<LectureEventEntity> = emptyList(),
        private val failWithError: AppError? = null,
    ) : DualisLectureService(
        apiClient = apiClient,
        sessionManager = sessionManager,
        gateway = DualisPageGateway(apiClient, sessionManager, ReAuthenticator(sessionManager, authService)),
        lectureEventDao = database.lectureDao(),
        lecturerDao = database.lecturerDao(),
        lectureLecturerCrossRefDao = database.lectureLecturerCrossRefDao(),
    ) {
        override suspend fun getWeeklyLecturesForWeek(
            start: LocalDateTime,
            end: LocalDateTime
        ): Outcome<List<LectureEventEntity>> {
            failWithError?.let { return Outcome.Err(it) }
            // Only the current week (the one `now` falls in) carries lectures; every future week
            // the sweep asks about comes back empty, so it is seeded without producing a change.
            return Outcome.Ok(if (start.month == LocalDateTime(2026, 3, 4, 0, 0).month && start.day <= 4) currentWeekLectures else emptyList())
        }

        override suspend fun getWeeklySkeletonForWeek(
            start: LocalDateTime,
            end: LocalDateTime
        ): Outcome<List<LectureEventEntity>> = Outcome.Ok(emptyList())

        override suspend fun saveLecturesToDatabase(
            lectures: List<LectureEventEntity>,
            weekStart: LocalDateTime,
            weekEnd: LocalDateTime
        ): Outcome<List<LectureEventEntity>> = Outcome.Ok(lectures)

        companion object {
            private val httpClient = HttpClient { }
            private val sessionManager = SessionManager(FakeSecureStorage())
            private val apiClient = DualisApiClient(httpClient)
            private val authService = AuthenticationService(sessionManager, httpClient)
            private val database = MockAppDatabase()
        }
    }

    private class RecordingNotificationDispatcher(
        private val permission: Boolean = true,
    ) : NotificationDispatcher {
        var singleNotifications = mutableListOf<Triple<String, String, String>>()
        var summaryNotifications = mutableListOf<Triple<String, String, Int>>()

        override suspend fun requestPermission(): Boolean = permission
        override suspend fun hasPermission(): Boolean = permission
        val opensChangeHistory = mutableListOf<Boolean>()

        override suspend fun showNotification(
            title: String,
            message: String,
            notificationKey: String,
            opensChangeHistory: Boolean,
        ) {
            singleNotifications += Triple(title, message, notificationKey)
            this.opensChangeHistory += opensChangeHistory
        }
        override suspend fun showSummaryNotification(title: String, message: String, changeCount: Int) {
            summaryNotifications += Triple(title, message, changeCount)
        }
    }

    private class RecordingLectureReminderScheduler : LectureReminderScheduler {
        var replaceAllCallCount = 0
        var lastReminders: List<LectureReminder> = emptyList()
        override suspend fun replaceAll(reminders: List<LectureReminder>) {
            replaceAllCallCount++
            lastReminders = reminders
        }
        override suspend fun add(reminder: LectureReminder) = Unit
        override fun firesExactly(): Boolean = true
    }

    private lateinit var preferences: NotificationPreferences
    private lateinit var preferencesInteractor: NotificationPreferencesInteractor
    private lateinit var reminderScheduler: RecordingLectureReminderScheduler
    private lateinit var reminderPlanner: LectureReminderPlanner
    private lateinit var changeHistory: FakeTimetableChangeRepository

    @BeforeTest
    fun setup() {
        val settingsStorage = SettingsStorage(TestPlatformSettings(), NoOpSecureStorage())
        preferences = NotificationPreferences(settingsStorage)
        preferencesInteractor = NotificationPreferencesInteractor(preferences)
        reminderScheduler = RecordingLectureReminderScheduler()
        changeHistory = FakeTimetableChangeRepository()
        reminderPlanner = LectureReminderPlanner(
            lectureEventDao = MockLectureEventDao(),
            preferences = preferencesInteractor,
            scheduler = reminderScheduler,
            clock = { now },
        )
    }

    private fun monitor(
        currentWeekLectures: List<LectureEventEntity> = emptyList(),
        failWithError: AppError? = null,
    ) = LectureChangeMonitor(
        dualisLectureServiceFactory = { FakeLectureService(currentWeekLectures, failWithError) },
        lectureEventDao = MockLectureEventDao(),
        syncMetadataDao = InMemorySyncMetadataDao(),
        clock = { now },
    )

    private fun manager(
        dispatcher: RecordingNotificationDispatcher = RecordingNotificationDispatcher(),
        currentWeekLectures: List<LectureEventEntity> = emptyList(),
        failWithError: AppError? = null,
        widgetRefresher: (() -> Unit)? = null,
    ) = NotificationManager(
        monitor = monitor(currentWeekLectures, failWithError),
        dispatcher = dispatcher,
        preferences = preferencesInteractor,
        reminders = reminderPlanner,
        changeHistory = changeHistory,
        widgetRefresher = widgetRefresher?.let { refresh -> de.fampopprol.dhbwhorb.services.widget.WidgetRefresher { refresh() } },
        clock = { recordedAt },
    )

    private val recordedAt = 1_772_614_800_000L

    @Test
    fun checkAndNotify_lectureAlertsOff_skipsTheCheckEntirely() = runTest {
        preferences.setNotificationsEnabled(false)
        preferencesInteractor.refresh()
        val dispatcher = RecordingNotificationDispatcher()

        val result = manager(dispatcher).checkAndNotify()

        assertIs<Outcome.Ok<Unit>>(result)
        assertTrue(dispatcher.singleNotifications.isEmpty())
        assertTrue(dispatcher.summaryNotifications.isEmpty())
    }

    @Test
    fun checkAndNotify_alwaysReschedulesReminders_evenWhenAlertsAreOff() = runTest {
        preferences.setNotificationsEnabled(false)
        preferencesInteractor.refresh()

        manager().checkAndNotify()

        assertEquals(1, reminderScheduler.replaceAllCallCount, "reminders are a separate setting from change alerts")
    }

    @Test
    fun checkAndNotify_noPermission_skipsTheCheck() = runTest {
        preferences.setNotificationsEnabled(true)
        preferences.setLectureAlertsEnabled(true)
        preferencesInteractor.refresh()
        val dispatcher = RecordingNotificationDispatcher(permission = false)

        val result = manager(dispatcher).checkAndNotify()

        assertIs<Outcome.Ok<Unit>>(result)
        assertTrue(dispatcher.singleNotifications.isEmpty())
    }

    @Test
    fun checkAndNotify_noChanges_notifiesNothing() = runTest {
        preferences.setNotificationsEnabled(true)
        preferences.setLectureAlertsEnabled(true)
        preferencesInteractor.refresh()
        val dispatcher = RecordingNotificationDispatcher()

        val result = manager(dispatcher).checkAndNotify()

        assertIs<Outcome.Ok<Unit>>(result)
        assertTrue(dispatcher.singleNotifications.isEmpty())
        assertTrue(dispatcher.summaryNotifications.isEmpty())
    }

    @Test
    fun checkAndNotify_oneNewLecture_showsASingleNotification() = runTest {
        preferences.setNotificationsEnabled(true)
        preferences.setLectureAlertsEnabled(true)
        preferencesInteractor.refresh()
        val dispatcher = RecordingNotificationDispatcher()
        val newLecture = LectureEventEntity(
            lectureId = 1,
            shortSubjectName = "MATHE",
            fullSubjectName = "Mathematik 1",
            startTime = LocalDateTime(2026, 3, 4, 10, 0),
            endTime = LocalDateTime(2026, 3, 4, 11, 30),
            location = "HOR-100",
        )
        var widgetRefreshed = false

        val result = manager(
            dispatcher,
            currentWeekLectures = listOf(newLecture),
            widgetRefresher = { widgetRefreshed = true },
        ).checkAndNotify()

        assertIs<Outcome.Ok<Unit>>(result)
        assertEquals(1, dispatcher.singleNotifications.size)
        assertEquals(listOf(true), dispatcher.opensChangeHistory, "a tap on a change opens the history")
        assertTrue(dispatcher.summaryNotifications.isEmpty())
        assertTrue(widgetRefreshed, "the cache moved, so the widget must be told to refresh")
    }

    @Test
    fun checkAndNotify_severalNewLectures_showsOneSummaryNotificationInstead() = runTest {
        preferences.setNotificationsEnabled(true)
        preferences.setLectureAlertsEnabled(true)
        preferencesInteractor.refresh()
        val dispatcher = RecordingNotificationDispatcher()
        val newLectures = listOf(
            LectureEventEntity(
                lectureId = 1,
                shortSubjectName = "MATHE",
                fullSubjectName = "Mathematik 1",
                startTime = LocalDateTime(2026, 3, 4, 10, 0),
                endTime = LocalDateTime(2026, 3, 4, 11, 30),
                location = "HOR-100",
            ),
            LectureEventEntity(
                lectureId = 2,
                shortSubjectName = "PROG",
                fullSubjectName = "Programmieren 1",
                startTime = LocalDateTime(2026, 3, 4, 13, 0),
                endTime = LocalDateTime(2026, 3, 4, 14, 30),
                location = "HOR-200",
            ),
        )

        val result = manager(dispatcher, currentWeekLectures = newLectures).checkAndNotify()

        assertIs<Outcome.Ok<Unit>>(result)
        assertTrue(dispatcher.singleNotifications.isEmpty(), "several changes must not fire one notification each")
        assertEquals(1, dispatcher.summaryNotifications.size)
        assertEquals(2, dispatcher.summaryNotifications.single().third)
    }

    @Test
    fun checkAndNotify_monitorFails_propagatesTheError() = runTest {
        preferences.setNotificationsEnabled(true)
        preferences.setLectureAlertsEnabled(true)
        preferencesInteractor.refresh()
        val dispatcher = RecordingNotificationDispatcher()

        val result = manager(dispatcher, failWithError = AppError.Offline).checkAndNotify()

        val error = assertIs<Outcome.Err>(result).error
        assertEquals(AppError.Offline, error)
        assertTrue(dispatcher.singleNotifications.isEmpty())
    }

    @Test
    fun checkAndNotify_recordsAFinishedCheck_withItsTimeAndOutcome() = runTest {
        preferences.setNotificationsEnabled(true)
        preferences.setLectureAlertsEnabled(true)
        preferencesInteractor.refresh()
        assertEquals(null, preferencesInteractor.lastLectureCheck.value)

        manager().checkAndNotify()

        assertEquals(LectureCheck(recordedAt, LectureCheckOutcome.SUCCESS), preferencesInteractor.lastLectureCheck.value)
    }

    @Test
    fun checkAndNotify_aSkippedRun_isNotRecorded() = runTest {
        preferences.setNotificationsEnabled(false)
        preferencesInteractor.refresh()

        manager().checkAndNotify()

        assertEquals(null, preferencesInteractor.lastLectureCheck.value, "a run that compared nothing is not a check")
    }

    @Test
    fun checkAndNotify_noPermission_isNotRecorded() = runTest {
        preferences.setNotificationsEnabled(true)
        preferences.setLectureAlertsEnabled(true)
        preferencesInteractor.refresh()

        manager(RecordingNotificationDispatcher(permission = false)).checkAndNotify()

        assertEquals(null, preferencesInteractor.lastLectureCheck.value)
    }

    @Test
    fun checkAndNotify_recordsAnOfflineFailure_asOffline() = runTest {
        preferences.setNotificationsEnabled(true)
        preferences.setLectureAlertsEnabled(true)
        preferencesInteractor.refresh()

        val result = manager(failWithError = AppError.Offline).checkAndNotify()

        assertIs<Outcome.Err>(result)
        assertEquals(LectureCheckOutcome.OFFLINE, preferencesInteractor.lastLectureCheck.value?.outcome)
    }

    @Test
    fun checkAndNotify_recordsAnyOtherFailure_asFailed() = runTest {
        preferences.setNotificationsEnabled(true)
        preferences.setLectureAlertsEnabled(true)
        preferencesInteractor.refresh()

        manager(failWithError = AppError.SessionExpired).checkAndNotify()

        assertEquals(LectureCheckOutcome.FAILED, preferencesInteractor.lastLectureCheck.value?.outcome)
    }

    @Test
    fun lastLectureCheck_survivesAnInteractorRestart() = runTest {
        preferences.setNotificationsEnabled(true)
        preferences.setLectureAlertsEnabled(true)
        preferencesInteractor.refresh()
        manager().checkAndNotify()

        // A fresh interactor over the same storage is what the app builds on the next launch.
        val afterRestart = NotificationPreferencesInteractor(preferences)

        assertEquals(LectureCheck(recordedAt, LectureCheckOutcome.SUCCESS), afterRestart.lastLectureCheck.value)
    }

    // ── Change history ──────────────────────────────────────────────────────────────────────

    private val twoNewLectures = listOf(
        LectureEventEntity(
            lectureId = 1,
            shortSubjectName = "MATHE",
            fullSubjectName = "Mathematik 1",
            startTime = LocalDateTime(2026, 3, 4, 10, 0),
            endTime = LocalDateTime(2026, 3, 4, 11, 30),
            location = "HOR-100",
        ),
        LectureEventEntity(
            lectureId = 2,
            shortSubjectName = "PROG",
            fullSubjectName = "Programmieren 1",
            startTime = LocalDateTime(2026, 3, 4, 13, 0),
            endTime = LocalDateTime(2026, 3, 4, 14, 30),
            location = "",
        ),
    )

    private fun alertsOn() {
        preferences.setNotificationsEnabled(true)
        preferences.setLectureAlertsEnabled(true)
        preferencesInteractor.refresh()
    }

    @Test
    fun checkAndNotify_keepsEveryNotifiedChange_inTheHistory() = runTest {
        alertsOn()

        manager(currentWeekLectures = twoNewLectures).checkAndNotify()

        // One summary notification, but the history holds each change on its own.
        val stored = changeHistory.changes
        assertEquals(2, stored.size)
        assertTrue(stored.all { it.kind == TimetableChangeKind.ADDED })
        assertTrue(stored.all { it.detectedAtEpochMillis == recordedAt }, "the check's time is what the history groups by")
        assertTrue(stored.none { it.isSeen })
        assertEquals(setOf("MATHE", "PROG"), stored.map { it.courseName }.toSet())
        assertEquals("HOR-100", stored.first { it.courseName == "MATHE" }.location)
        assertEquals(null, stored.first { it.courseName == "PROG" }.location, "a blank room is no room")
    }

    @Test
    fun checkAndNotify_noChanges_keepsNothing() = runTest {
        alertsOn()

        manager().checkAndNotify()

        assertTrue(changeHistory.changes.isEmpty())
    }

    @Test
    fun checkAndNotify_alertsOff_keepsNothing() = runTest {
        preferences.setNotificationsEnabled(false)
        preferencesInteractor.refresh()

        manager(currentWeekLectures = twoNewLectures).checkAndNotify()

        assertTrue(changeHistory.changes.isEmpty(), "only what the user was notified about belongs in the history")
    }

    @Test
    fun checkAndNotify_aHistoryThatCannotBeWritten_doesNotFailTheRun() = runTest {
        alertsOn()
        changeHistory.failWith = AppError.Storage("disk full")
        val dispatcher = RecordingNotificationDispatcher()

        val result = manager(dispatcher, currentWeekLectures = twoNewLectures).checkAndNotify()

        assertIs<Outcome.Ok<Unit>>(result)
        assertEquals(1, dispatcher.summaryNotifications.size, "the notification still goes out")
    }

    @Test
    fun theReminderPath_neverWritesToTheHistory() = runTest {
        alertsOn()
        preferences.setReminderLeadMinutes(15)
        preferencesInteractor.refresh()

        manager().checkAndNotify()

        assertEquals(1, reminderScheduler.replaceAllCallCount)
        assertTrue(changeHistory.changes.isEmpty(), "a reminder is not a change")
    }

    /** Runs one check with the given maintenance answer; returns how often the lecture monitor was used. */
    private suspend fun checkWhileDualisIs(status: ServiceStatus): Pair<Int, FakeServiceStatusRepository> {
        preferences.setNotificationsEnabled(true)
        preferences.setLectureAlertsEnabled(true)
        preferencesInteractor.refresh()
        val serviceStatus = FakeServiceStatusRepository(status)
        var monitorUses = 0
        val lectureMonitor = LectureChangeMonitor(
            dualisLectureServiceFactory = {
                monitorUses++
                FakeLectureService()
            },
            lectureEventDao = MockLectureEventDao(),
            syncMetadataDao = InMemorySyncMetadataDao(),
            clock = { now },
        )
        val manager = NotificationManager(
            monitor = lectureMonitor,
            dispatcher = RecordingNotificationDispatcher(),
            preferences = preferencesInteractor,
            reminders = reminderPlanner,
            changeHistory = changeHistory,
            serviceStatus = serviceStatus,
            clock = { recordedAt },
        )

        val result = manager.checkAndNotify()

        assertIs<Outcome.Ok<Unit>>(result)
        return monitorUses to serviceStatus
    }

    @Test
    fun checkAndNotify_duringMaintenance_doesNotTouchTheLectureMonitor_andRecordsMaintenance() = runTest {
        val (monitorUses, serviceStatus) = checkWhileDualisIs(
            ServiceStatus.Maintenance(untilEpochMillis = null, message = null, detected = true)
        )

        assertEquals(0, monitorUses, "a check during maintenance asks Dualis nothing")
        assertEquals(1, serviceStatus.refreshes.size, "the flag is consulted once per run")
        assertEquals(LectureCheckOutcome.MAINTENANCE, preferencesInteractor.lastLectureCheck.value?.outcome)
    }

    @Test
    fun checkAndNotify_outsideMaintenance_runsTheLectureMonitor() = runTest {
        val (monitorUses, _) = checkWhileDualisIs(ServiceStatus.Available)

        assertEquals(1, monitorUses, "the control: without maintenance the monitor does run")
    }
}
