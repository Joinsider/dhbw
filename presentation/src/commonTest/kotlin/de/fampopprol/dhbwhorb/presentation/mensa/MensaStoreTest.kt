/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.presentation.mensa

import de.fampopprol.dhbwhorb.core.error.AppError
import de.fampopprol.dhbwhorb.core.error.Outcome
import de.fampopprol.dhbwhorb.domain.mensa.MensaCardBalance
import de.fampopprol.dhbwhorb.domain.mensa.MensaCardError
import de.fampopprol.dhbwhorb.domain.mensa.MensaDay
import de.fampopprol.dhbwhorb.domain.mensa.MensaDayPlan
import de.fampopprol.dhbwhorb.domain.mensa.MensaDietTag
import de.fampopprol.dhbwhorb.domain.mensa.MensaMeal
import de.fampopprol.dhbwhorb.domain.mensa.MensaMealPrice
import de.fampopprol.dhbwhorb.domain.repository.MensaCardRepository
import de.fampopprol.dhbwhorb.domain.repository.MensaRepository
import de.fampopprol.dhbwhorb.domain.usecase.ClearMensaCardBalance
import de.fampopprol.dhbwhorb.domain.usecase.GetLastMensaCardBalance
import de.fampopprol.dhbwhorb.domain.usecase.GetMensaDayPlan
import de.fampopprol.dhbwhorb.domain.usecase.GetMensaDays
import de.fampopprol.dhbwhorb.domain.usecase.SaveMensaCardBalance
import de.fampopprol.dhbwhorb.presentation.TestScopes
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MensaStoreTest {

    private val saturday = LocalDate(2026, 12, 5)
    private val monday = LocalDate(2026, 12, 7)

    private class FakeMensaRepository(
        var days: Outcome<List<MensaDay>>,
        var plans: Map<LocalDate, Outcome<MensaDayPlan>>
    ) : MensaRepository {
        var daysCalls = 0
        var planCalls = 0

        override suspend fun getAvailableDays(forceRefresh: Boolean): Outcome<List<MensaDay>> {
            daysCalls++
            return days
        }

        override suspend fun getDayPlan(date: LocalDate, forceRefresh: Boolean): Outcome<MensaDayPlan> {
            planCalls++
            return plans[date] ?: Outcome.Err(AppError.Http(404))
        }

        override suspend fun clearCache() = Unit
    }

    private class FakeMensaCardRepository(
        var stored: MensaCardBalance? = null
    ) : MensaCardRepository {
        override suspend fun getLastBalance(): MensaCardBalance? = stored
        override suspend fun saveBalance(balance: MensaCardBalance) {
            stored = balance
        }
        override suspend fun clearBalance() {
            stored = null
        }
    }

    private fun samplePlan(date: LocalDate) = MensaDayPlan(
        date = date,
        isClosed = false,
        meals = listOf(
            MensaMeal(
                id = 1,
                name = "Erdbeerjoghurt",
                category = "Dessert",
                prices = MensaMealPrice(students = 1.09),
                dietTags = listOf(MensaDietTag.VEGETARIAN),
                allergens = emptyList()
            ),
            MensaMeal(
                id = 2,
                name = "Käsespätzle",
                category = "Hauptgericht",
                prices = MensaMealPrice(students = 4.50),
                dietTags = listOf(MensaDietTag.VEGETARIAN),
                allergens = emptyList()
            )
        ),
        fetchedAt = LocalDateTime(2026, 12, 5, 10, 0)
    )

    @Test
    fun ensureLoaded_skipsClosedTodayToNextOpenDayAndDoesNotRefetch() = runTest {
        val mensaRepo = FakeMensaRepository(
            days = Outcome.Ok(
                listOf(
                    MensaDay(saturday, isClosed = true),
                    MensaDay(monday, isClosed = false)
                )
            ),
            plans = mapOf(monday to Outcome.Ok(samplePlan(monday)))
        )
        val cardRepo = FakeMensaCardRepository()
        val store = MensaStore(
            getMensaDays = GetMensaDays(mensaRepo),
            getMensaDayPlan = GetMensaDayPlan(mensaRepo),
            getLastMensaCardBalance = GetLastMensaCardBalance(cardRepo),
            saveMensaCardBalance = SaveMensaCardBalance(cardRepo),
            clearMensaCardBalance = ClearMensaCardBalance(cardRepo),
            scope = TestScopes.immediate(),
            today = { saturday }
        )

        store.dispatch(MensaIntent.EnsureLoaded)
        store.dispatch(MensaIntent.EnsureLoaded)

        assertEquals(monday, store.state.value.selectedDate)
        assertEquals(1, mensaRepo.daysCalls)
        assertEquals(1, mensaRepo.planCalls)
        // Main courses ordered before Dessert
        assertEquals(
            listOf("Hauptgericht", "Dessert"),
            store.state.value.groupedMeals.map { it.category }
        )
        store.close()
    }

    @Test
    fun cardScanIntents_persistAndClearBalance() = runTest {
        val mensaRepo = FakeMensaRepository(
            days = Outcome.Ok(listOf(MensaDay(monday, isClosed = false))),
            plans = mapOf(monday to Outcome.Ok(samplePlan(monday)))
        )
        val cardRepo = FakeMensaCardRepository()
        val store = MensaStore(
            getMensaDays = GetMensaDays(mensaRepo),
            getMensaDayPlan = GetMensaDayPlan(mensaRepo),
            getLastMensaCardBalance = GetLastMensaCardBalance(cardRepo),
            saveMensaCardBalance = SaveMensaCardBalance(cardRepo),
            clearMensaCardBalance = ClearMensaCardBalance(cardRepo),
            scope = TestScopes.immediate(),
            today = { monday }
        )

        store.dispatch(MensaIntent.CardScanStarted)
        assertTrue(store.state.value.isScanningCard)

        val scanned = MensaCardBalance(
            cardId = "12345",
            balanceMilliEuro = 15480,
            lastTransactionMilliEuro = 4500,
            scannedAt = LocalDateTime(2026, 11, 30, 12, 30)
        )
        store.dispatch(MensaIntent.CardScanned(scanned))
        assertFalse(store.state.value.isScanningCard)
        assertEquals(scanned, store.state.value.cardBalance)
        assertEquals(scanned, cardRepo.stored)

        store.dispatch(MensaIntent.CardScanFailed(MensaCardError.TagLost))
        assertEquals(MensaCardError.TagLost, store.state.value.cardError)

        store.dispatch(MensaIntent.ClearCardBalance)
        assertNull(store.state.value.cardBalance)
        assertNull(cardRepo.stored)
        store.close()
    }

    @Test
    fun reduceMensa_setsErrorWithoutDroppingExistingMeals() {
        val initial = MensaState(
            selectedDate = monday,
            dayPlans = mapOf(monday to samplePlan(monday))
        )
        val updated = reduceMensa(initial, MensaMsg.PlanFailed(AppError.Offline))
        assertEquals(AppError.Offline, updated.error)
        assertEquals(2, updated.currentPlan?.meals?.size)
    }
}
