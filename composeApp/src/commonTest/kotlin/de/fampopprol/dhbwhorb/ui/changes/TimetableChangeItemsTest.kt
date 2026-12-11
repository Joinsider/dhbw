/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.ui.changes

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.runComposeUiTest
import de.fampopprol.dhbwhorb.domain.model.TimetableChange
import de.fampopprol.dhbwhorb.domain.model.TimetableChangeKind
import de.fampopprol.dhbwhorb.resources.Res
import de.fampopprol.dhbwhorb.resources.changes_became_exam_text
import de.fampopprol.dhbwhorb.resources.changes_count
import de.fampopprol.dhbwhorb.resources.changes_count_one
import de.fampopprol.dhbwhorb.resources.changes_date
import de.fampopprol.dhbwhorb.resources.changes_empty_text
import de.fampopprol.dhbwhorb.resources.changes_empty_title
import de.fampopprol.dhbwhorb.resources.changes_kind_added
import de.fampopprol.dhbwhorb.resources.changes_kind_became_exam
import de.fampopprol.dhbwhorb.resources.changes_kind_cancelled
import de.fampopprol.dhbwhorb.resources.changes_kind_lecturer
import de.fampopprol.dhbwhorb.resources.changes_kind_moved
import de.fampopprol.dhbwhorb.resources.changes_kind_no_longer_exam
import de.fampopprol.dhbwhorb.resources.changes_kind_room
import de.fampopprol.dhbwhorb.resources.changes_new_badge
import de.fampopprol.dhbwhorb.resources.changes_no_lecturer
import de.fampopprol.dhbwhorb.resources.changes_no_longer_exam_text
import de.fampopprol.dhbwhorb.resources.changes_no_room
import de.fampopprol.dhbwhorb.resources.changes_past
import de.fampopprol.dhbwhorb.resources.changes_today
import de.fampopprol.dhbwhorb.resources.changes_unknown
import de.fampopprol.dhbwhorb.resources.changes_yesterday
import de.fampopprol.dhbwhorb.ui.schedule.modules.week.getDayName
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import org.jetbrains.compose.resources.stringResource
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class TimetableChangeItemsTest {

    private val detectedAt = 1_772_614_800_000L
    private val timeZone = TimeZone.UTC

    private fun baseChange(
        id: Long,
        kind: TimetableChangeKind,
        courseName: String = "Mathematik 1",
        startTime: LocalDateTime = LocalDateTime(2030, 3, 5, 10, 0),
        endTime: LocalDateTime? = LocalDateTime(2030, 3, 5, 12, 15),
    ) = TimetableChange(
        id = id,
        detectedAtEpochMillis = detectedAt,
        kind = kind,
        courseName = courseName,
        startTime = startTime,
        endTime = endTime,
    )

    @Test
    fun movedCard_showsKnownAndUnknownSlotsAcrossDates() = runComposeUiTest {
        lateinit var kindLabel: String
        lateinit var unknownLabel: String
        lateinit var newBadge: String
        lateinit var pastLabel: String

        val movedSameDay = baseChange(1L, TimetableChangeKind.MOVED).copy(
            previousStartTime = LocalDateTime(2030, 3, 4, 8, 0),
            previousEndTime = LocalDateTime(2030, 3, 4, 9, 30),
        )
        val movedUnknownAndMultiDay = baseChange(
            id = 2L,
            kind = TimetableChangeKind.MOVED,
            courseName = "Programmieren",
            startTime = LocalDateTime(2030, 3, 5, 10, 0),
            endTime = LocalDateTime(2030, 3, 6, 12, 0),
        )
        val movedNoEnd = baseChange(
            id = 3L,
            kind = TimetableChangeKind.MOVED,
            courseName = "Datenbanken",
            endTime = null,
        )

        setContent {
            kindLabel = stringResource(Res.string.changes_kind_moved)
            unknownLabel = stringResource(Res.string.changes_unknown)
            newBadge = stringResource(Res.string.changes_new_badge)
            pastLabel = stringResource(Res.string.changes_past)
            Column {
                TimetableChangeCard(
                    change = movedSameDay,
                    isNew = true,
                    isOver = false,
                    timeZone = timeZone,
                    modifier = Modifier,
                )
                TimetableChangeCard(
                    change = movedUnknownAndMultiDay,
                    isNew = false,
                    isOver = true,
                    timeZone = timeZone,
                )
                TimetableChangeCard(
                    change = movedNoEnd,
                    isNew = false,
                    isOver = false,
                    timeZone = timeZone,
                )
            }
        }
        waitForIdle()

        onNodeWithTag("timetableChange_1").assertIsDisplayed()
        onNodeWithTag("timetableChange_2").assertIsDisplayed()
        onNodeWithTag("timetableChange_3").assertIsDisplayed()
        onAllNodesWithText(newBadge).assertCountEquals(1)
        onAllNodesWithText(pastLabel).assertCountEquals(1)
        onNodeWithText("Programmieren").assertIsDisplayed()
        onNodeWithText("Datenbanken").assertIsDisplayed()
        onAllNodesWithText(kindLabel).assertCountEquals(3)
        onAllNodesWithText(unknownLabel, substring = true).assertCountEquals(2)
    }

    @Test
    fun roomAndLecturerCards_showFallbackWhenMissing() = runComposeUiTest {
        lateinit var noRoom: String
        lateinit var noLecturer: String
        lateinit var roomLabel: String
        lateinit var lecturerLabel: String

        val missingRoom = baseChange(1L, TimetableChangeKind.ROOM_CHANGED, courseName = "Physik").copy(
            previousLocation = null,
            location = "  ",
        )
        val missingLecturer = baseChange(2L, TimetableChangeKind.LECTURER_CHANGED, courseName = "BWL").copy(
            previousLecturers = emptyList(),
            lecturers = listOf("  "),
        )
        val namedLecturer = baseChange(3L, TimetableChangeKind.LECTURER_CHANGED, courseName = "SE").copy(
            previousLecturers = listOf("Prof. A"),
            lecturers = listOf("Prof. B", "Dr. C"),
        )

        setContent {
            noRoom = stringResource(Res.string.changes_no_room)
            noLecturer = stringResource(Res.string.changes_no_lecturer)
            roomLabel = stringResource(Res.string.changes_kind_room)
            lecturerLabel = stringResource(Res.string.changes_kind_lecturer)
            Column {
                TimetableChangeCard(missingRoom, isNew = false, isOver = false, timeZone = timeZone)
                TimetableChangeCard(missingLecturer, isNew = false, isOver = false, timeZone = timeZone)
                TimetableChangeCard(namedLecturer, isNew = false, isOver = false, timeZone = timeZone)
            }
        }
        waitForIdle()

        onNodeWithText(roomLabel).assertIsDisplayed()
        onAllNodesWithText(lecturerLabel).assertCountEquals(2)
        onNodeWithText("$noRoom  →  $noRoom").assertIsDisplayed()
        onNodeWithText("$noLecturer  →  $noLecturer").assertIsDisplayed()
        onNodeWithText("Prof. A  →  Prof. B, Dr. C").assertIsDisplayed()
    }

    @Test
    fun examCards_renderExamStateTransitions() = runComposeUiTest {
        lateinit var becameExamTitle: String
        lateinit var becameExamText: String
        lateinit var noLongerExamTitle: String
        lateinit var noLongerExamText: String

        val becameExam = baseChange(1L, TimetableChangeKind.BECAME_EXAM, courseName = "Recht")
        val noLongerExam = baseChange(2L, TimetableChangeKind.NO_LONGER_EXAM, courseName = "Ethik")

        setContent {
            becameExamTitle = stringResource(Res.string.changes_kind_became_exam)
            becameExamText = stringResource(Res.string.changes_became_exam_text)
            noLongerExamTitle = stringResource(Res.string.changes_kind_no_longer_exam)
            noLongerExamText = stringResource(Res.string.changes_no_longer_exam_text)
            Column {
                TimetableChangeCard(becameExam, isNew = false, isOver = false, timeZone = timeZone)
                TimetableChangeCard(noLongerExam, isNew = false, isOver = false, timeZone = timeZone)
            }
        }
        waitForIdle()

        onNodeWithText(becameExamTitle).assertIsDisplayed()
        onNodeWithText(becameExamText).assertIsDisplayed()
        onNodeWithText(noLongerExamTitle).assertIsDisplayed()
        onNodeWithText(noLongerExamText).assertIsDisplayed()
    }

    @Test
    fun cancelledAndAddedCards_renderWithAndWithoutLocations() = runComposeUiTest {
        lateinit var cancelledTitle: String
        lateinit var addedTitle: String

        val cancelledWithRoom = baseChange(3L, TimetableChangeKind.CANCELLED, courseName = "Web").copy(location = "HOR-301")
        val cancelledBlankRoom = baseChange(4L, TimetableChangeKind.CANCELLED, courseName = "Netz").copy(location = " ")
        val addedWithRoom = baseChange(5L, TimetableChangeKind.ADDED, courseName = "KI").copy(location = "HOR-202")
        val addedNullRoom = baseChange(6L, TimetableChangeKind.ADDED, courseName = "Cloud").copy(location = null)

        setContent {
            cancelledTitle = stringResource(Res.string.changes_kind_cancelled)
            addedTitle = stringResource(Res.string.changes_kind_added)
            Column {
                TimetableChangeCard(cancelledWithRoom, isNew = false, isOver = false, timeZone = timeZone)
                TimetableChangeCard(cancelledBlankRoom, isNew = false, isOver = false, timeZone = timeZone)
                TimetableChangeCard(addedWithRoom, isNew = false, isOver = false, timeZone = timeZone)
                TimetableChangeCard(addedNullRoom, isNew = false, isOver = false, timeZone = timeZone)
            }
        }
        waitForIdle()

        onAllNodesWithText(cancelledTitle).assertCountEquals(2)
        onAllNodesWithText(addedTitle).assertCountEquals(2)
        onNodeWithText("HOR-301").assertIsDisplayed()
        onNodeWithText("HOR-202").assertIsDisplayed()
        onNodeWithTag("timetableChange_4").assertIsDisplayed()
        onNodeWithTag("timetableChange_6").assertIsDisplayed()
    }

    @Test
    fun dayHeader_formatsTodayYesterdayAndOlderDates() = runComposeUiTest {
        val today = LocalDate(2030, 3, 6)
        val yesterday = today.minus(1, DateTimeUnit.DAY)
        val older = LocalDate(2030, 3, 2)

        lateinit var todayLabel: String
        lateinit var yesterdayLabel: String
        lateinit var olderLabel: String
        lateinit var countOne: String
        lateinit var countThree: String

        setContent {
            todayLabel = stringResource(Res.string.changes_today)
            yesterdayLabel = stringResource(Res.string.changes_yesterday)
            olderLabel = stringResource(
                Res.string.changes_date,
                getDayName(older.dayOfWeek, short = false),
                "02",
                "03",
            )
            countOne = stringResource(Res.string.changes_count_one)
            countThree = stringResource(Res.string.changes_count, 3)

            Column {
                TimetableChangeDayHeader(date = today, today = today, count = 1)
                TimetableChangeDayHeader(date = yesterday, today = today, count = 3, modifier = Modifier)
                TimetableChangeDayHeader(date = older, today = today, count = 2)
            }
        }
        waitForIdle()

        onNodeWithText(todayLabel).assertIsDisplayed()
        onNodeWithText(countOne).assertIsDisplayed()
        onNodeWithText(yesterdayLabel).assertIsDisplayed()
        onNodeWithText(countThree).assertIsDisplayed()
        onNodeWithText(olderLabel).assertIsDisplayed()
        assertEquals(DayOfWeek.SATURDAY, older.dayOfWeek)
    }

    @Test
    fun emptyState_displaysTitleAndExplanation() = runComposeUiTest {
        lateinit var emptyTitle: String
        lateinit var emptyText: String

        setContent {
            emptyTitle = stringResource(Res.string.changes_empty_title)
            emptyText = stringResource(Res.string.changes_empty_text)
            TimetableChangesEmpty(modifier = Modifier)
        }
        waitForIdle()

        onNodeWithTag("timetableChangesEmpty").assertIsDisplayed()
        onNodeWithText(emptyTitle).assertIsDisplayed()
        onNodeWithText(emptyText).assertIsDisplayed()
    }
}
