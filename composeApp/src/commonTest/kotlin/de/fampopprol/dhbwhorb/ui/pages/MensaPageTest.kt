/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.ui.pages

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import de.fampopprol.dhbwhorb.core.error.AppError
import de.fampopprol.dhbwhorb.domain.mensa.MensaCardBalance
import de.fampopprol.dhbwhorb.domain.mensa.MensaConstants
import de.fampopprol.dhbwhorb.domain.mensa.MensaDay
import de.fampopprol.dhbwhorb.domain.mensa.MensaDayPlan
import de.fampopprol.dhbwhorb.domain.mensa.MensaDietTag
import de.fampopprol.dhbwhorb.domain.mensa.MensaMeal
import de.fampopprol.dhbwhorb.domain.mensa.MensaMealPrice
import de.fampopprol.dhbwhorb.presentation.mensa.MensaIntent
import de.fampopprol.dhbwhorb.presentation.mensa.MensaState
import de.fampopprol.dhbwhorb.resources.Res
import de.fampopprol.dhbwhorb.resources.mensa_attribution
import de.fampopprol.dhbwhorb.resources.mensa_next_day
import de.fampopprol.dhbwhorb.resources.mensa_open_in_browser
import de.fampopprol.dhbwhorb.resources.mensa_previous_day
import de.fampopprol.dhbwhorb.resources.mensa_today
import de.fampopprol.dhbwhorb.resources.retry
import de.fampopprol.dhbwhorb.ui.mensa.NfcAvailability
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import org.jetbrains.compose.resources.stringResource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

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

    @Test
    fun rendersLoadingEmptyAndStaleStates() = runComposeUiTest {
        setContent {
            MensaContent(
                uiState = MensaState(selectedDate = monday, isLoadingPlan = true),
                nfcAvailability = NfcAvailability.UNAVAILABLE,
                openNfcSettings = null,
                onIntent = {}
            )
        }
        waitForIdle()
        onNodeWithTag("mensaLoading").assertIsDisplayed()

        setContent {
            MensaContent(
                uiState = MensaState(
                    selectedDate = monday,
                    dayPlans = mapOf(
                        monday to MensaDayPlan(
                            date = monday,
                            isClosed = false,
                            meals = emptyList(),
                            fetchedAt = LocalDateTime(2026, 11, 30, 11, 0),
                            isStale = true,
                            refreshError = AppError.Offline
                        )
                    ),
                    hasLoaded = true
                ),
                nfcAvailability = NfcAvailability.UNAVAILABLE,
                openNfcSettings = null,
                onIntent = {}
            )
        }
        waitForIdle()
        onNodeWithTag("mensaStaleBanner").assertIsDisplayed()
        onNodeWithTag("mensaEmptyCard").assertIsDisplayed()
    }

    @Test
    fun daySelectorAndErrorActions_dispatchIntentsAndOpenUris() = runComposeUiTest {
        val futureDay = LocalDate(2099, 12, 7)
        val secondDay = LocalDate(2099, 12, 8)
        val closedDay = LocalDate(2099, 12, 12)
        val intents = mutableListOf<MensaIntent>()
        val openedUris = mutableListOf<String>()
        val fakeUriHandler = object : UriHandler {
            override fun openUri(uri: String) {
                openedUris += uri
            }
        }

        var prevDesc = ""
        var nextDesc = ""
        var todayLabel = ""
        var retryLabel = ""
        var openBrowserLabel = ""
        var attributionLabel = ""

        val state = MensaState(
            selectedDate = futureDay,
            availableDays = listOf(
                MensaDay(futureDay, isClosed = false),
                MensaDay(secondDay, isClosed = false),
                MensaDay(closedDay, isClosed = true)
            ),
            error = AppError.Offline
        )

        setContent {
            prevDesc = stringResource(Res.string.mensa_previous_day)
            nextDesc = stringResource(Res.string.mensa_next_day)
            todayLabel = stringResource(Res.string.mensa_today)
            retryLabel = stringResource(Res.string.retry)
            openBrowserLabel = stringResource(Res.string.mensa_open_in_browser)
            attributionLabel = stringResource(Res.string.mensa_attribution)

            CompositionLocalProvider(LocalUriHandler provides fakeUriHandler) {
                MensaContent(
                    uiState = state,
                    nfcAvailability = NfcAvailability.AVAILABLE,
                    openNfcSettings = null,
                    onIntent = { intents += it }
                )
            }
        }
        waitForIdle()

        onNodeWithContentDescription(prevDesc).performClick()
        onNodeWithContentDescription(nextDesc).performClick()
        onNodeWithText(todayLabel).performClick()
        onNodeWithText("08.12.", substring = true).performClick()
        onNodeWithText(retryLabel).performClick()
        onNodeWithText(openBrowserLabel).performClick()
        onNodeWithText(attributionLabel).performClick()
        waitForIdle()

        assertTrue(MensaIntent.PreviousDay in intents)
        assertTrue(MensaIntent.NextDay in intents)
        assertTrue(MensaIntent.SelectToday in intents)
        assertTrue(MensaIntent.SelectDate(secondDay) in intents)
        assertTrue(MensaIntent.Refresh in intents)
        assertEquals(
            listOf(
                MensaConstants.STUDIERENDENWERK_SPEISEPLAN_URL,
                MensaConstants.OPENMENSA_URL
            ),
            openedUris
        )
    }
}
