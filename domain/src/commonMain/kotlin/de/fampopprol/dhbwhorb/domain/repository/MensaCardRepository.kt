/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.domain.repository

import de.fampopprol.dhbwhorb.domain.mensa.MensaCardBalance

/**
 * Local persistence for the last scanned NFC Mensa card balance.
 */
interface MensaCardRepository {

    suspend fun getLastBalance(): MensaCardBalance?

    suspend fun saveBalance(balance: MensaCardBalance)

    suspend fun clearBalance()
}
