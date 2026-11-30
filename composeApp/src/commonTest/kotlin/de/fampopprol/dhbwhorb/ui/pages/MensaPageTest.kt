/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.ui.pages

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.runComposeUiTest
import de.fampopprol.dhbwhorb.core.error.AppError
import de.fampopprol.dhbwhorb.domain.mensa.MensaCardBalance
import de.fampopprol.dhbwhorb.domain.mensa.MensaDay
import de.fampopprol.dhbwhorb.domain.mensa.MensaDayPlan
import de.fampopprol.dhbwhorb.domain.mensa.MensaDietTag
import de.fampopprol.dhbwhorb.domain.mensa.MensaMeal
import de.fampopprol.dhbwhorb.domain.mensa.MensaMealPrice
import de.fampopprol.dhbwhorb.presentation.mensa.MensaState
import de.fampopprol.dhbwhorb.ui.mensa.NfcAvailability
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class MensaPageTest {

    private val monday = LocalDate(2026, 11, 30)

    @Test
    fun rendersMeals_andHidesNfcBannerWhenUnavailable() = runComposeUiTest {
        val state = MensaState(
            selectedDate = monday,
            availableDays = listOf(MensaDay(monday, isClosed = false)),
            dayPlans = mapOf(
                monday to MensaDayPlan(
                    date = monday,
                    isClosed = false,
                    meals = listOf(
                        MensaMeal(
                            id = 1L,
                            name = "Tomaten-Hirse",
                            category = "Veganer renner",
                            prices = MensaMealPrice(students = 2.99),
                            dietTags = listOf(MensaDietTag.VEGAN),
                            allergens = emptyList()
                        )
                    ),
                    fetchedAt = LocalDateTime(2026, 11, 30, 11, 0)
                )
            ),
            hasLoaded = true
        )

        setContent {
            MensaContent(
                uiState = state,
                nfcAvailability = NfcAvailability.UNAVAILABLE,
                openNfcSettings = null,
                onIntent = {}
            )
        }
        waitForIdle()

        onNodeWithText("Tomaten-Hirse").assertIsDisplayed()
        onNodeWithText("2,99 €").assertIsDisplayed()
        onNodeWithTag("mensaCardBanner").assertDoesNotExist()
    }

    @Test
    fun rendersNfcBannerWhenAvailable() = runComposeUiTest {
        val state = MensaState(
            selectedDate = monday,
            dayPlans = mapOf(
                monday to MensaDayPlan(
                    date = monday,
                    isClosed = true,
                    meals = emptyList(),
                    fetchedAt = LocalDateTime(2026, 11, 30, 11, 0)
                )
            ),
            hasLoaded = true,
            cardBalance = MensaCardBalance(
                cardId = "123456",
                balanceMilliEuro = 15480,
                lastTransactionMilliEuro = 4500,
                scannedAt = LocalDateTime(2026, 11, 30, 11, 0)
            )
        )

        setContent {
            MensaContent(
                uiState = state,
                nfcAvailability = NfcAvailability.AVAILABLE,
                openNfcSettings = null,
                onIntent = {}
            )
        }
        waitForIdle()

        onNodeWithTag("mensaCardBanner").assertIsDisplayed()
        onNodeWithText("15,48 €").assertIsDisplayed()
        onNodeWithTag("mensaClosedCard").assertIsDisplayed()
    }

    @Test
    fun rendersErrorCardWhenPlanMissingAndErrorSet() = runComposeUiTest {
        val state = MensaState(
            selectedDate = monday,
            error = AppError.Offline
        )

        setContent {
            MensaContent(
                uiState = state,
                nfcAvailability = NfcAvailability.UNAVAILABLE,
                openNfcSettings = null,
                onIntent = {}
            )
        }
        waitForIdle()

        onNodeWithTag("mensaErrorCard").assertIsDisplayed()
    }
}
