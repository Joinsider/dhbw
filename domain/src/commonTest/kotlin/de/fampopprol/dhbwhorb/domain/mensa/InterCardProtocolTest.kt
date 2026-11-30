/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.domain.mensa

import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class InterCardProtocolTest {

    private val now = LocalDateTime(2026, 11, 30, 12, 0)

    @Test
    fun apduCommands_matchDesfireIso7816Wrapping() {
        assertContentEquals(
            byteArrayOf(
                0x90.toByte(), 0x5A, 0x00, 0x00, 0x03,
                0x5F, 0x84.toByte(), 0x15, 0x00
            ),
            InterCardProtocol.selectApplicationApdu()
        )
        assertContentEquals(
            byteArrayOf(0x90.toByte(), 0x6C, 0x00, 0x00, 0x01, 0x01, 0x00),
            InterCardProtocol.getValueApdu()
        )
        assertContentEquals(
            byteArrayOf(0x90.toByte(), 0xF5.toByte(), 0x00, 0x00, 0x01, 0x01, 0x00),
            InterCardProtocol.getFileSettingsApdu()
        )
    }

    @Test
    fun parseUid_supportsFourAndSevenByteLittleEndianUids() {
        // 4-byte UID: 01 02 03 04 LE -> 0x04030201 = 67305985
        assertEquals("67305985", InterCardProtocol.parseUid(byteArrayOf(0x01, 0x02, 0x03, 0x04)))
        // 7-byte UID: 04 5A 3C 12 45 67 80 LE -> 0x806745123C5A04
        assertEquals(
            0x806745123C5A04L.toString(),
            InterCardProtocol.parseUid(
                byteArrayOf(0x04, 0x5A, 0x3C, 0x12, 0x45, 0x67, 0x80.toByte())
            )
        )
        assertEquals("", InterCardProtocol.parseUid(byteArrayOf()))
    }

    @Test
    fun parseBalanceResponse_handlesPositiveZeroNegativeAndErrors() {
        // 15480 = 0x00003C78 LE -> 78 3C 00 00
        val okPositive = InterCardProtocol.DesfireResponse(
            payload = byteArrayOf(0x78, 0x3C, 0x00, 0x00),
            sw1 = 0x91,
            sw2 = 0x00
        )
        assertEquals(15480, InterCardProtocol.parseBalanceResponse(okPositive))

        // 0 = 00 00 00 00
        val okZero = InterCardProtocol.DesfireResponse(
            payload = byteArrayOf(0x00, 0x00, 0x00, 0x00),
            sw1 = 0x91,
            sw2 = 0x00
        )
        assertEquals(0, InterCardProtocol.parseBalanceResponse(okZero))

        // -1200 = 0xFFFFFB50 LE -> 50 FB FF FF
        val okNegative = InterCardProtocol.DesfireResponse(
            payload = byteArrayOf(0x50, 0xFB.toByte(), 0xFF.toByte(), 0xFF.toByte()),
            sw1 = 0x91,
            sw2 = 0x00
        )
        assertEquals(-1200, InterCardProtocol.parseBalanceResponse(okNegative))

        // Non-9100 status must fail
        val authError = InterCardProtocol.DesfireResponse(
            payload = byteArrayOf(0x78, 0x3C, 0x00, 0x00),
            sw1 = 0x91,
            sw2 = 0xAE
        )
        assertNull(InterCardProtocol.parseBalanceResponse(authError))

        // Truncated payload must fail
        val shortPayload = InterCardProtocol.DesfireResponse(
            payload = byteArrayOf(0x78, 0x3C),
            sw1 = 0x91,
            sw2 = 0x00
        )
        assertNull(InterCardProtocol.parseBalanceResponse(shortPayload))
    }

    @Test
    fun parseLastTransactionResponse_handlesFullAndShortSettingsAndStatusFailure() {
        // 17-byte DESFire ValueFile settings with LimitedCreditValue = 4500 (0x1194 -> 94 11 00 00) at bytes 12..15
        val fullPayload = ByteArray(17).apply {
            this[12] = 0x94.toByte()
            this[13] = 0x11
            this[14] = 0x00
            this[15] = 0x00
        }
        assertEquals(
            4500,
            InterCardProtocol.parseLastTransactionResponse(
                InterCardProtocol.DesfireResponse(fullPayload, 0x91, 0x00)
            )
        )

        // 14-byte fallback (bytes 12..13)
        val shortPayload = ByteArray(14).apply {
            this[12] = 0x94.toByte()
            this[13] = 0x11
        }
        assertEquals(
            4500,
            InterCardProtocol.parseLastTransactionResponse(
                InterCardProtocol.DesfireResponse(shortPayload, 0x91, 0x00)
            )
        )

        assertNull(
            InterCardProtocol.parseLastTransactionResponse(
                InterCardProtocol.DesfireResponse(fullPayload, 0x91, 0xAE)
            )
        )
    }

    @Test
    fun readCard_readsBalanceAndLastTransaction() = runTest {
        val uid = byteArrayOf(0x01, 0x02, 0x03, 0x04)
        val settingsPayload = ByteArray(17).apply {
            this[12] = 0x94.toByte()
            this[13] = 0x11
        }
        val transceiver = InterCardProtocol.CardTransceiver { apdu ->
            when {
                apdu.contentEquals(InterCardProtocol.selectApplicationApdu()) ->
                    byteArrayOf(0x91.toByte(), 0x00)
                apdu.contentEquals(InterCardProtocol.getValueApdu()) ->
                    byteArrayOf(0x78, 0x3C, 0x00, 0x00, 0x91.toByte(), 0x00)
                apdu.contentEquals(InterCardProtocol.getFileSettingsApdu()) ->
                    settingsPayload + byteArrayOf(0x91.toByte(), 0x00)
                else -> error("Unexpected APDU")
            }
        }

        val result = InterCardProtocol.readCard(uid, transceiver, now)
        val success = assertIs<MensaCardReadResult.Success>(result)
        assertEquals("67305985", success.balance.cardId)
        assertEquals(15480, success.balance.balanceMilliEuro)
        assertEquals(4500, success.balance.lastTransactionMilliEuro)
        assertEquals(now, success.balance.scannedAt)
    }

    @Test
    fun readCard_keepsBalanceWhenFileSettingsFails() = runTest {
        val transceiver = InterCardProtocol.CardTransceiver { apdu ->
            when {
                apdu.contentEquals(InterCardProtocol.selectApplicationApdu()) ->
                    byteArrayOf(0x91.toByte(), 0x00)
                apdu.contentEquals(InterCardProtocol.getValueApdu()) ->
                    byteArrayOf(0x78, 0x3C, 0x00, 0x00, 0x91.toByte(), 0x00)
                apdu.contentEquals(InterCardProtocol.getFileSettingsApdu()) ->
                    byteArrayOf(0x91.toByte(), 0xAE.toByte())
                else -> error("Unexpected APDU")
            }
        }

        val result = InterCardProtocol.readCard(byteArrayOf(0x01, 0x02, 0x03, 0x04), transceiver, now)
        val success = assertIs<MensaCardReadResult.Success>(result)
        assertEquals(15480, success.balance.balanceMilliEuro)
        assertNull(success.balance.lastTransactionMilliEuro)
    }

    @Test
    fun readCard_returnsNotSupportedWhenSelectFails() = runTest {
        val transceiver = InterCardProtocol.CardTransceiver {
            byteArrayOf(0x6A, 0x82.toByte())
        }

        val result = InterCardProtocol.readCard(byteArrayOf(0x01, 0x02, 0x03, 0x04), transceiver, now)
        val failure = assertIs<MensaCardReadResult.Failure>(result)
        assertIs<MensaCardError.NotSupportedCard>(failure.error)
    }

    @Test
    fun formatMilliEuro_roundsHalfUpAndFormatsNegativeValues() {
        assertEquals("15,48 €", formatMilliEuro(15480))
        assertEquals("15,49 €", formatMilliEuro(15485))
        assertEquals("0,00 €", formatMilliEuro(0))
        assertEquals("-1,20 €", formatMilliEuro(-1200))
    }

    @Test
    fun wrapDesfireApdu_withoutData_buildsFiveByteApdu() {
        assertContentEquals(
            byteArrayOf(0x90.toByte(), 0x60, 0x00, 0x00, 0x00),
            InterCardProtocol.wrapDesfireApdu(0x60, data = null)
        )
    }

    @Test
    fun desfireResponse_fromRawResponseAndEquality_coverEdgeCases() {
        assertNull(InterCardProtocol.DesfireResponse.fromRawResponse(byteArrayOf()))
        assertNull(InterCardProtocol.DesfireResponse.fromRawResponse(byteArrayOf(0x91.toByte())))

        val a = InterCardProtocol.DesfireResponse.fromRawResponse(
            byteArrayOf(0x01, 0x02, 0x91.toByte(), 0x00)
        )!!
        val b = InterCardProtocol.DesfireResponse(byteArrayOf(0x01, 0x02), 0x91, 0x00)
        val diffPayload = InterCardProtocol.DesfireResponse(byteArrayOf(0x01, 0x03), 0x91, 0x00)
        val diffSw1 = InterCardProtocol.DesfireResponse(byteArrayOf(0x01, 0x02), 0x90, 0x00)
        val diffSw2 = InterCardProtocol.DesfireResponse(byteArrayOf(0x01, 0x02), 0x91, 0xAE)

        assertTrue(a.isOk)
        assertTrue(a == a)
        assertEquals(a, b)
        assertEquals(a.hashCode(), b.hashCode())
        assertFalse(a.equals("not a response"))
        assertNotEquals(a, diffPayload)
        assertNotEquals(a, diffSw1)
        assertNotEquals(a, diffSw2)
        assertFalse(diffSw1.isOk)
    }

    @Test
    fun parseUid_capsAtEightBytes_andParsersHandleWrongSw1OrTruncatedSettings() {
        val tenBytes = ByteArray(10) { (it + 1).toByte() }
        val eightBytes = ByteArray(8) { (it + 1).toByte() }
        assertEquals(InterCardProtocol.parseUid(eightBytes), InterCardProtocol.parseUid(tenBytes))

        // sw1 != 0x91 with sw2 == 0x00
        assertNull(
            InterCardProtocol.parseBalanceResponse(
                InterCardProtocol.DesfireResponse(byteArrayOf(1, 2, 3, 4), 0x90, 0x00)
            )
        )

        // Too short (< 14 bytes) file settings payload
        assertNull(
            InterCardProtocol.parseLastTransactionResponse(
                InterCardProtocol.DesfireResponse(ByteArray(13), 0x91, 0x00)
            )
        )
        assertNull(
            InterCardProtocol.parseLastTransactionResponse(
                InterCardProtocol.DesfireResponse(ByteArray(16), 0x90, 0x00)
            )
        )
    }

    @Test
    fun readCard_andBuildBalance_handleTruncatedAndFailingResponses() = runTest {
        // Select returns < 2 bytes -> NotSupportedCard
        val shortSelect = InterCardProtocol.readCard(
            byteArrayOf(0x01),
            InterCardProtocol.CardTransceiver { byteArrayOf(0x91.toByte()) },
            now
        )
        assertIs<MensaCardError.NotSupportedCard>(assertIs<MensaCardReadResult.Failure>(shortSelect).error)

        // Value returns < 2 bytes -> ReadFailed
        val shortValue = InterCardProtocol.readCard(
            byteArrayOf(0x01),
            InterCardProtocol.CardTransceiver { apdu ->
                if (apdu.contentEquals(InterCardProtocol.selectApplicationApdu())) {
                    byteArrayOf(0x91.toByte(), 0x00)
                } else {
                    byteArrayOf(0x00)
                }
            },
            now
        )
        assertIs<MensaCardError.ReadFailed>(assertIs<MensaCardReadResult.Failure>(shortValue).error)

        // Value returns error status -> ReadFailed
        val badValueStatus = InterCardProtocol.readCard(
            byteArrayOf(0x01),
            InterCardProtocol.CardTransceiver { apdu ->
                if (apdu.contentEquals(InterCardProtocol.selectApplicationApdu())) {
                    byteArrayOf(0x91.toByte(), 0x00)
                } else {
                    byteArrayOf(0x91.toByte(), 0xAE.toByte())
                }
            },
            now
        )
        assertIs<MensaCardError.ReadFailed>(assertIs<MensaCardReadResult.Failure>(badValueStatus).error)

        // FileSettings throws -> still returns balance with null lastTransaction
        val throwingSettings = InterCardProtocol.readCard(
            byteArrayOf(0x01),
            InterCardProtocol.CardTransceiver { apdu ->
                when {
                    apdu.contentEquals(InterCardProtocol.selectApplicationApdu()) ->
                        byteArrayOf(0x91.toByte(), 0x00)
                    apdu.contentEquals(InterCardProtocol.getValueApdu()) ->
                        byteArrayOf(0x78, 0x3C, 0x00, 0x00, 0x91.toByte(), 0x00)
                    else -> throw IllegalStateException("settings read aborted")
                }
            },
            now
        )
        val ok = assertIs<MensaCardReadResult.Success>(throwingSettings)
        assertEquals(15480, ok.balance.balanceMilliEuro)
        assertNull(ok.balance.lastTransactionMilliEuro)

        // buildBalanceFromResponses direct check: non-OK select and null settings
        val rejected = InterCardProtocol.buildBalanceFromResponses(
            uid = byteArrayOf(0x01),
            selectResponse = InterCardProtocol.DesfireResponse(byteArrayOf(), 0x6A, 0x82),
            valueResponse = InterCardProtocol.DesfireResponse(byteArrayOf(1, 0, 0, 0), 0x91, 0x00),
            fileSettingsResponse = null,
            now = now
        )
        assertIs<MensaCardError.NotSupportedCard>(assertIs<MensaCardReadResult.Failure>(rejected).error)
    }
}
