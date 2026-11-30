/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.ui.mensa

import androidx.compose.runtime.Composable
import de.fampopprol.dhbwhorb.core.error.AppError
import de.fampopprol.dhbwhorb.domain.mensa.MensaCardError
import de.fampopprol.dhbwhorb.resources.Res
import de.fampopprol.dhbwhorb.resources.error_storage
import de.fampopprol.dhbwhorb.resources.mensa_card_error_cancelled
import de.fampopprol.dhbwhorb.resources.mensa_card_error_disabled
import de.fampopprol.dhbwhorb.resources.mensa_card_error_not_supported
import de.fampopprol.dhbwhorb.resources.mensa_card_error_read_failed
import de.fampopprol.dhbwhorb.resources.mensa_card_error_tag_lost
import de.fampopprol.dhbwhorb.resources.mensa_card_error_unavailable
import de.fampopprol.dhbwhorb.resources.mensa_error_server
import de.fampopprol.dhbwhorb.resources.mensa_error_unreadable
import de.fampopprol.dhbwhorb.resources.network_error
import de.fampopprol.dhbwhorb.resources.unknown_error
import org.jetbrains.compose.resources.stringResource

/**
 * Mensa-specific mapping for [AppError] so OpenMensa HTTP/parse errors do not mention Dualis.
 */
@Composable
fun AppError.toMensaUserMessage(): String = when (this) {
    AppError.Offline -> stringResource(Res.string.network_error)
    is AppError.Http -> stringResource(Res.string.mensa_error_server, code)
    is AppError.Parse -> stringResource(Res.string.mensa_error_unreadable)
    is AppError.Storage -> stringResource(Res.string.error_storage)
    else -> stringResource(Res.string.unknown_error)
}

@Composable
fun MensaCardError.toUserMessage(): String = when (this) {
    MensaCardError.NfcUnavailable -> stringResource(Res.string.mensa_card_error_unavailable)
    MensaCardError.NfcDisabled -> stringResource(Res.string.mensa_card_error_disabled)
    MensaCardError.Cancelled -> stringResource(Res.string.mensa_card_error_cancelled)
    MensaCardError.NotSupportedCard -> stringResource(Res.string.mensa_card_error_not_supported)
    MensaCardError.TagLost -> stringResource(Res.string.mensa_card_error_tag_lost)
    is MensaCardError.ReadFailed -> stringResource(Res.string.mensa_card_error_read_failed, hint)
}
