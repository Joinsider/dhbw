/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.data.repository

import de.fampopprol.dhbwhorb.domain.mensa.MensaCardBalance
import de.fampopprol.dhbwhorb.testutil.TestPlatformSettings
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MensaCardRepositoryImplTest {

    private val scannedAt = LocalDateTime(2026, 11, 30, 12, 30)

    @Test
    fun getLastBalance_returnsNullWhenEmpty_andRoundTripsSavedBalance() = runTest {
        val settings = TestPlatformSettings()
        val repo = MensaCardRepositoryImpl(settings)

        assertNull(repo.getLastBalance())

        val full = MensaCardBalance(
            cardId = "12345678",
            balanceMilliEuro = 15480,
            lastTransactionMilliEuro = 4500,
            scannedAt = scannedAt
        )
        repo.saveBalance(full)
        assertEquals(full, repo.getLastBalance())

        val withoutLastTx = full.copy(lastTransactionMilliEuro = null)
        repo.saveBalance(withoutLastTx)
        assertEquals(withoutLastTx, repo.getLastBalance())

        repo.clearBalance()
        assertNull(repo.getLastBalance())
    }

    @Test
    fun getLastBalance_handlesMalformedOrPartialStoredValues() = runTest {
        val settings = TestPlatformSettings()
        val repo = MensaCardRepositoryImpl(settings)

        // Missing balance
        settings.setString("mensa_card_id", "42")
        assertNull(repo.getLastBalance())

        // Non-numeric balance
        settings.setString("mensa_card_balance_milli", "abc")
        assertNull(repo.getLastBalance())

        // Valid balance, missing scannedAt
        settings.setString("mensa_card_balance_milli", "5000")
        assertNull(repo.getLastBalance())

        // Invalid ISO scannedAt
        settings.setString("mensa_card_scanned_at", "not-a-timestamp")
        assertNull(repo.getLastBalance())

        // Valid timestamp with non-numeric last transaction falls back to null lastTransaction
        settings.setString("mensa_card_scanned_at", scannedAt.toString())
        settings.setString("mensa_card_last_tx_milli", "invalid")
        assertEquals(
            MensaCardBalance(
                cardId = "42",
                balanceMilliEuro = 5000,
                lastTransactionMilliEuro = null,
                scannedAt = scannedAt
            ),
            repo.getLastBalance()
        )
    }
}
