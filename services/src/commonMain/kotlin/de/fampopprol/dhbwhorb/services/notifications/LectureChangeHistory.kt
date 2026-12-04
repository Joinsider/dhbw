/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.services.notifications

import de.fampopprol.dhbwhorb.domain.model.TimetableChange
import de.fampopprol.dhbwhorb.domain.model.TimetableChangeKind

/**
 * The change as the history keeps it: what the notification said, in fields rather than words, so
 * each screen can phrase it in its own language and layout.
 *
 * @param detectedAtEpochMillis when the check that found it ran.
 */
fun LectureChange.toTimetableChange(detectedAtEpochMillis: Long): TimetableChange = when (this) {
    is LectureChange.TimeChange -> TimetableChange(
        detectedAtEpochMillis = detectedAtEpochMillis,
        kind = TimetableChangeKind.MOVED,
        courseName = courseName,
        startTime = newStartTime,
        endTime = newEndTime,
        previousStartTime = oldStartTime,
        previousEndTime = oldEndTime,
    )

    is LectureChange.LocationChange -> TimetableChange(
        detectedAtEpochMillis = detectedAtEpochMillis,
        kind = TimetableChangeKind.ROOM_CHANGED,
        courseName = courseName,
        startTime = occursAt,
        previousLocation = oldLocation,
        location = newLocation,
    )

    is LectureChange.LecturerChange -> TimetableChange(
        detectedAtEpochMillis = detectedAtEpochMillis,
        kind = TimetableChangeKind.LECTURER_CHANGED,
        courseName = courseName,
        startTime = occursAt,
        previousLecturers = oldLecturers,
        lecturers = newLecturers,
    )

    is LectureChange.TypeChange -> TimetableChange(
        detectedAtEpochMillis = detectedAtEpochMillis,
        kind = if (newIsTest) TimetableChangeKind.BECAME_EXAM else TimetableChangeKind.NO_LONGER_EXAM,
        courseName = courseName,
        startTime = occursAt,
    )

    is LectureChange.Cancellation -> TimetableChange(
        detectedAtEpochMillis = detectedAtEpochMillis,
        kind = TimetableChangeKind.CANCELLED,
        courseName = courseName,
        startTime = cancelledLecture.startTime,
        endTime = cancelledLecture.endTime,
        location = cancelledLecture.location.ifBlank { null },
    )

    is LectureChange.NewLecture -> TimetableChange(
        detectedAtEpochMillis = detectedAtEpochMillis,
        kind = TimetableChangeKind.ADDED,
        courseName = courseName,
        startTime = lecture.startTime,
        endTime = lecture.endTime,
        location = lecture.location.ifBlank { null },
    )
}
