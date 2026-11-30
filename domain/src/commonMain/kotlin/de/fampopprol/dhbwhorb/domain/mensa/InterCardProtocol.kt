/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.domain.mensa

import kotlinx.datetime.LocalDateTime

/**
 * Clean-room implementation of the ISO 7816-4 wrapped MIFARE DESFire native commands used to read
 * read-only balance and last-transaction metadata from InterCard student IDs (AID `0x5F8415`).
 *
 * Keeping APDU construction and response parsing in `:domain` guarantees identical behaviour on
 * Android (`IsoDep`) and iOS (`CoreNFC`) and allows full unit testing without NFC hardware.
 */
object InterCardProtocol {

    val INTERCARD_APP_ID: ByteArray = byteArrayOf(0x5F, 0x84.toByte(), 0x15)
    const val FILE_ID: Byte = 0x01

    const val CMD_SELECT_APP: Byte = 0x5A
    const val CMD_GET_VALUE: Byte = 0x6C
    const val CMD_GET_FILE_SETTINGS: Byte = 0xF5.toByte()

    private const val ISO7816_CLA_DESFIRE: Byte = 0x90.toByte()
    private const val DESFIRE_SW1_OK: Int = 0x91
    private const val DESFIRE_SW2_OK: Int = 0x00

    /**
     * Wraps a native DESFire command into an ISO 7816-4 APDU:
     * `[0x90, command, 0x00, 0x00, (Lc, data...), 0x00]`.
     */
    fun wrapDesfireApdu(command: Byte, data: ByteArray? = null): ByteArray {
        val dataSize = data?.size ?: 0
        val apdu = ByteArray(if (data != null) 6 + dataSize else 5)
        apdu[0] = ISO7816_CLA_DESFIRE
        apdu[1] = command
        apdu[2] = 0x00
        apdu[3] = 0x00
        if (data != null) {
            apdu[4] = dataSize.toByte()
            data.copyInto(apdu, destinationOffset = 5)
            apdu[5 + dataSize] = 0x00
        } else {
            apdu[4] = 0x00
        }
        return apdu
    }

    fun selectApplicationApdu(): ByteArray = wrapDesfireApdu(CMD_SELECT_APP, INTERCARD_APP_ID)

    fun getValueApdu(): ByteArray = wrapDesfireApdu(CMD_GET_VALUE, byteArrayOf(FILE_ID))

    fun getFileSettingsApdu(): ByteArray = wrapDesfireApdu(CMD_GET_FILE_SETTINGS, byteArrayOf(FILE_ID))

