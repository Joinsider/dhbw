/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.domain.repository

import de.fampopprol.dhbwhorb.core.error.Outcome
import de.fampopprol.dhbwhorb.domain.mensa.MensaDay
import de.fampopprol.dhbwhorb.domain.mensa.MensaDayPlan
import kotlinx.datetime.LocalDate

/**
 * Provides OpenMensa meal plans and operating days for Campus Horb.
 */
interface MensaRepository {

    suspend fun getAvailableDays(forceRefresh: Boolean = false): Outcome<List<MensaDay>>

    suspend fun getDayPlan(date: LocalDate, forceRefresh: Boolean = false): Outcome<MensaDayPlan>

    suspend fun clearCache()
}
