/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.domain.model

import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TimetableChangeTest {

    private val start = LocalDateTime(2026, 3, 5, 10, 0)

    /**
     * The kind is persisted by its enum name in `timetable_changes` (see TimetableChangeRepositoryImpl).
     * Pinning the entries prevents accidental renames from silently dropping stored history rows.
     */
    @Test
    fun kindNames_areThePersistedFormat() {
        assertEquals(
            listOf(
                "MOVED",
                "ROOM_CHANGED",
                "LECTURER_CHANGED",
                "BECAME_EXAM",
                "NO_LONGER_EXAM",
                "CANCELLED",
                "ADDED",
            ),
            TimetableChangeKind.entries.map { it.name },
        )
    }

    @Test
    fun defaults_leaveOptionalFieldsEmptyAndUnseen() {
        val change = TimetableChange(
            detectedAtEpochMillis = 1_772_614_800_000L,
            kind = TimetableChangeKind.CANCELLED,
            courseName = "MATHE",
            startTime = start,
        )

        assertEquals(0L, change.id)
        assertNull(change.endTime)
        assertNull(change.previousStartTime)
        assertNull(change.previousEndTime)
        assertNull(change.previousLocation)
        assertNull(change.location)
        assertTrue(change.previousLecturers.isEmpty())
        assertTrue(change.lecturers.isEmpty())
        assertFalse(change.isSeen)
    }

    @Test
    fun fullConstruction_preservesEveryFieldAndValueEquality() {
        val end = LocalDateTime(2026, 3, 5, 12, 0)
        val prevStart = LocalDateTime(2026, 3, 4, 8, 0)
        val prevEnd = LocalDateTime(2026, 3, 4, 10, 0)

        val first = TimetableChange(
            id = 42L,
            detectedAtEpochMillis = 1_772_614_800_000L,
            kind = TimetableChangeKind.MOVED,
            courseName = "PROG",
            startTime = start,
            endTime = end,
            previousStartTime = prevStart,
            previousEndTime = prevEnd,
            previousLocation = "HOR-100",
            location = "HOR-200",
            previousLecturers = listOf("Prof. A"),
            lecturers = listOf("Dr. B"),
            isSeen = true,
        )
        val second = first.copy()

        assertEquals(first, second)
        assertEquals(42L, first.id)
        assertEquals(1_772_614_800_000L, first.detectedAtEpochMillis)
        assertEquals(TimetableChangeKind.MOVED, first.kind)
        assertEquals("PROG", first.courseName)
        assertEquals(start, first.startTime)
        assertEquals(end, first.endTime)
        assertEquals(prevStart, first.previousStartTime)
        assertEquals(prevEnd, first.previousEndTime)
        assertEquals("HOR-100", first.previousLocation)
        assertEquals("HOR-200", first.location)
        assertEquals(listOf("Prof. A"), first.previousLecturers)
        assertEquals(listOf("Dr. B"), first.lecturers)
        assertTrue(first.isSeen)
    }
}
