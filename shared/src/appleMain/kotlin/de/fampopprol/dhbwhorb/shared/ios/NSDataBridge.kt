/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.shared.ios

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSData
import platform.Foundation.create
import platform.posix.memcpy

/**
 * The downloaded bytes of a document as something `QuickLook` and `ShareLink` accept.
 *
 * `DocumentsEffect.OpenFile` carries a `ByteArray`, which reaches Swift as a `KotlinByteArray`
 * that no Apple API takes. Converting on the Swift side would mean a per-element copy through
 * `subscript`; pinning the array once here is a single `memcpy`.
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
fun ByteArray.toNSData(): NSData = if (isEmpty()) {
    NSData()
} else {
    usePinned { pinned ->
        NSData.create(bytes = pinned.addressOf(0), length = size.toULong())
    }
}

/**
 * Converts Apple's `NSData` (e.g. CoreNFC tag UIDs and APDU responses) to a Kotlin [ByteArray].
 */
@OptIn(ExperimentalForeignApi::class)
fun NSData.toByteArray(): ByteArray {
    val size = length.toInt()
    if (size <= 0) return ByteArray(0)
    val result = ByteArray(size)
    val src = bytes ?: return ByteArray(0)
    result.usePinned { pinned ->
        memcpy(pinned.addressOf(0), src, length)
    }
    return result
}
