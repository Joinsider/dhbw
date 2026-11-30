/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.ui.mensa

import androidx.compose.runtime.Composable
import de.fampopprol.dhbwhorb.domain.mensa.MensaCardBalance
import de.fampopprol.dhbwhorb.domain.mensa.MensaCardError

@Composable
actual fun rememberNfcAvailability(): NfcAvailability = NfcAvailability.UNAVAILABLE

@Suppress("UNUSED_PARAMETER", "kotlin:S1172")
@Composable
actual fun rememberMensaCardScanEffect(
    isScanning: Boolean,
    onResult: (MensaCardBalance) -> Unit,
    onError: (MensaCardError) -> Unit
) = Unit

@Composable
actual fun rememberNfcSettingsOpener(): (() -> Unit)? = null
