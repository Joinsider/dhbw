/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.ui.pages

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import de.fampopprol.dhbwhorb.core.error.Outcome
import de.fampopprol.dhbwhorb.domain.model.TimetableChange
import de.fampopprol.dhbwhorb.domain.model.TimetableChangeKind
import de.fampopprol.dhbwhorb.domain.repository.TimetableChangeRepository
import de.fampopprol.dhbwhorb.domain.usecase.ClearTimetableChanges
import de.fampopprol.dhbwhorb.domain.usecase.MarkTimetableChangesSeen
import de.fampopprol.dhbwhorb.domain.usecase.ObserveTimetableChanges
import de.fampopprol.dhbwhorb.presentation.TestScopes
import de.fampopprol.dhbwhorb.presentation.timetable.changes.TimetableChangesStore
import de.fampopprol.dhbwhorb.resources.Res
import de.fampopprol.dhbwhorb.resources.cancel
import de.fampopprol.dhbwhorb.resources.changes_past
import de.fampopprol.dhbwhorb.testutil.WithTestKoin
import de.fampopprol.dhbwhorb.testutil.fakes.FakeTimetableChangeRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.datetime.LocalDateTime
import org.jetbrains.compose.resources.stringResource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class TimetableChangesPageTest {

    private val detectedAt = 1_772_614_800_000L

    private val roomChange = TimetableChange(
        id = 1,
        detectedAtEpochMillis = detectedAt,
        kind = TimetableChangeKind.ROOM_CHANGED,
        courseName = "Mathematik 1",
        startTime = LocalDateTime(2030, 3, 5, 10, 0),
        previousLocation = "HOR-100",
        location = "HOR-200",
    )

    private val cancellation = TimetableChange(
        id = 2,
        detectedAtEpochMillis = detectedAt,
        kind = TimetableChangeKind.CANCELLED,
        courseName = "Programmieren",
        startTime = LocalDateTime(2030, 3, 6, 13, 0),
        endTime = LocalDateTime(2030, 3, 6, 15, 30),
        isSeen = true,
    )

    private fun store(repository: TimetableChangeRepository) = TimetableChangesStore(
        observeChanges = ObserveTimetableChanges(repository),
        markSeen = MarkTimetableChangesSeen(repository),
        clearChanges = ClearTimetableChanges(repository),
        scope = TestScopes.immediate(),
    )

    @Test
    fun anEmptyHistory_explainsWhatWillAppearHere() = runComposeUiTest {
        setContent { WithTestKoin { TimetableChangesPage(onBack = {}, store = store(FakeTimetableChangeRepository())) } }
        waitForIdle()

        onNodeWithTag("timetableChangesEmpty").assertIsDisplayed()
        assertFailsWith<AssertionError> { onNodeWithTag("timetableChangesClear").assertIsDisplayed() }
    }

    @Test
    fun everyChange_isACard_withItsCourseAndBeforeAndAfter() = runComposeUiTest {
        val repository = FakeTimetableChangeRepository(listOf(roomChange, cancellation))
        setContent { WithTestKoin { TimetableChangesPage(onBack = {}, store = store(repository)) } }
        waitForIdle()

        onNodeWithTag("timetableChange_1").assertIsDisplayed()
        onNodeWithTag("timetableChange_2").assertIsDisplayed()
        onNodeWithText("Mathematik 1").assertIsDisplayed()
        onNodeWithText("HOR-100  →  HOR-200").assertIsDisplayed()
    }

    @Test
    fun opening_marksTheHistorySeen_butStillShowsWhatWasNew() = runComposeUiTest {
        val repository = FakeTimetableChangeRepository(listOf(roomChange, cancellation))
        val store = store(repository)
        setContent { WithTestKoin { TimetableChangesPage(onBack = {}, store = store) } }
        waitForIdle()

        assertTrue(repository.changes.all { it.isSeen }, "opening the history clears the badge")
        assertEquals(setOf(1L), store.state.value.highlightedIds)
    }

    @Test
    fun clearing_asksFirst_thenEmptiesTheHistory() = runComposeUiTest {
        val repository = FakeTimetableChangeRepository(listOf(roomChange))
        setContent { WithTestKoin { TimetableChangesPage(onBack = {}, store = store(repository)) } }
        waitForIdle()

        onNodeWithTag("timetableChangesClear").performClick()
        waitForIdle()
        assertEquals(1, repository.changes.size, "nothing goes before the user confirms")

        onNodeWithTag("timetableChangesClearConfirm").performClick()
        waitForIdle()

        assertTrue(repository.changes.isEmpty())
        onNodeWithTag("timetableChangesEmpty").assertIsDisplayed()
    }

    @Test
    fun back_leavesTheScreen() = runComposeUiTest {
        var left = false
        setContent { WithTestKoin { TimetableChangesPage(onBack = { left = true }, store = store(FakeTimetableChangeRepository())) } }

        onNodeWithTag("timetableChangesBack").performClick()

        assertTrue(left)
    }

    @Test
    fun beforeFirstLoad_rendersNeitherEmptyStateNorList() = runComposeUiTest {
        val pendingRepository = object : TimetableChangeRepository {
            private val updates = MutableSharedFlow<List<TimetableChange>>()
            override fun observeChanges(): Flow<List<TimetableChange>> = updates
            override suspend fun record(changes: List<TimetableChange>) = Outcome.Ok(Unit)
            override suspend fun markAllSeen() = Outcome.Ok(Unit)
            override suspend fun clear() = Outcome.Ok(Unit)
        }

        setContent { WithTestKoin { TimetableChangesPage(onBack = {}, store = store(pendingRepository)) } }
        waitForIdle()

        onNodeWithTag("timetableChangesEmpty").assertDoesNotExist()
        onNodeWithTag("timetableChangesList").assertDoesNotExist()
    }

    @Test
    fun pastLectures_withAndWithoutEndTime_areMarkedAsOver() = runComposeUiTest {
        val pastWithEnd = roomChange.copy(
            id = 3,
            startTime = LocalDateTime(2020, 1, 10, 8, 0),
            endTime = LocalDateTime(2020, 1, 10, 10, 0),
        )
        val pastWithoutEnd = cancellation.copy(
            id = 4,
            startTime = LocalDateTime(2020, 1, 9, 8, 0),
            endTime = null,
        )
        val repository = FakeTimetableChangeRepository(listOf(pastWithEnd, pastWithoutEnd))
        lateinit var pastLabel: String

        setContent {
            WithTestKoin {
                pastLabel = stringResource(Res.string.changes_past)
                TimetableChangesPage(onBack = {}, store = store(repository))
            }
        }
        waitForIdle()

        onNodeWithTag("timetableChange_3").assertIsDisplayed()
        onNodeWithTag("timetableChange_4").assertIsDisplayed()
        onAllNodesWithText(pastLabel).assertCountEquals(2)
    }

    @Test
    fun cancellingClearDialog_keepsTheHistory() = runComposeUiTest {
        val repository = FakeTimetableChangeRepository(listOf(roomChange))
        lateinit var cancelLabel: String

        setContent {
            WithTestKoin {
                cancelLabel = stringResource(Res.string.cancel)
                TimetableChangesPage(onBack = {}, store = store(repository))
            }
        }
        waitForIdle()

        onNodeWithTag("timetableChangesClear").performClick()
        waitForIdle()
        onNodeWithText(cancelLabel).performClick()
        waitForIdle()

        assertEquals(1, repository.changes.size)
        onNodeWithTag("timetableChange_1").assertIsDisplayed()
    }
}
