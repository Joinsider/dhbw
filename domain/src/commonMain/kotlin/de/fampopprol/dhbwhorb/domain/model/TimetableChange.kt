/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.domain.model

import kotlinx.datetime.LocalDateTime

/**
 * What kind of change the background check found.
 *
 * One case per notification wording, so the change history can say exactly what the notification
 * said — an exam that became a lecture again is its own case rather than a flag on a shared one.
 */
enum class TimetableChangeKind {
    MOVED,
    ROOM_CHANGED,
    LECTURER_CHANGED,
    BECAME_EXAM,
    NO_LONGER_EXAM,
    CANCELLED,
    ADDED,
}

/**
 * One change the background check notified the user about, as the change history keeps it.
 *
 * Flat rather than a sealed hierarchy: it is stored in one table and read by Swift, where a Kotlin
 * enum can be switched over but a sealed class can only be matched with `is`. The fields that do
 * not apply to a [kind] stay null or empty.
 *
 * @param detectedAtEpochMillis when the check that found it ran — what the history groups by.
 * @param startTime when the lecture takes place: for [TimetableChangeKind.MOVED] the new slot,
 *   for [TimetableChangeKind.CANCELLED] the slot that is gone.
 * @param endTime the end of that slot, where the change knew it.
 * @param previousStartTime where a moved lecture used to start; only for [TimetableChangeKind.MOVED].
 * @param previousEndTime where a moved lecture used to end; only for [TimetableChangeKind.MOVED].
 * @param previousLocation the old room; only for [TimetableChangeKind.ROOM_CHANGED].
 * @param location the room now, or the room of a cancelled or added lecture.
 * @param previousLecturers who used to teach it; only for [TimetableChangeKind.LECTURER_CHANGED].
 * @param lecturers who teaches it now; only for [TimetableChangeKind.LECTURER_CHANGED].
 * @param isSeen whether the history has been opened since this change arrived.
 */
data class TimetableChange(
    val id: Long = 0,
    val detectedAtEpochMillis: Long,
    val kind: TimetableChangeKind,
    val courseName: String,
    val startTime: LocalDateTime,
    val endTime: LocalDateTime? = null,
    val previousStartTime: LocalDateTime? = null,
    val previousEndTime: LocalDateTime? = null,
    val previousLocation: String? = null,
    val location: String? = null,
    val previousLecturers: List<String> = emptyList(),
    val lecturers: List<String> = emptyList(),
    val isSeen: Boolean = false,
)
