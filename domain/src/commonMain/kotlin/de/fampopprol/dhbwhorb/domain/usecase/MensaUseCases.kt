/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.domain.usecase

import de.fampopprol.dhbwhorb.core.error.Outcome
import de.fampopprol.dhbwhorb.domain.mensa.MensaCardBalance
import de.fampopprol.dhbwhorb.domain.mensa.MensaDay
import de.fampopprol.dhbwhorb.domain.mensa.MensaDayPlan
import de.fampopprol.dhbwhorb.domain.repository.MensaCardRepository
import de.fampopprol.dhbwhorb.domain.repository.MensaRepository
import kotlinx.datetime.LocalDate

class GetMensaDays(private val repository: MensaRepository) {
    suspend operator fun invoke(forceRefresh: Boolean = false): Outcome<List<MensaDay>> =
        repository.getAvailableDays(forceRefresh)
}

class GetMensaDayPlan(private val repository: MensaRepository) {
    suspend operator fun invoke(date: LocalDate, forceRefresh: Boolean = false): Outcome<MensaDayPlan> =
        repository.getDayPlan(date, forceRefresh)
}

class GetLastMensaCardBalance(private val repository: MensaCardRepository) {
    suspend operator fun invoke(): MensaCardBalance? = repository.getLastBalance()
}

class SaveMensaCardBalance(private val repository: MensaCardRepository) {
    suspend operator fun invoke(balance: MensaCardBalance) = repository.saveBalance(balance)
}

class ClearMensaCardBalance(private val repository: MensaCardRepository) {
    suspend operator fun invoke() = repository.clearBalance()
}
