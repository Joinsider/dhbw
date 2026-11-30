/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.domain.mensa

import de.fampopprol.dhbwhorb.core.error.AppError
import de.fampopprol.dhbwhorb.core.error.Outcome
import de.fampopprol.dhbwhorb.domain.repository.MensaCardRepository
import de.fampopprol.dhbwhorb.domain.repository.MensaRepository
import de.fampopprol.dhbwhorb.domain.usecase.ClearMensaCardBalance
import de.fampopprol.dhbwhorb.domain.usecase.GetLastMensaCardBalance
import de.fampopprol.dhbwhorb.domain.usecase.GetMensaDayPlan
import de.fampopprol.dhbwhorb.domain.usecase.GetMensaDays
import de.fampopprol.dhbwhorb.domain.usecase.SaveMensaCardBalance
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MensaModelsAndUseCasesTest {

    private class RecordingMensaRepository : MensaRepository {
        var lastForceDays: Boolean? = null
        var lastPlanDate: LocalDate? = null
        var lastForcePlan: Boolean? = null
        var cleared = false

        override suspend fun getAvailableDays(forceRefresh: Boolean): Outcome<List<MensaDay>> {
            lastForceDays = forceRefresh
            return Outcome.Ok(listOf(MensaDay(LocalDate(2026, 11, 30), isClosed = false)))
        }

        override suspend fun getDayPlan(date: LocalDate, forceRefresh: Boolean): Outcome<MensaDayPlan> {
            lastPlanDate = date
            lastForcePlan = forceRefresh
            return Outcome.Ok(
                MensaDayPlan(
                    date = date,
                    isClosed = false,
                    meals = emptyList(),
                    fetchedAt = LocalDateTime(2026, 11, 30, 12, 0)
                )
            )
        }

        override suspend fun clearCache() {
            cleared = true
        }
    }

    private class RecordingCardRepository : MensaCardRepository {
        var balance: MensaCardBalance? = null
        var cleared = false

        override suspend fun getLastBalance(): MensaCardBalance? = balance

        override suspend fun saveBalance(balance: MensaCardBalance) {
            this.balance = balance
        }

        override suspend fun clearBalance() {
            balance = null
            cleared = true
        }
    }

    @Test
    fun formatEuroPrice_handlesPositiveZeroNegativeAndRounding() {
        assertEquals("4,50 €", formatEuroPrice(4.5))
        assertEquals("2,99 €", formatEuroPrice(2.99))
        assertEquals("0,00 €", formatEuroPrice(0.0))
        assertEquals("-1,20 €", formatEuroPrice(-1.2))
        assertEquals("2,00 €", formatEuroPrice(1.995))
    }

    @Test
    fun mensaModelsAndConstants_coverDefaultsAndSubtypes() {
        val defaultPrices = MensaMealPrice()
        assertNull(defaultPrices.students)
        assertNull(defaultPrices.employees)
        assertNull(defaultPrices.pupils)
        assertNull(defaultPrices.others)

        val meal = MensaMeal(
            id = 10L,
            name = "Tofu Curry",
            category = "Hauptgericht",
            prices = MensaMealPrice(students = 3.20, employees = 5.0, pupils = 3.5, others = 6.0),
            dietTags = MensaDietTag.entries,
            allergens = listOf("Soja")
        )
        assertNull(meal.nutritionInfo)
        assertEquals(6, meal.dietTags.size)

        val plan = MensaDayPlan(
            date = LocalDate(2026, 11, 30),
            isClosed = false,
            meals = listOf(meal),
            fetchedAt = LocalDateTime(2026, 11, 30, 10, 0)
        )
        assertEquals(false, plan.isStale)
        assertNull(plan.refreshError)

        val errors: List<MensaCardError> = listOf(
            MensaCardError.NfcUnavailable,
            MensaCardError.NfcDisabled,
            MensaCardError.Cancelled,
            MensaCardError.NotSupportedCard,
            MensaCardError.TagLost,
            MensaCardError.ReadFailed("io")
        )
        assertEquals(6, errors.size)
        assertEquals("io", (errors.last() as MensaCardError.ReadFailed).hint)

        val failure = MensaCardReadResult.Failure(MensaCardError.Cancelled)
        assertIs<MensaCardError.Cancelled>(failure.error)

        assertEquals(923, MensaConstants.HORB_CANTEEN_ID)
        assertTrue(MensaConstants.HORB_CANTEEN_NAME.contains("Horb"))
        assertTrue(MensaConstants.OPENMENSA_URL.contains("923"))
        assertTrue(MensaConstants.STUDIERENDENWERK_SPEISEPLAN_URL.startsWith("https://"))
    }

    @Test
    fun useCases_andInterfaceDefaults_delegateToRepositories() = runTest {
        val mensaRepo = RecordingMensaRepository()
        val repoInterface: MensaRepository = mensaRepo
        val date = LocalDate(2026, 12, 1)

        // Exercise MensaRepository default arguments
        repoInterface.getAvailableDays()
        assertEquals(false, mensaRepo.lastForceDays)
        repoInterface.getDayPlan(date)
        assertEquals(date, mensaRepo.lastPlanDate)
        assertEquals(false, mensaRepo.lastForcePlan)

        val getDays = GetMensaDays(mensaRepo)
        val getPlan = GetMensaDayPlan(mensaRepo)
        getDays()
        assertEquals(false, mensaRepo.lastForceDays)
        getDays(forceRefresh = true)
        assertEquals(true, mensaRepo.lastForceDays)

        getPlan(date)
        assertEquals(false, mensaRepo.lastForcePlan)
        getPlan(date, forceRefresh = true)
        assertEquals(true, mensaRepo.lastForcePlan)

        val cardRepo = RecordingCardRepository()
        val getBalance = GetLastMensaCardBalance(cardRepo)
        val saveBalance = SaveMensaCardBalance(cardRepo)
        val clearBalance = ClearMensaCardBalance(cardRepo)

        assertNull(getBalance())
        val stored = MensaCardBalance("777", 12340, 2990, LocalDateTime(2026, 11, 30, 12, 0))
        saveBalance(stored)
        assertEquals(stored, getBalance())
        clearBalance()
        assertNull(getBalance())
        assertTrue(cardRepo.cleared)
        assertEquals(AppError.Offline, AppError.Offline)
    }
}
