/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.data.repository

import de.fampopprol.dhbwhorb.data.storage.settings.PlatformSettings
import de.fampopprol.dhbwhorb.domain.mensa.MensaCardBalance
import de.fampopprol.dhbwhorb.domain.repository.MensaCardRepository
import kotlinx.datetime.LocalDateTime

/**
 * Stores the most recently scanned Mensa card balance in [PlatformSettings].
 *
 * Cleared on logout because [MensaCardBalance.cardId] is derived from the student's physical card
 * UID.
 */
class MensaCardRepositoryImpl(
    private val settings: PlatformSettings
) : MensaCardRepository {

    override suspend fun getLastBalance(): MensaCardBalance? {
        val cardId = settings.getStringOrNull(KEY_CARD_ID) ?: return null
        val balanceMilli = settings.getStringOrNull(KEY_BALANCE_MILLI)?.toIntOrNull() ?: return null
        val scannedAtRaw = settings.getStringOrNull(KEY_SCANNED_AT) ?: return null
        val scannedAt = runCatching { LocalDateTime.parse(scannedAtRaw) }.getOrNull() ?: return null
        val lastTxMilli = settings.getStringOrNull(KEY_LAST_TX_MILLI)?.toIntOrNull()
        return MensaCardBalance(
            cardId = cardId,
            balanceMilliEuro = balanceMilli,
            lastTransactionMilliEuro = lastTxMilli,
            scannedAt = scannedAt
        )
    }

    override suspend fun saveBalance(balance: MensaCardBalance) {
        settings.setString(KEY_CARD_ID, balance.cardId)
        settings.setString(KEY_BALANCE_MILLI, balance.balanceMilliEuro.toString())
        if (balance.lastTransactionMilliEuro != null) {
            settings.setString(KEY_LAST_TX_MILLI, balance.lastTransactionMilliEuro.toString())
        } else {
            settings.remove(KEY_LAST_TX_MILLI)
        }
        settings.setString(KEY_SCANNED_AT, balance.scannedAt.toString())
    }

    override suspend fun clearBalance() {
        settings.remove(KEY_CARD_ID)
        settings.remove(KEY_BALANCE_MILLI)
        settings.remove(KEY_LAST_TX_MILLI)
        settings.remove(KEY_SCANNED_AT)
    }

    private companion object {
        const val KEY_CARD_ID = "mensa_card_id"
        const val KEY_BALANCE_MILLI = "mensa_card_balance_milli"
        const val KEY_LAST_TX_MILLI = "mensa_card_last_tx_milli"
        const val KEY_SCANNED_AT = "mensa_card_scanned_at"
    }
}
