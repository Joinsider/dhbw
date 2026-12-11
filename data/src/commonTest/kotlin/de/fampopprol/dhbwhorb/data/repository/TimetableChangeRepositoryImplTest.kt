/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.data.repository

import de.fampopprol.dhbwhorb.core.error.AppError
import de.fampopprol.dhbwhorb.core.error.Outcome
import de.fampopprol.dhbwhorb.data.storage.database.entities.timetable.TimetableChangeEntity
import de.fampopprol.dhbwhorb.domain.model.TimetableChange
import de.fampopprol.dhbwhorb.domain.model.TimetableChangeKind
import de.fampopprol.dhbwhorb.testutil.InMemoryTimetableChangeDao
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class TimetableChangeRepositoryImplTest {

    private val now = 1_772_614_800_000L
    private val day = 24L * 60 * 60 * 1000

    private val dao = InMemoryTimetableChangeDao()
    private val repository = TimetableChangeRepositoryImpl(dao = dao, clock = { now })

    private fun lecturerChange(detectedAt: Long = now) = TimetableChange(
        detectedAtEpochMillis = detectedAt,
        kind = TimetableChangeKind.LECTURER_CHANGED,
        courseName = "MATHE",
        startTime = LocalDateTime(2026, 3, 5, 10, 0),
        previousLecturers = listOf("Prof. Dr. Müller"),
        lecturers = listOf("Dr. Schmidt", "Prof. Weber"),
    )

    @Test
    fun aRecordedChange_comesBackAsItWasStored_andUnseen() = runTest {
        val moved = TimetableChange(
            detectedAtEpochMillis = now,
            kind = TimetableChangeKind.MOVED,
            courseName = "PROG",
            startTime = LocalDateTime(2026, 3, 6, 13, 0),
            endTime = LocalDateTime(2026, 3, 6, 15, 30),
            previousStartTime = LocalDateTime(2026, 3, 5, 9, 0),
            previousEndTime = LocalDateTime(2026, 3, 5, 11, 30),
            isSeen = true,
        )

        repository.record(listOf(moved, lecturerChange()))

        val stored = repository.observeChanges().first()
        assertEquals(2, stored.size)
        assertEquals(moved.copy(id = stored[0].id, isSeen = false), stored[0])
        assertEquals(listOf("Dr. Schmidt", "Prof. Weber"), stored[1].lecturers, "lecturer lists survive the round trip")
        assertEquals(listOf("Prof. Dr. Müller"), stored[1].previousLecturers)
    }

    @Test
    fun emptyLecturerLists_stayEmpty() = runTest {
        repository.record(listOf(lecturerChange().copy(previousLecturers = emptyList(), lecturers = emptyList())))

        val stored = repository.observeChanges().first().single()
        assertTrue(stored.previousLecturers.isEmpty())
        assertTrue(stored.lecturers.isEmpty())
    }

    @Test
    fun theNewestCheck_comesFirst() = runTest {
        repository.record(listOf(lecturerChange(detectedAt = now - day)))
        repository.record(listOf(lecturerChange(detectedAt = now)))

        val stored = repository.observeChanges().first()
        assertEquals(listOf(now, now - day), stored.map { it.detectedAtEpochMillis })
    }

    @Test
    fun recording_dropsWhatIsOlderThanTheRetentionWindow() = runTest {
        val tooOld = now - (TimetableChangeRepositoryImpl.RETENTION_DAYS + 1) * day
        val justInside = now - (TimetableChangeRepositoryImpl.RETENTION_DAYS - 1) * day
        dao.insertAll(listOf(entity(tooOld), entity(justInside)))

        repository.record(listOf(lecturerChange()))

        assertEquals(listOf(now, justInside), repository.observeChanges().first().map { it.detectedAtEpochMillis })
    }

    @Test
    fun recording_keepsAtMostTheNewestEntries() = runTest {
        val max = TimetableChangeRepositoryImpl.MAX_ENTRIES
        dao.insertAll((1..max).map { entity(now - it * 1000L) })

        repository.record(listOf(lecturerChange()))

        val stored = repository.observeChanges().first()
        assertEquals(max, stored.size)
        assertEquals(now, stored.first().detectedAtEpochMillis)
        assertEquals(now - (max - 1) * 1000L, stored.last().detectedAtEpochMillis, "the oldest one went")
    }

    @Test
    fun markAllSeen_and_clear_doWhatTheySay() = runTest {
        repository.record(listOf(lecturerChange(), lecturerChange()))

        repository.markAllSeen()
        assertTrue(repository.observeChanges().first().all { it.isSeen })

        repository.clear()
        assertTrue(repository.observeChanges().first().isEmpty())
    }

    @Test
    fun aKindThisBuildDoesNotKnow_isSkipped_notACrash() = runTest {
        dao.insertAll(listOf(entity(now, kind = "SOMETHING_NEWER"), entity(now)))

        assertEquals(1, repository.observeChanges().first().size)
    }

    @Test
    fun aFailingDatabase_isAStorageError() = runTest {
        val broken = object : InMemoryTimetableChangeDao() {
            override suspend fun insertAll(changes: List<TimetableChangeEntity>) = throw IllegalStateException("disk full")
            override suspend fun markAllSeen() = throw IllegalStateException("disk full")
            override suspend fun deleteAll() = throw IllegalStateException("disk full")
        }
        val repo = TimetableChangeRepositoryImpl(broken, clock = { now })

        assertIs<AppError.Storage>(assertIs<Outcome.Err>(repo.record(listOf(lecturerChange()))).error)
        assertIs<AppError.Storage>(assertIs<Outcome.Err>(repo.markAllSeen()).error)
        assertIs<AppError.Storage>(assertIs<Outcome.Err>(repo.clear()).error)
    }

    @Test
    fun recordingAnEmptyList_isOkAndDoesNotTouchTheDatabase() = runTest {
        val strict = object : InMemoryTimetableChangeDao() {
            override suspend fun insertAll(changes: List<TimetableChangeEntity>) = error("must not write")
        }

        val outcome = TimetableChangeRepositoryImpl(strict, clock = { now }).record(emptyList())

        assertIs<Outcome.Ok<Unit>>(outcome)
        assertTrue(strict.rows.isEmpty())
    }

    private fun entity(detectedAt: Long, kind: String = TimetableChangeKind.CANCELLED.name) = TimetableChangeEntity(
        detectedAtMillis = detectedAt,
        kind = kind,
        courseName = "ALT",
        startTime = LocalDateTime(2026, 1, 5, 10, 0),
        endTime = null,
        previousStartTime = null,
        previousEndTime = null,
        previousLocation = null,
        location = null,
        previousLecturers = "",
        lecturers = "",
        seen = true,
    )
}
