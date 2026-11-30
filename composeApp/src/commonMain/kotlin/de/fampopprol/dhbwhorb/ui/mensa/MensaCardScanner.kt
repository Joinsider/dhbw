/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.ui.mensa

import androidx.compose.runtime.Composable
import de.fampopprol.dhbwhorb.domain.mensa.MensaCardBalance
import de.fampopprol.dhbwhorb.domain.mensa.MensaCardError

enum class NfcAvailability {
    AVAILABLE,
    DISABLED,
    UNAVAILABLE
}

@Composable
expect fun rememberNfcAvailability(): NfcAvailability

@Composable
expect fun rememberMensaCardScanEffect(
    isScanning: Boolean,
    onResult: (MensaCardBalance) -> Unit,
    onError: (MensaCardError) -> Unit
)

@Composable
expect fun rememberNfcSettingsOpener(): (() -> Unit)?
