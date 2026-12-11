/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.presentation.timetable.changes

import de.fampopprol.dhbwhorb.core.error.AppError
import de.fampopprol.dhbwhorb.domain.model.TimetableChange
import de.fampopprol.dhbwhorb.domain.model.TimetableChangeKind
import de.fampopprol.dhbwhorb.domain.usecase.ClearTimetableChanges
import de.fampopprol.dhbwhorb.domain.usecase.MarkTimetableChangesSeen
import de.fampopprol.dhbwhorb.domain.usecase.ObserveTimetableChanges
import de.fampopprol.dhbwhorb.presentation.TestScopes
import de.fampopprol.dhbwhorb.testutil.fakes.FakeTimetableChangeRepository
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TimetableChangesStoreTest {

    // 2026-03-04 09:00 UTC and the day before.
    private val wednesday = 1_772_614_800_000L
    private val tuesday = wednesday - 24 * 60 * 60 * 1000

    private fun change(
        id: Long,
        detectedAt: Long = wednesday,
        kind: TimetableChangeKind = TimetableChangeKind.CANCELLED,
        isSeen: Boolean = false,
    ) = TimetableChange(
        id = id,
        detectedAtEpochMillis = detectedAt,
        kind = kind,
        courseName = "MATHE",
        startTime = LocalDateTime(2026, 3, 5, 10, 0),
        isSeen = isSeen,
    )

    private fun store(repository: FakeTimetableChangeRepository) = TimetableChangesStore(
        observeChanges = ObserveTimetableChanges(repository),
        markSeen = MarkTimetableChangesSeen(repository),
        clearChanges = ClearTimetableChanges(repository),
        scope = TestScopes.immediate(),
    )

    @Test
    fun beforeTheWatch_nothingHasLoaded() {
        val store = store(FakeTimetableChangeRepository(listOf(change(1))))

        assertFalse(store.state.value.hasLoaded, "an unread history must not look like an empty one")
        store.close()
    }

    @Test
    fun watch_deliversTheStoredHistory_andFollowsIt() = runTest {
        val repository = FakeTimetableChangeRepository(listOf(change(1)))
        val store = store(repository)

        store.dispatch(TimetableChangesIntent.Watch)
        assertTrue(store.state.value.hasLoaded)
        assertEquals(1, store.state.value.unseenCount)
        assertTrue(store.state.value.isNew(store.state.value.changes.single()), "unseen changes are new even before Opened")

        repository.record(listOf(change(0, kind = TimetableChangeKind.MOVED)))

        assertEquals(2, store.state.value.changes.size, "a background check must show up without a reload")
        assertEquals(2, store.state.value.unseenCount)
        store.close()
    }

    @Test
    fun opened_marksEverythingSeen_butKeepsWhatWasNewHighlighted() = runTest {
        val repository = FakeTimetableChangeRepository(listOf(change(1), change(2, isSeen = true)))
        val store = store(repository)
        store.dispatch(TimetableChangesIntent.Watch)

        store.dispatch(TimetableChangesIntent.Opened)

        val state = store.state.value
        assertEquals(0, state.unseenCount, "opening the history clears the badge")
        assertEquals(setOf(1L), state.highlightedIds)
        assertTrue(state.isNew(state.changes.first { it.id == 1L }))
        assertFalse(state.isNew(state.changes.first { it.id == 2L }))
        assertEquals(1, repository.markAllSeenCalls)
        store.close()
    }

    @Test
    fun closed_dropsTheHighlight_andMarksLateArrivalsSeen() = runTest {
        val repository = FakeTimetableChangeRepository(listOf(change(1)))
        val store = store(repository)
        store.dispatch(TimetableChangesIntent.Watch)
        store.dispatch(TimetableChangesIntent.Opened)
        // Found while the history was open.
        repository.record(listOf(change(0)))

        store.dispatch(TimetableChangesIntent.Closed)

        assertTrue(store.state.value.highlightedIds.isEmpty())
        assertEquals(0, store.state.value.unseenCount)
        store.close()
    }

    @Test
    fun clear_emptiesTheHistory() = runTest {
        val repository = FakeTimetableChangeRepository(listOf(change(1), change(2)))
        val store = store(repository)
        store.dispatch(TimetableChangesIntent.Watch)

        store.dispatch(TimetableChangesIntent.Clear)

        assertTrue(store.state.value.changes.isEmpty())
        assertTrue(store.state.value.hasLoaded)
        store.close()
    }

    @Test
    fun aFailingClear_leavesTheHistoryAlone() = runTest {
        val repository = FakeTimetableChangeRepository(listOf(change(1)))
        val store = store(repository)
        store.dispatch(TimetableChangesIntent.Watch)
        repository.failWith = AppError.Storage("disk full")

        store.dispatch(TimetableChangesIntent.Clear)

        assertEquals(1, store.state.value.changes.size)
        store.close()
    }

    @Test
    fun reducer_aRemovedChange_isNoLongerHighlighted() {
        val opened = TimetableChangesState(changes = listOf(change(1), change(2)), hasLoaded = true, highlightedIds = setOf(1, 2))

        val after = reduceTimetableChanges(opened, TimetableChangesMsg.ChangesLoaded(listOf(change(2, isSeen = true))))

        assertEquals(setOf(2L), after.highlightedIds)
    }

    @Test
    fun groupByDay_groupsByTheDayOfDetection_newestDayFirst() {
        val state = TimetableChangesState(
            changes = listOf(change(1, wednesday), change(2, wednesday), change(3, tuesday)),
            hasLoaded = true,
        )

        val days = state.groupByDay(TimeZone.UTC)

        assertEquals(listOf(LocalDate(2026, 3, 4), LocalDate(2026, 3, 3)), days.map { it.date })
        assertEquals(listOf(1L, 2L), days.first().changes.map { it.id })
        assertEquals(state.groupByDay(TimeZone.currentSystemDefault()), state.days)
    }

    @Test
    fun aFailingMarkSeen_doesNotBreakHighlightOnOpenOrClose() = runTest {
        val repository = FakeTimetableChangeRepository(listOf(change(1)))
        val store = store(repository)
        store.dispatch(TimetableChangesIntent.Watch)
        repository.failWith = AppError.Storage("disk full")

        store.dispatch(TimetableChangesIntent.Opened)
        assertEquals(setOf(1L), store.state.value.highlightedIds)

        store.dispatch(TimetableChangesIntent.Closed)
        assertTrue(store.state.value.highlightedIds.isEmpty())
        store.close()
    }
}
