/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.ui.mensa

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.TagLostException
import android.nfc.tech.IsoDep
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import de.fampopprol.dhbwhorb.data.helpers.TimeHelper
import de.fampopprol.dhbwhorb.domain.mensa.InterCardProtocol
import de.fampopprol.dhbwhorb.domain.mensa.MensaCardBalance
import de.fampopprol.dhbwhorb.domain.mensa.MensaCardError
import de.fampopprol.dhbwhorb.domain.mensa.MensaCardReadResult
import io.github.aakira.napier.Napier
import kotlinx.coroutines.runBlocking
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean

private const val TAG = "MensaCardScanner"
private const val ISO_DEP_TIMEOUT_MS = 3000

@Composable
actual fun rememberNfcAvailability(): NfcAvailability {
    val context = LocalContext.current
    var availability by remember(context) { mutableStateOf(queryNfcAvailability(context)) }
    LifecycleResumeEffect(context) {
        availability = queryNfcAvailability(context)
        onPauseOrDispose { }
    }
    return availability
}

private fun queryNfcAvailability(context: Context): NfcAvailability {
    val adapter = NfcAdapter.getDefaultAdapter(context) ?: return NfcAvailability.UNAVAILABLE
    return if (adapter.isEnabled) NfcAvailability.AVAILABLE else NfcAvailability.DISABLED
}

@Composable
actual fun rememberMensaCardScanEffect(
    isScanning: Boolean,
    onResult: (MensaCardBalance) -> Unit,
    onError: (MensaCardError) -> Unit
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val currentOnResult by rememberUpdatedState(onResult)
    val currentOnError by rememberUpdatedState(onError)

    DisposableEffect(isScanning, activity) {
        if (!isScanning) {
            return@DisposableEffect onDispose { }
        }
        val hostActivity = activity
        if (hostActivity == null) {
            currentOnError(MensaCardError.ReadFailed("No active window"))
            return@DisposableEffect onDispose { }
        }
        val adapter = NfcAdapter.getDefaultAdapter(hostActivity)
        if (adapter == null) {
            currentOnError(MensaCardError.NfcUnavailable)
            return@DisposableEffect onDispose { }
        }
        if (!adapter.isEnabled) {
            currentOnError(MensaCardError.NfcDisabled)
            return@DisposableEffect onDispose { }
        }

        val mainHandler = Handler(Looper.getMainLooper())
        val handled = AtomicBoolean(false)
        val callback = NfcAdapter.ReaderCallback { tag ->
            if (!handled.compareAndSet(false, true)) return@ReaderCallback
            val outcome = readInterCardTag(tag)
            mainHandler.post {
                when (outcome) {
                    is MensaCardReadResult.Success -> currentOnResult(outcome.balance)
                    is MensaCardReadResult.Failure -> currentOnError(outcome.error)
                }
            }
        }

        val flags = NfcAdapter.FLAG_READER_NFC_A or NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK
        runCatching {
            adapter.enableReaderMode(hostActivity, callback, flags, null)
        }.onFailure { e ->
            Napier.e("Failed to enable NFC reader mode: ${e.message}", e, tag = TAG)
            currentOnError(MensaCardError.ReadFailed(e.message ?: "reader mode failed"))
        }

        onDispose {
            runCatching { adapter.disableReaderMode(hostActivity) }
        }
    }
}

private fun readInterCardTag(tag: Tag): MensaCardReadResult {
    val isoDep = IsoDep.get(tag)
        ?: return MensaCardReadResult.Failure(MensaCardError.NotSupportedCard)

    return try {
        isoDep.connect()
        isoDep.timeout = ISO_DEP_TIMEOUT_MS
        runBlocking {
            InterCardProtocol.readCard(
                uid = tag.id ?: ByteArray(0),
                transceiver = { apdu -> isoDep.transceive(apdu) },
                now = TimeHelper.now()
            )
        }
    } catch (_: TagLostException) {
        MensaCardReadResult.Failure(MensaCardError.TagLost)
    } catch (e: IOException) {
        Napier.w("NFC I/O error reading Mensa card: ${e.message}", e, tag = TAG)
        MensaCardReadResult.Failure(MensaCardError.ReadFailed(e.message ?: "I/O error"))
    } catch (e: Exception) {
        Napier.e("Unexpected error reading Mensa card: ${e.message}", e, tag = TAG)
        MensaCardReadResult.Failure(MensaCardError.ReadFailed(e.message ?: "error"))
    } finally {
        runCatching { isoDep.close() }
    }
}

@Composable
actual fun rememberNfcSettingsOpener(): (() -> Unit)? {
    val context = LocalContext.current
    return remember(context) {
        {
            val intent = Intent(Settings.ACTION_NFC_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(intent) }
                .onFailure { Napier.w("Could not open NFC settings", it, tag = TAG) }
            Unit
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
