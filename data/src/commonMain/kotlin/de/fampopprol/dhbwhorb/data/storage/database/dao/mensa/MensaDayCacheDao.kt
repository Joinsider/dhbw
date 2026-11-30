/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.data.storage.database.dao.mensa

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import de.fampopprol.dhbwhorb.data.storage.database.entities.mensa.MensaDayCacheEntity

@Dao
interface MensaDayCacheDao {

    @Query("SELECT * FROM mensa_days ORDER BY dateIso ASC")
    suspend fun getAllDays(): List<MensaDayCacheEntity>

    @Query("SELECT * FROM mensa_days WHERE dateIso = :dateIso")
    suspend fun getDay(dateIso: String): MensaDayCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDay(day: MensaDayCacheEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDays(days: List<MensaDayCacheEntity>)

    @Query("DELETE FROM mensa_days WHERE dateIso < :cutoffDateIso")
    suspend fun deleteBefore(cutoffDateIso: String)

    @Query("DELETE FROM mensa_days")
    suspend fun deleteAll()
}
