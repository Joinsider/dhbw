/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.ui.mensa

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import de.fampopprol.dhbwhorb.core.error.AppError
import de.fampopprol.dhbwhorb.domain.mensa.MensaCardBalance
import de.fampopprol.dhbwhorb.domain.mensa.MensaCardError
import de.fampopprol.dhbwhorb.domain.mensa.MensaDietTag
import de.fampopprol.dhbwhorb.domain.mensa.MensaMeal
import de.fampopprol.dhbwhorb.domain.mensa.MensaMealPrice
import de.fampopprol.dhbwhorb.resources.Res
import de.fampopprol.dhbwhorb.resources.cancel
import de.fampopprol.dhbwhorb.resources.mensa_card_clear
import de.fampopprol.dhbwhorb.resources.mensa_card_enable_nfc
import de.fampopprol.dhbwhorb.resources.mensa_card_scan
import kotlinx.datetime.LocalDateTime
import org.jetbrains.compose.resources.stringResource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class MensaComponentsTest {

    @Test
    fun mealCard_expandsAndCollapsesDetails_andRendersAllDietTagsAndPrices() = runComposeUiTest {
        val mealWithDetails = MensaMeal(
            id = 101L,
            name = "Super-Teller",
            category = "Hauptgericht",
            prices = MensaMealPrice(
                students = 3.20,
                employees = 5.40,
                pupils = 3.80,
                others = 6.10
            ),
            dietTags = MensaDietTag.entries,
            allergens = listOf("Gluten", "Soja"),
            nutritionInfo = "Nährwerte: 500 kcal"
        )
        val minimalMeal = MensaMeal(
            id = 102L,
            name = "Nur Reis",
            category = "Beilage",
            prices = MensaMealPrice(students = 1.00),
            dietTags = emptyList(),
            allergens = emptyList(),
            nutritionInfo = null
        )
        val guestPriceMeal = MensaMeal(
            id = 103L,
            name = "Gästeteller",
            category = "Haupt",
            prices = MensaMealPrice(others = 5.50),
            dietTags = listOf(MensaDietTag.VEGAN),
            allergens = emptyList()
        )
        val employeePriceMeal = MensaMeal(
            id = 104L,
            name = "Mitarbeiterteller",
            category = "Haupt",
            prices = MensaMealPrice(employees = 4.20),
            dietTags = listOf(MensaDietTag.VEGETARIAN),
            allergens = emptyList()
        )
        val noPriceMeal = MensaMeal(
            id = 105L,
            name = "Überraschung",
            category = "Haupt",
            prices = MensaMealPrice(),
            dietTags = listOf(MensaDietTag.FISH),
            allergens = emptyList()
        )

        setContent {
            Column {
                MensaMealCard(meal = mealWithDetails)
                MensaMealCard(meal = minimalMeal)
                MensaMealCard(meal = guestPriceMeal)
                MensaMealCard(meal = employeePriceMeal)
                MensaMealCard(meal = noPriceMeal)
            }
        }
        waitForIdle()

        onNodeWithText("Super-Teller").assertIsDisplayed()
        onNodeWithText("3,20 €").assertIsDisplayed()
        onNodeWithText("Nur Reis").assertIsDisplayed()
        onNodeWithText("5,50 €").assertIsDisplayed()
        onNodeWithText("4,20 €").assertIsDisplayed()

        // Expand details
        onNodeWithText("Super-Teller").performClick()
        waitForIdle()
        onNodeWithText("Gluten, Soja").assertIsDisplayed()
        onNodeWithText("Nährwerte: 500 kcal").assertIsDisplayed()

        // Collapse details
        onNodeWithText("Super-Teller").performClick()
        waitForIdle()
        onNodeWithText("Nährwerte: 500 kcal").assertDoesNotExist()
    }

    @Test
    fun cardBanner_handlesAvailableScanningErrorsAndClearCallbacks() = runComposeUiTest {
        var started = 0
        var cancelled = 0
        var cleared = 0
        var scanLabel = ""
        var cancelLabel = ""
        var clearDesc = ""

        setContent {
            var scanning by remember { mutableStateOf(false) }
            scanLabel = stringResource(Res.string.mensa_card_scan)
            cancelLabel = stringResource(Res.string.cancel)
            clearDesc = stringResource(Res.string.mensa_card_clear)
            MensaCardBanner(
                nfcAvailability = NfcAvailability.AVAILABLE,
                cardBalance = MensaCardBalance(
                    cardId = "424242",
                    balanceMilliEuro = 12340,
                    lastTransactionMilliEuro = 2990,
                    scannedAt = LocalDateTime(2026, 11, 30, 9, 5)
                ),
                isScanning = scanning,
                cardError = MensaCardError.TagLost,
                onStartScan = {
                    started++
                    scanning = true
                },
                onCancelScan = {
                    cancelled++
                    scanning = false
                },
                onClearBalance = { cleared++ },
                onOpenNfcSettings = null
            )
        }
        waitForIdle()

        onNodeWithTag("mensaCardBanner").assertIsDisplayed()
        onNodeWithText("12,34 €").assertIsDisplayed()
        onNodeWithContentDescription(clearDesc).performClick()
        onNodeWithText(scanLabel).performClick()
        waitForIdle()
        onNodeWithText(cancelLabel).performClick()
        waitForIdle()

        assertEquals(1, cleared)
        assertEquals(1, started)
        assertEquals(1, cancelled)
    }

    @Test
    fun cardBanner_handlesDisabledNfcAndSuppressedCancelledError() = runComposeUiTest {
        var openedSettings = 0
        var enableNfcLabel = ""

        setContent {
            enableNfcLabel = stringResource(Res.string.mensa_card_enable_nfc)
            Column {
                MensaCardBanner(
                    nfcAvailability = NfcAvailability.DISABLED,
                    cardBalance = MensaCardBalance(
                        cardId = "",
                        balanceMilliEuro = 0,
                        lastTransactionMilliEuro = 0,
                        scannedAt = LocalDateTime(2026, 11, 30, 8, 0)
                    ),
                    isScanning = false,
                    cardError = MensaCardError.Cancelled,
                    onStartScan = {},
                    onCancelScan = {},
                    onClearBalance = {},
                    onOpenNfcSettings = { openedSettings++ }
                )
                MensaCardBanner(
                    nfcAvailability = NfcAvailability.DISABLED,
                    cardBalance = null,
                    isScanning = false,
                    cardError = null,
                    onStartScan = {},
                    onCancelScan = {},
                    onClearBalance = {},
                    onOpenNfcSettings = null
                )
            }
        }
        waitForIdle()

        onNodeWithText(enableNfcLabel).performClick()
        assertEquals(1, openedSettings)
    }

    @Test
    fun errorMessages_mapAllAppErrorAndMensaCardErrorBranches() = runComposeUiTest {
        val mapped = mutableListOf<String>()
        setContent {
            val appErrors = listOf(
                AppError.Offline,
                AppError.Http(503),
                AppError.Parse("openmensa", "bad"),
                AppError.Storage("disk"),
                AppError.Unexpected("boom")
            )
            val cardErrors = listOf(
                MensaCardError.NfcUnavailable,
                MensaCardError.NfcDisabled,
                MensaCardError.Cancelled,
                MensaCardError.NotSupportedCard,
                MensaCardError.TagLost,
                MensaCardError.ReadFailed("timeout")
            )
            Column {
                appErrors.forEach { err ->
                    val text = err.toMensaUserMessage()
                    mapped += text
                    Text(text)
                }
                cardErrors.forEach { err ->
                    val text = err.toUserMessage()
                    mapped += text
                    Text(text)
                }
            }
        }
        waitForIdle()

        assertEquals(11, mapped.size)
        assertTrue(mapped.all { it.isNotBlank() })
    }
}
