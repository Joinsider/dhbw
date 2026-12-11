/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.data.storage.database.entities.timetable

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.datetime.LocalDateTime

/**
 * One row of the change history — see [de.fampopprol.dhbwhorb.domain.model.TimetableChange].
 *
 * The lecturer lists are newline-joined: a name never contains a line break, and a type
 * converter for one table's two columns would apply to every `List<String>` in the database.
 * [kind] is the enum's name, so reordering the enum cannot reinterpret stored rows.
 */
@Entity(
    tableName = "timetable_changes",
    indices = [Index(value = ["detectedAtMillis"])]
)
data class TimetableChangeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val detectedAtMillis: Long,
    val kind: String,
    val courseName: String,
    val startTime: LocalDateTime,
    val endTime: LocalDateTime?,
    val previousStartTime: LocalDateTime?,
    val previousEndTime: LocalDateTime?,
    val previousLocation: String?,
    val location: String?,
    val previousLecturers: String,
    val lecturers: String,
    val seen: Boolean,
)
