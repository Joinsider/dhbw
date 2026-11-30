/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.presentation.mensa

import de.fampopprol.dhbwhorb.core.error.AppError
import de.fampopprol.dhbwhorb.data.helpers.TimeHelper
import de.fampopprol.dhbwhorb.domain.mensa.MensaCardBalance
import de.fampopprol.dhbwhorb.domain.mensa.MensaCardError
import de.fampopprol.dhbwhorb.domain.mensa.MensaDay
import de.fampopprol.dhbwhorb.domain.mensa.MensaDayPlan
import de.fampopprol.dhbwhorb.domain.mensa.MensaMeal
import kotlinx.datetime.LocalDate

data class MensaMealGroup(
    val category: String,
    val meals: List<MensaMeal>
)

data class MensaState(
    val selectedDate: LocalDate = TimeHelper.now().date,
    val availableDays: List<MensaDay> = emptyList(),
    val dayPlans: Map<LocalDate, MensaDayPlan> = emptyMap(),
    val isLoadingDays: Boolean = false,
    val isLoadingPlan: Boolean = false,
    val error: AppError? = null,
    val hasLoaded: Boolean = false,
    val cardBalance: MensaCardBalance? = null,
    val isScanningCard: Boolean = false,
    val cardError: MensaCardError? = null
) {
    val currentPlan: MensaDayPlan?
        get() = dayPlans[selectedDate]

    val refreshError: AppError?
        get() = currentPlan?.refreshError

    val groupedMeals: List<MensaMealGroup>
        get() {
            val meals = currentPlan?.meals.orEmpty()
            if (meals.isEmpty()) return emptyList()
            val grouped = linkedMapOf<String, MutableList<MensaMeal>>()
            for (meal in meals) {
                val key = meal.category.ifBlank { "Sonstiges" }
                grouped.getOrPut(key) { mutableListOf() }.add(meal)
            }
            return grouped.entries
                .sortedWith(compareBy { categoryPriority(it.key) })
                .map { (category, list) -> MensaMealGroup(category = category, meals = list) }
        }

    private fun categoryPriority(category: String): Int = when {
        category.equals("Beilage", ignoreCase = true) ||
            category.equals("Beilagen", ignoreCase = true) -> 1
        category.equals("Dessert", ignoreCase = true) ||
            category.equals("Desserts", ignoreCase = true) -> 2
        else -> 0
    }
}

sealed interface MensaIntent {
    data object EnsureLoaded : MensaIntent
    data object Refresh : MensaIntent
    data class SelectDate(val date: LocalDate) : MensaIntent
    data object PreviousDay : MensaIntent
    data object NextDay : MensaIntent
    data object SelectToday : MensaIntent
    data object CardScanStarted : MensaIntent
    data class CardScanned(val balance: MensaCardBalance) : MensaIntent
    data class CardScanFailed(val error: MensaCardError) : MensaIntent
    data object CardScanCancelled : MensaIntent
    data object ClearCardBalance : MensaIntent
    data object DismissCardError : MensaIntent
}

sealed interface MensaMsg {
    data object DaysLoadStarted : MensaMsg
    data class DaysLoaded(val days: List<MensaDay>) : MensaMsg
    data class DaysFailed(val error: AppError) : MensaMsg
    data class PlanLoadStarted(val date: LocalDate) : MensaMsg
    data class PlanLoaded(val plan: MensaDayPlan) : MensaMsg
    data class PlanFailed(val error: AppError) : MensaMsg
    data class DateSelected(val date: LocalDate) : MensaMsg
    data class CardBalanceLoaded(val balance: MensaCardBalance?) : MensaMsg
    data object CardScanStarted : MensaMsg
    data class CardScanFailed(val error: MensaCardError) : MensaMsg
    data object CardScanCancelled : MensaMsg
    data object CardBalanceCleared : MensaMsg
    data object CardErrorDismissed : MensaMsg
}

sealed interface MensaEffect
