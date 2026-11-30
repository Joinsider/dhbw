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
        var lastDaysForceRefresh: Boolean? = null
        var lastPlanForceRefresh: Boolean? = null

        override suspend fun getAvailableDays(forceRefresh: Boolean): Outcome<List<MensaDay>> {
            daysCalls++
            lastDaysForceRefresh = forceRefresh
            return days
        }

        override suspend fun getDayPlan(date: LocalDate, forceRefresh: Boolean): Outcome<MensaDayPlan> {
            planCalls++
            lastPlanForceRefresh = forceRefresh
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

    @Test
    fun ensureLoaded_loadsPersistedCard_handlesDaysFailureEmptyAllClosedAndPastOnly() = runTest {
        val persisted = MensaCardBalance(
            cardId = "99",
            balanceMilliEuro = 8500,
            lastTransactionMilliEuro = null,
            scannedAt = LocalDateTime(2026, 11, 30, 9, 0)
        )
        // 1. Days failure still attempts plan load and loads persisted card
        val errRepo = FakeMensaRepository(
            days = Outcome.Err(AppError.Offline),
            plans = mapOf(saturday to Outcome.Ok(samplePlan(saturday)))
        )
        val cardRepo = FakeMensaCardRepository(persisted)
        val store1 = MensaStore(
            GetMensaDays(errRepo),
            GetMensaDayPlan(errRepo),
            GetLastMensaCardBalance(cardRepo),
            SaveMensaCardBalance(cardRepo),
            ClearMensaCardBalance(cardRepo),
            TestScopes.immediate(),
            today = { saturday }
        )
        store1.dispatch(MensaIntent.EnsureLoaded)
        assertEquals(persisted, store1.state.value.cardBalance)
        assertEquals(1, errRepo.planCalls)
        store1.close()

        // 2. Empty days keeps today; all closed keeps today; past-only open falls back to past open
        val emptyRepo = FakeMensaRepository(days = Outcome.Ok(emptyList()), plans = emptyMap())
        val store2 = MensaStore(
            GetMensaDays(emptyRepo),
            GetMensaDayPlan(emptyRepo),
            GetLastMensaCardBalance(cardRepo),
            SaveMensaCardBalance(cardRepo),
            ClearMensaCardBalance(cardRepo),
            TestScopes.immediate(),
            today = { monday }
        )
        store2.dispatch(MensaIntent.EnsureLoaded)
        assertEquals(monday, store2.state.value.selectedDate)
        assertIsError(store2.state.value.error)
        store2.close()

        val pastDate = LocalDate(2026, 12, 4)
        val pastRepo = FakeMensaRepository(
            days = Outcome.Ok(listOf(MensaDay(pastDate, false), MensaDay(monday, true))),
            plans = mapOf(pastDate to Outcome.Ok(samplePlan(pastDate)))
        )
        val store3 = MensaStore(
            GetMensaDays(pastRepo),
            GetMensaDayPlan(pastRepo),
            GetLastMensaCardBalance(cardRepo),
            SaveMensaCardBalance(cardRepo),
            ClearMensaCardBalance(cardRepo),
            TestScopes.immediate(),
            today = { monday }
        )
        store3.dispatch(MensaIntent.EnsureLoaded)
        assertEquals(pastDate, store3.state.value.selectedDate)
        store3.close()

        val allClosedRepo = FakeMensaRepository(
            days = Outcome.Ok(listOf(MensaDay(saturday, true), MensaDay(monday, true))),
            plans = mapOf(saturday to Outcome.Ok(samplePlan(saturday)))
        )
        val store4 = MensaStore(
            GetMensaDays(allClosedRepo),
            GetMensaDayPlan(allClosedRepo),
            GetLastMensaCardBalance(cardRepo),
            SaveMensaCardBalance(cardRepo),
            ClearMensaCardBalance(cardRepo),
            TestScopes.immediate(),
            today = { saturday }
        )
        store4.dispatch(MensaIntent.EnsureLoaded)
        assertEquals(saturday, store4.state.value.selectedDate)
        store4.close()
    }

    @Test
    fun navigationRefreshSelectDateAndImmediateActions_workCorrectly() = runTest {
        val tuesday = LocalDate(2026, 12, 8)
        val wednesday = LocalDate(2026, 12, 9)
        val staleTuesday = samplePlan(tuesday).copy(isStale = true, refreshError = AppError.Offline)

        val mensaRepo = FakeMensaRepository(
            days = Outcome.Ok(
                listOf(
                    MensaDay(monday, false),
                    MensaDay(tuesday, false),
                    MensaDay(wednesday, false)
                )
            ),
            plans = mapOf(
                monday to Outcome.Ok(samplePlan(monday)),
                tuesday to Outcome.Ok(staleTuesday),
                wednesday to Outcome.Ok(samplePlan(wednesday))
            )
        )
        val cardRepo = FakeMensaCardRepository()
        val store = MensaStore(
            GetMensaDays(mensaRepo),
            GetMensaDayPlan(mensaRepo),
            GetLastMensaCardBalance(cardRepo),
            SaveMensaCardBalance(cardRepo),
            ClearMensaCardBalance(cardRepo),
            TestScopes.immediate(),
            today = { monday }
        )

        store.dispatch(MensaIntent.EnsureLoaded)
        assertEquals(1, mensaRepo.planCalls)

        // Select uncached wednesday -> loads
        store.dispatch(MensaIntent.SelectDate(wednesday))
        assertEquals(wednesday, store.state.value.selectedDate)
        assertEquals(2, mensaRepo.planCalls)

        // NextDay past end of availableDays -> +1 calendar day
        store.dispatch(MensaIntent.NextDay)
        assertEquals(LocalDate(2026, 12, 10), store.state.value.selectedDate)

        // PreviousDay from 12-10 back to wednesday (already cached -> no extra call!)
        val beforeBack = mensaRepo.planCalls
        store.dispatch(MensaIntent.PreviousDay)
        assertEquals(wednesday, store.state.value.selectedDate)
        assertEquals(beforeBack, mensaRepo.planCalls)

        // PreviousDay from wednesday to tuesday (uncached -> loads)
        store.dispatch(MensaIntent.PreviousDay)
        assertEquals(tuesday, store.state.value.selectedDate)
        assertEquals(beforeBack + 1, mensaRepo.planCalls)
        assertEquals(AppError.Offline, store.state.value.refreshError)

        // Re-selecting stale tuesday triggers reload
        val beforeStaleReselect = mensaRepo.planCalls
        store.dispatch(MensaIntent.SelectDate(tuesday))
        assertEquals(beforeStaleReselect + 1, mensaRepo.planCalls)

        // SelectToday returns to monday
        store.dispatch(MensaIntent.SelectToday)
        assertEquals(monday, store.state.value.selectedDate)

        // PreviousDay before start of availableDays -> -1 calendar day
        store.dispatch(MensaIntent.PreviousDay)
        assertEquals(LocalDate(2026, 12, 6), store.state.value.selectedDate)

        // Refresh forces both days and plan refresh
        store.dispatch(MensaIntent.SelectToday)
        store.dispatch(MensaIntent.Refresh)
        assertEquals(true, mensaRepo.lastDaysForceRefresh)
        assertEquals(true, mensaRepo.lastPlanForceRefresh)

        // Refresh failure path
        mensaRepo.days = Outcome.Err(AppError.Http(500))
        mensaRepo.plans = mapOf(monday to Outcome.Err(AppError.Http(500)))
        store.dispatch(MensaIntent.Refresh)
        assertEquals(AppError.Http(500), store.state.value.error)

        // Immediate card scan intents
        store.dispatch(MensaIntent.CardScanStarted)
        assertTrue(store.state.value.isScanningCard)
        store.dispatch(MensaIntent.CardScanCancelled)
        assertFalse(store.state.value.isScanningCard)
        store.dispatch(MensaIntent.CardScanFailed(MensaCardError.Cancelled))
        assertEquals(MensaCardError.Cancelled, store.state.value.cardError)
        store.dispatch(MensaIntent.DismissCardError)
        assertNull(store.state.value.cardError)

        store.close()
    }

    @Test
    fun groupedMeals_ordersSidesAndDessertsAndFallsBackToSonstiges_andEmptyNavigation() = runTest {
        val state = MensaState(
            selectedDate = monday,
            dayPlans = mapOf(
                monday to MensaDayPlan(
                    date = monday,
                    isClosed = false,
                    meals = listOf(
                        MensaMeal(1, "Kuchen", "Desserts", MensaMealPrice(), emptyList(), emptyList()),
                        MensaMeal(2, "Pommes", "Beilagen", MensaMealPrice(), emptyList(), emptyList()),
                        MensaMeal(3, "Pommes Klein", "Beilage", MensaMealPrice(), emptyList(), emptyList()),
                        MensaMeal(4, "Überraschung", "   ", MensaMealPrice(), emptyList(), emptyList())
                    ),
                    fetchedAt = LocalDateTime(2026, 12, 7, 10, 0)
                )
            )
        )
        assertEquals(
            listOf("Sonstiges", "Beilagen", "Beilage", "Desserts"),
            state.groupedMeals.map { it.category }
        )
        assertTrue(MensaState(selectedDate = monday).groupedMeals.isEmpty())

        // Default today lambda + empty availableDays prev/next navigation
        val emptyDaysRepo = FakeMensaRepository(days = Outcome.Ok(emptyList()), plans = emptyMap())
        val defaultStore = MensaStore(
            GetMensaDays(emptyDaysRepo),
            GetMensaDayPlan(emptyDaysRepo),
            GetLastMensaCardBalance(FakeMensaCardRepository()),
            SaveMensaCardBalance(FakeMensaCardRepository()),
            ClearMensaCardBalance(FakeMensaCardRepository()),
            TestScopes.immediate()
        )
        val initialDate = defaultStore.state.value.selectedDate
        defaultStore.dispatch(MensaIntent.NextDay)
        assertFalse(defaultStore.state.value.selectedDate == initialDate)
        defaultStore.dispatch(MensaIntent.PreviousDay)
        assertEquals(initialDate, defaultStore.state.value.selectedDate)
        defaultStore.close()
    }

    private fun assertIsError(error: AppError?) {
        assertTrue(error != null)
    }
}
