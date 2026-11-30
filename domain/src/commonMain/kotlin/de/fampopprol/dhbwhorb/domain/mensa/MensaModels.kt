/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.domain.mensa

import de.fampopprol.dhbwhorb.core.error.AppError
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Metadata for one calendar day returned by OpenMensa.
 */
data class MensaDay(
    val date: LocalDate,
    val isClosed: Boolean
)

/**
 * Meal prices by OpenMensa price category (in EUR).
 */
data class MensaMealPrice(
    val students: Double? = null,
    val employees: Double? = null,
    val pupils: Double? = null,
    val others: Double? = null
)

/**
 * Recognised dietary / meat tags parsed from OpenMensa meal notes.
 */
enum class MensaDietTag {
    VEGAN,
    VEGETARIAN,
    POULTRY,
    PORK,
    BEEF,
    FISH
}

/**
 * One meal served at the Mensa.
 */
data class MensaMeal(
    val id: Long,
    val name: String,
    val category: String,
    val prices: MensaMealPrice,
    val dietTags: List<MensaDietTag>,
    val allergens: List<String>,
    val nutritionInfo: String? = null
)

/**
 * The meal plan for a single day, optionally carrying stale-cache metadata when a background
 * refresh failed and the cached version is shown instead.
 */
data class MensaDayPlan(
    val date: LocalDate,
    val isClosed: Boolean,
    val meals: List<MensaMeal>,
    val fetchedAt: LocalDateTime,
    val isStale: Boolean = false,
    val refreshError: AppError? = null
)

/**
 * Balance and last transaction read from an InterCard MIFARE DESFire student card.
 *
 * Monetary values are stored as integer milli-euros (e.g. `15480` = `15,48 €`) to avoid
 * floating-point rounding drift.
 */
data class MensaCardBalance(
    val cardId: String,
    val balanceMilliEuro: Int,
    val lastTransactionMilliEuro: Int?,
    val scannedAt: LocalDateTime
)

/**
 * Failure modes specific to NFC Mensa card scanning.
 */
sealed interface MensaCardError {
    data object NfcUnavailable : MensaCardError
    data object NfcDisabled : MensaCardError
    data object Cancelled : MensaCardError
    data object NotSupportedCard : MensaCardError
    data object TagLost : MensaCardError
    data class ReadFailed(val hint: String) : MensaCardError
}

/**
 * Result of reading an InterCard DESFire tag.
 */
sealed interface MensaCardReadResult {
    data class Success(val balance: MensaCardBalance) : MensaCardReadResult
    data class Failure(val error: MensaCardError) : MensaCardReadResult
}

object MensaConstants {
    const val HORB_CANTEEN_ID: Int = 923
    const val HORB_CANTEEN_NAME: String = "Mensa Campus Horb"
    const val STUDIERENDENWERK_SPEISEPLAN_URL: String =
        "https://www.studierendenwerk-stuttgart.de/essen/speiseplan/"
    const val OPENMENSA_URL: String = "https://openmensa.org/c/923"
}

/**
 * Formats integer milli-euros using German decimal comma and half-up rounding to cents.
 * Example: `15480 -> "15,48 €"`, `-1200 -> "-1,20 €"`.
 */
fun formatMilliEuro(milliEuro: Int): String {
    val sign = if (milliEuro < 0) "-" else ""
    val absMilli = abs(milliEuro.toLong())
    val cents = (absMilli + 5L) / 10L
    val euros = cents / 100L
    val remCents = (cents % 100L).toString().padStart(2, '0')
    return "$sign$euros,$remCents €"
}

/**
 * Formats a floating-point EUR price (from OpenMensa) with two decimals and German comma.
 * Example: `4.5 -> "4,50 €"`.
 */
fun formatEuroPrice(price: Double): String {
    val totalCents = (price * 100.0).roundToInt()
    val sign = if (totalCents < 0) "-" else ""
    val absCents = abs(totalCents)
    val euros = absCents / 100
    val remCents = (absCents % 100).toString().padStart(2, '0')
    return "$sign$euros,$remCents €"
}
