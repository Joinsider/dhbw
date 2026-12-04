/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.data.storage.database.dao.timetable

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import de.fampopprol.dhbwhorb.data.storage.database.entities.timetable.TimetableChangeEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TimetableChangeDao {

    /** Newest first; within one check, in the order the check found them. */
    @Query("SELECT * FROM timetable_changes ORDER BY detectedAtMillis DESC, id ASC")
    fun observeAll(): Flow<List<TimetableChangeEntity>>

    @Insert
    suspend fun insertAll(changes: List<TimetableChangeEntity>)

    @Query("UPDATE timetable_changes SET seen = 1 WHERE seen = 0")
    suspend fun markAllSeen()

    @Query("DELETE FROM timetable_changes WHERE detectedAtMillis < :cutoffMillis")
    suspend fun deleteDetectedBefore(cutoffMillis: Long)

    /** Keeps the [keep] newest rows and drops the rest. */
    @Query(
        "DELETE FROM timetable_changes WHERE id NOT IN " +
            "(SELECT id FROM timetable_changes ORDER BY detectedAtMillis DESC, id DESC LIMIT :keep)"
    )
    suspend fun keepNewest(keep: Int)

    @Query("DELETE FROM timetable_changes")
    suspend fun deleteAll()
}
