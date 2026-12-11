/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.domain.usecase

import de.fampopprol.dhbwhorb.core.error.AppError
import de.fampopprol.dhbwhorb.core.error.Outcome
import de.fampopprol.dhbwhorb.domain.model.TimetableChange
import de.fampopprol.dhbwhorb.domain.model.TimetableChangeKind
import de.fampopprol.dhbwhorb.testutil.fakes.FakeTimetableChangeRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class TimetableChangeUseCasesTest {

    private fun change(id: Long, detectedAt: Long = 1_772_614_800_000L, isSeen: Boolean = false) =
        TimetableChange(
            id = id,
            detectedAtEpochMillis = detectedAt,
            kind = TimetableChangeKind.CANCELLED,
            courseName = "MATHE",
            startTime = LocalDateTime(2026, 3, 5, 10, 0),
            isSeen = isSeen,
        )

    @Test
    fun observeTimetableChanges_emitsInitialAndLiveUpdates() = runTest {
        val initial = change(id = 1L, detectedAt = 1_000L)
        val repo = FakeTimetableChangeRepository(initial = listOf(initial))
        val observed = mutableListOf<List<TimetableChange>>()

        val job = launch(UnconfinedTestDispatcher(testScheduler)) {
            ObserveTimetableChanges(repo)().take(2).toList(observed)
        }
        repo.record(listOf(change(id = 0L, detectedAt = 2_000L)))
        job.join()

        assertEquals(2, observed.size)
        assertEquals(listOf(1L), observed[0].map { it.id })
        assertEquals(listOf(2_000L, 1_000L), observed[1].map { it.detectedAtEpochMillis })
    }

    @Test
    fun markTimetableChangesSeen_delegatesAndPropagatesFailures() = runTest {
        val repo = FakeTimetableChangeRepository(initial = listOf(change(id = 1L, isSeen = false)))
        val markSeen = MarkTimetableChangesSeen(repo)

        val ok = markSeen()

        assertIs<Outcome.Ok<Unit>>(ok)
        assertEquals(1, repo.markAllSeenCalls)
        assertTrue(repo.changes.all { it.isSeen })

        repo.failWith = AppError.Storage("db locked")
        val err = markSeen()

        assertEquals(AppError.Storage("db locked"), assertIs<Outcome.Err>(err).error)
        assertEquals(2, repo.markAllSeenCalls)
    }

    @Test
    fun clearTimetableChanges_emptiesHistoryAndPropagatesFailures() = runTest {
        val repo = FakeTimetableChangeRepository(initial = listOf(change(id = 1L)))
        val clear = ClearTimetableChanges(repo)

        val ok = clear()

        assertIs<Outcome.Ok<Unit>>(ok)
        assertTrue(ObserveTimetableChanges(repo)().first().isEmpty())

        repo.failWith = AppError.Storage("disk full")
        val err = clear()

        assertEquals(AppError.Storage("disk full"), assertIs<Outcome.Err>(err).error)
    }
}
