/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.data.storage.database.entities.mensa

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "mensa_days")
data class MensaDayCacheEntity(
    @PrimaryKey val dateIso: String,
    val isClosed: Boolean,
    val mealsJson: String?,
    val fetchedAtTimestamp: Long,
    val daysIndexFetchedAt: Long
)