    /**
     * Normalised DESFire response consisting of [payload] and trailing status bytes [sw1], [sw2].
     */
    data class DesfireResponse(
        val payload: ByteArray,
        val sw1: Int,
        val sw2: Int
    ) {
        val isOk: Boolean
            get() = sw1 == DESFIRE_SW1_OK && sw2 == DESFIRE_SW2_OK

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is DesfireResponse) return false
            return payload.contentEquals(other.payload) && sw1 == other.sw1 && sw2 == other.sw2
        }

        override fun hashCode(): Int {
            var result = payload.contentHashCode()
            result = 31 * result + sw1
            result = 31 * result + sw2
            return result
        }

        companion object {
            /**
             * Splits a raw transceive response (where the last two bytes are SW1/SW2) into a
             * [DesfireResponse], or returns `null` if fewer than 2 bytes were returned.
             */
            fun fromRawResponse(raw: ByteArray): DesfireResponse? {
                if (raw.size < 2) return null
                val payload = raw.copyOfRange(0, raw.size - 2)
                val sw1 = raw[raw.size - 2].toInt() and 0xFF
                val sw2 = raw[raw.size - 1].toInt() and 0xFF
                return DesfireResponse(payload = payload, sw1 = sw1, sw2 = sw2)
            }
        }
    }

    /**
     * Converts a 4-byte or 7-byte (up to 8-byte) little-endian tag UID into its decimal string ID.
     */
    fun parseUid(uidBytes: ByteArray): String {
        if (uidBytes.isEmpty()) return ""
        var value = 0uL
        val count = minOf(uidBytes.size, 8)
        for (i in 0 until count) {
            value = value or ((uidBytes[i].toUByte().toULong()) shl (i * 8))
        }
        return value.toString()
    }

    /**
     * Parses a DESFire `GetValue` response payload (4-byte little-endian signed integer in
     * milli-euros) when status is `91 00`.
     */
    fun parseBalanceResponse(response: DesfireResponse): Int? {
        if (!response.isOk || response.payload.size < 4) return null
        val p = response.payload
        return (p[0].toInt() and 0xFF) or
            ((p[1].toInt() and 0xFF) shl 8) or
            ((p[2].toInt() and 0xFF) shl 16) or
            ((p[3].toInt() and 0xFF) shl 24)
    }

    /**
     * Parses the DESFire `GetFileSettings` response for a Value File and extracts the
     * `LimitedCreditValue` field (bytes 12..15, little-endian signed 32-bit int; falls back to
     * bytes 12..13 unsigned 16-bit if a truncated 14-byte payload is returned).
     */
    fun parseLastTransactionResponse(response: DesfireResponse): Int? {
        if (!response.isOk) return null
        val p = response.payload
        return when {
            p.size >= 16 -> {
                (p[12].toInt() and 0xFF) or
                    ((p[13].toInt() and 0xFF) shl 8) or
                    ((p[14].toInt() and 0xFF) shl 16) or
                    ((p[15].toInt() and 0xFF) shl 24)
            }
            p.size >= 14 -> {
                (p[12].toInt() and 0xFF) or ((p[13].toInt() and 0xFF) shl 8)
            }
            else -> null
        }
    }

    fun interface CardTransceiver {
        suspend fun transceive(apdu: ByteArray): ByteArray
    }

    /**
     * Executes the three-step InterCard read sequence over [transceiver] and parses the result.
     */
    suspend fun readCard(
        uid: ByteArray,
        transceiver: CardTransceiver,
        now: LocalDateTime
    ): MensaCardReadResult {
        val selectRaw = transceiver.transceive(selectApplicationApdu())
        val selectResponse = DesfireResponse.fromRawResponse(selectRaw)
            ?: return MensaCardReadResult.Failure(MensaCardError.NotSupportedCard)
        if (!selectResponse.isOk) {
            return MensaCardReadResult.Failure(MensaCardError.NotSupportedCard)
        }

        val valueRaw = transceiver.transceive(getValueApdu())
        val valueResponse = DesfireResponse.fromRawResponse(valueRaw)
            ?: return MensaCardReadResult.Failure(MensaCardError.ReadFailed("Empty balance response"))

        val fileSettingsResponse = runCatching {
            DesfireResponse.fromRawResponse(transceiver.transceive(getFileSettingsApdu()))
        }.getOrNull()

        return buildBalanceFromResponses(
            uid = uid,
            selectResponse = selectResponse,
            valueResponse = valueResponse,
            fileSettingsResponse = fileSettingsResponse,
            now = now
        )
    }

    /**
     * Combines already-normalised [DesfireResponse]s (e.g. from Swift's CoreNFC delegate where
     * `.iso7816` returns `sw1`/`sw2` separately from `data`).
     */
    fun buildBalanceFromResponses(
        uid: ByteArray,
        selectResponse: DesfireResponse,
        valueResponse: DesfireResponse,
        fileSettingsResponse: DesfireResponse?,
        now: LocalDateTime
    ): MensaCardReadResult {
        if (!selectResponse.isOk) {
            return MensaCardReadResult.Failure(MensaCardError.NotSupportedCard)
        }
        val balanceMilliEuro = parseBalanceResponse(valueResponse)
            ?: return MensaCardReadResult.Failure(
                MensaCardError.ReadFailed("Unexpected value status ${valueResponse.sw1}:${valueResponse.sw2}")
            )
        val lastTransactionMilliEuro = fileSettingsResponse?.let(::parseLastTransactionResponse)
        return MensaCardReadResult.Success(
            MensaCardBalance(
                cardId = parseUid(uid),
                balanceMilliEuro = balanceMilliEuro,
                lastTransactionMilliEuro = lastTransactionMilliEuro,
                scannedAt = now
            )
        )
    }
}
