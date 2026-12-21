/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.services.notifications

import de.fampopprol.dhbwhorb.domain.model.isUnderMaintenance
import de.fampopprol.dhbwhorb.domain.repository.ServiceStatusRepository
import de.fampopprol.dhbwhorb.core.error.AppError
import de.fampopprol.dhbwhorb.core.error.Outcome
import de.fampopprol.dhbwhorb.data.storage.preferences.NotificationPreferencesInteractor
import de.fampopprol.dhbwhorb.domain.model.LectureCheck
import de.fampopprol.dhbwhorb.domain.model.LectureCheckOutcome
import de.fampopprol.dhbwhorb.domain.repository.TimetableChangeRepository
import de.fampopprol.dhbwhorb.services.reminders.LectureReminderPlanner
import de.fampopprol.dhbwhorb.services.widget.WidgetRefresher
import io.github.aakira.napier.Napier
import kotlin.time.Clock

/**
 * One background run: check the preferences, check for changes, tell the user, refresh the widget.
 *
 * The three schedulers call nothing else, so this is where "what a run does" is defined once
 * rather than three times.
 *
 * @param reminders replanned on every run — the timetable it plans from may have moved since the
 *   last one, whether this run finds a change or not.
 * @param changeHistory where every change the user is notified about is kept, so the app can show
 *   it after the notification is gone. Reminders are not changes and are never written there.
 * @param widgetRefresher optional on purpose — a platform without widgets binds nothing, and a
 *   widget that does not refresh must never fail the run.
 * @param serviceStatus whether Dualis is in maintenance; a run during one asks Dualis nothing and
 *   is recorded as [LectureCheckOutcome.MAINTENANCE]. Optional, as for [widgetRefresher].
 * @param clock the time a run is recorded at, as epoch millis; injectable for tests.
 */
class NotificationManager(
    private val monitor: LectureChangeMonitor,
    private val dispatcher: NotificationDispatcher,
    private val preferences: NotificationPreferencesInteractor,
    private val reminders: LectureReminderPlanner,
    private val changeHistory: TimetableChangeRepository,
    private val widgetRefresher: WidgetRefresher? = null,
    private val serviceStatus: ServiceStatusRepository? = null,
    private val clock: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) {
    companion object {
        private const val TAG = "NotificationManager"
    }

    /**
     * Runs one check and records how it ended.
     *
     * Every platform's scheduler goes through here, so this is the one place the "last check"
     * shown in Settings and the menu bar is written. Only a run that actually compared the timetable
     * against Dualis is recorded, successful or not: a run skipped because alerts are off or the
     * permission is missing did no check, and showing it as one would mislead the user. A run that
     * is cancelled part-way is not recorded either, because it did not finish.
     *
     * Returns [Outcome.Ok] both when something was found and when there was nothing to do —
     * including when the user has notifications switched off, which is not a failure. An
     * [Outcome.Err] carries the reason, so a caller can decide whether retrying sooner is worth it.
     */
    suspend fun checkAndNotify(): Outcome<Unit> {
        // Before anything else, and regardless of the change-alert switch: the reminders are a
        // separate setting, and this hourly wake-up is the only thing that keeps them in step with
        // a timetable the user changed by pulling to refresh.
        reminders.reschedule()

        if (!preferences.shouldProcessLectureAlerts()) {
            Napier.d("Lecture alerts are off, skipping the check", tag = TAG)
            return Outcome.Ok(Unit)
        }

        if (!dispatcher.hasPermission()) {
            Napier.w("No notification permission, skipping the check", tag = TAG)
            return Outcome.Ok(Unit)
        }

        // During maintenance a check can only fail, and every login it attempts is one more
        // request against a switched-off server. The reminders above still run: they come from the
        // cache. Ok rather than an error, so the scheduler keeps its normal pace.
        serviceStatus?.refresh()
        if (serviceStatus?.status?.value?.isUnderMaintenance == true) {
            Napier.i("Dualis is in maintenance, skipping the check", tag = TAG)
            preferences.recordLectureCheck(LectureCheck(clock(), LectureCheckOutcome.MAINTENANCE))
            return Outcome.Ok(Unit)
        }

        val outcome: Outcome<Unit> = when (val result = monitor.checkForChanges()) {
            is MonitorResult.Changes -> {
                notify(result.changes)
                remember(result.changes)
                // The timetable in the shared database moved, and the widget reads that database.
                widgetRefresher?.requestRefresh()
                Outcome.Ok(Unit)
            }

            is MonitorResult.NoChanges -> {
                Napier.d("No changes (${result.lecturesChecked} lecture(s) compared)", tag = TAG)
                Outcome.Ok(Unit)
            }

            is MonitorResult.Error -> {
                Napier.e("Lecture check failed: ${result.error}", tag = TAG)
                Outcome.Err(result.error)
            }
        }
        recordLectureCheck(outcome)
        return outcome
    }

    private fun recordLectureCheck(outcome: Outcome<Unit>) {
        preferences.recordLectureCheck(
            LectureCheck(
                epochMillis = clock(),
                outcome = when (outcome) {
                    is Outcome.Ok -> LectureCheckOutcome.SUCCESS
                    is Outcome.Err -> when (outcome.error) {
                        AppError.Offline -> LectureCheckOutcome.OFFLINE
                        AppError.Maintenance -> LectureCheckOutcome.MAINTENANCE
                        else -> LectureCheckOutcome.FAILED
                    }
                },
            )
        )
    }

    /**
     * Keeps [changes] for the change history. A failed write is logged and nothing more: the
     * notification has gone out and the timetable is saved, and failing the run over the history
     * would only make the scheduler retry a check that already succeeded.
     */
    private suspend fun remember(changes: List<LectureChange>) {
        val detectedAt = clock()
        val recorded = changeHistory.record(changes.map { it.toTimetableChange(detectedAt) })
        if (recorded is Outcome.Err) {
            Napier.w("Changes notified but not kept in the history: ${recorded.error}", tag = TAG)
        }
    }

    /**
     * One change is worth spelling out; several are not — six notifications for one timetable
     * update is how an app gets its notifications switched off.
     */
    private suspend fun notify(changes: List<LectureChange>) {
        if (changes.size == 1) {
            val change = changes.first()
            val (title, message) = LectureNotificationTexts.single(change)
            Napier.d("Notifying: $title", tag = TAG)
            dispatcher.showNotification(title, message, change.notificationKey, opensChangeHistory = true)
        } else {
            val (title, message) = LectureNotificationTexts.summary(changes)
            Napier.d("Notifying about ${changes.size} changes: $message", tag = TAG)
            dispatcher.showSummaryNotification(title, message, changes.size)
        }
    }
}
