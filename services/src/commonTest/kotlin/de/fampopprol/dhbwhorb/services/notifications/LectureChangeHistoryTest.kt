/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.services.notifications

import de.fampopprol.dhbwhorb.data.storage.database.entities.timetable.LectureEventEntity
import de.fampopprol.dhbwhorb.domain.model.TimetableChangeKind
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals

/** Each notification case lands in the history with the fields its screen needs. */
class LectureChangeHistoryTest {

    private val detectedAt = 1_772_614_800_000L
    private val monday10 = LocalDateTime(2026, 3, 9, 10, 0)
    private val monday12 = LocalDateTime(2026, 3, 9, 12, 0)

    private val lecture = LectureEventEntity(
        lectureId = 7,
        shortSubjectName = "MATHE",
        fullSubjectName = "Mathematik 1",
        startTime = monday10,
        endTime = monday12,
        location = "HOR-100",
    )

    @Test
    fun aMove_keepsBothSlots() {
        val change = LectureChange.TimeChange(
            lectureId = 7,
            courseName = "MATHE",
            oldStartTime = LocalDateTime(2026, 3, 6, 8, 0),
            newStartTime = monday10,
            oldEndTime = LocalDateTime(2026, 3, 6, 10, 0),
            newEndTime = monday12,
        ).toTimetableChange(detectedAt)

        assertEquals(TimetableChangeKind.MOVED, change.kind)
        assertEquals(monday10, change.startTime)
        assertEquals(monday12, change.endTime)
        assertEquals(LocalDateTime(2026, 3, 6, 8, 0), change.previousStartTime)
        assertEquals(LocalDateTime(2026, 3, 6, 10, 0), change.previousEndTime)
        assertEquals(detectedAt, change.detectedAtEpochMillis)
    }

    @Test
    fun aRoomChange_keepsBothRooms() {
        val change = LectureChange.LocationChange(7, "MATHE", monday10, "HOR-100", "HOR-200")
            .toTimetableChange(detectedAt)

        assertEquals(TimetableChangeKind.ROOM_CHANGED, change.kind)
        assertEquals("HOR-100", change.previousLocation)
        assertEquals("HOR-200", change.location)
    }

    @Test
    fun aLecturerChange_keepsBothLists() {
        val change = LectureChange.LecturerChange(7, "MATHE", monday10, listOf("Müller"), listOf("Schmidt"))
            .toTimetableChange(detectedAt)

        assertEquals(TimetableChangeKind.LECTURER_CHANGED, change.kind)
        assertEquals(listOf("Müller"), change.previousLecturers)
        assertEquals(listOf("Schmidt"), change.lecturers)
    }

    @Test
    fun anExamChange_isOneKindPerDirection() {
        assertEquals(
            TimetableChangeKind.BECAME_EXAM,
            LectureChange.TypeChange(7, "MATHE", monday10, oldIsTest = false, newIsTest = true).toTimetableChange(detectedAt).kind
        )
        assertEquals(
            TimetableChangeKind.NO_LONGER_EXAM,
            LectureChange.TypeChange(7, "MATHE", monday10, oldIsTest = true, newIsTest = false).toTimetableChange(detectedAt).kind
        )
    }

    @Test
    fun aCancellation_andANewLecture_keepTheirSlotAndRoom() {
        val cancelled = LectureChange.Cancellation(7, "MATHE", lecture).toTimetableChange(detectedAt)
        val cancelledWithoutRoom = LectureChange.Cancellation(8, "MATHE", lecture.copy(location = " ")).toTimetableChange(detectedAt)
        val addedWithRoom = LectureChange.NewLecture(0, "MATHE", lecture).toTimetableChange(detectedAt)
        val added = LectureChange.NewLecture(0, "MATHE", lecture.copy(location = " ")).toTimetableChange(detectedAt)

        assertEquals(TimetableChangeKind.CANCELLED, cancelled.kind)
        assertEquals(monday10, cancelled.startTime)
        assertEquals(monday12, cancelled.endTime)
        assertEquals("HOR-100", cancelled.location)
        assertEquals(null, cancelledWithoutRoom.location, "a blank room is stored as no room")

        assertEquals(TimetableChangeKind.ADDED, addedWithRoom.kind)
        assertEquals("HOR-100", addedWithRoom.location)
        assertEquals(TimetableChangeKind.ADDED, added.kind)
        assertEquals(null, added.location, "a blank room is stored as no room")
    }
}
