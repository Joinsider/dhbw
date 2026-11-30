/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.presentation.mensa

import de.fampopprol.dhbwhorb.core.error.Outcome
import de.fampopprol.dhbwhorb.data.helpers.TimeHelper
import de.fampopprol.dhbwhorb.domain.mensa.MensaDay
import de.fampopprol.dhbwhorb.domain.usecase.ClearMensaCardBalance
import de.fampopprol.dhbwhorb.domain.usecase.GetLastMensaCardBalance
import de.fampopprol.dhbwhorb.domain.usecase.GetMensaDayPlan
import de.fampopprol.dhbwhorb.domain.usecase.GetMensaDays
import de.fampopprol.dhbwhorb.domain.usecase.SaveMensaCardBalance
import de.fampopprol.dhbwhorb.presentation.store.BaseStore
import de.fampopprol.dhbwhorb.presentation.store.EffectScope
import de.fampopprol.dhbwhorb.presentation.store.SessionScopedStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

class MensaStore(
    private val getMensaDays: GetMensaDays,
    private val getMensaDayPlan: GetMensaDayPlan,
    private val getLastMensaCardBalance: GetLastMensaCardBalance,
    private val saveMensaCardBalance: SaveMensaCardBalance,
    private val clearMensaCardBalance: ClearMensaCardBalance,
    scope: CoroutineScope,
    private val today: () -> LocalDate = { TimeHelper.now().date }
) : BaseStore<MensaState, MensaIntent, MensaMsg, MensaEffect>(
    initialState = MensaState(selectedDate = today()),
    scope = scope
), SessionScopedStore {

    override fun dedupeKey(intent: MensaIntent): Any? = when (intent) {
        MensaIntent.EnsureLoaded, MensaIntent.Refresh -> "load"
        is MensaIntent.SelectDate -> "day:${intent.date}"
        else -> null
    }

    override fun immediate(intent: MensaIntent): MensaMsg? = when (intent) {
        MensaIntent.CardScanStarted -> MensaMsg.CardScanStarted
        MensaIntent.CardScanCancelled -> MensaMsg.CardScanCancelled
        MensaIntent.DismissCardError -> MensaMsg.CardErrorDismissed
        else -> null
    }

    override fun reduce(state: MensaState, msg: MensaMsg): MensaState = reduceMensa(state, msg)

    override suspend fun EffectScope<MensaMsg, MensaEffect>.handle(
        intent: MensaIntent,
        state: MensaState
    ) {
        when (intent) {
            MensaIntent.EnsureLoaded -> handleEnsureLoaded(state)
            MensaIntent.Refresh -> handleRefresh(state)
            is MensaIntent.SelectDate -> selectAndLoadDate(intent.date, state)
            MensaIntent.PreviousDay -> {
                val target = adjacentDate(state.selectedDate, state.availableDays, forward = false)
                selectAndLoadDate(target, state)
            }
            MensaIntent.NextDay -> {
                val target = adjacentDate(state.selectedDate, state.availableDays, forward = true)
                selectAndLoadDate(target, state)
            }
            MensaIntent.SelectToday -> {
                selectAndLoadDate(today(), state)
            }
            is MensaIntent.CardScanned -> {
                saveMensaCardBalance(intent.balance)
                emit(MensaMsg.CardBalanceLoaded(intent.balance))
            }
            is MensaIntent.CardScanFailed -> emit(MensaMsg.CardScanFailed(intent.error))
            MensaIntent.ClearCardBalance -> {
                clearMensaCardBalance()
                emit(MensaMsg.CardBalanceCleared)
            }
            MensaIntent.CardScanStarted,
            MensaIntent.CardScanCancelled,
            MensaIntent.DismissCardError -> Unit
        }
    }

    private suspend fun EffectScope<MensaMsg, MensaEffect>.handleEnsureLoaded(state: MensaState) {
        val persistedCard = getLastMensaCardBalance()
        if (persistedCard != state.cardBalance) {
            emit(MensaMsg.CardBalanceLoaded(persistedCard))
        }

        if (state.hasLoaded && state.error == null && state.currentPlan != null) {
            return
        }

        emit(MensaMsg.DaysLoadStarted)
        var targetDate = state.selectedDate
        when (val daysResult = getMensaDays(forceRefresh = false)) {
            is Outcome.Ok -> {
                val days = daysResult.value
                emit(MensaMsg.DaysLoaded(days))
                targetDate = pickInitialDate(current = state.selectedDate, days = days)
                if (targetDate != state.selectedDate) {
                    emit(MensaMsg.DateSelected(targetDate))
                }
            }
            is Outcome.Err -> emit(MensaMsg.DaysFailed(daysResult.error))
        }

        loadDayPlan(targetDate, forceRefresh = false)
    }

    private suspend fun EffectScope<MensaMsg, MensaEffect>.handleRefresh(state: MensaState) {
        emit(MensaMsg.DaysLoadStarted)
        when (val daysResult = getMensaDays(forceRefresh = true)) {
            is Outcome.Ok -> emit(MensaMsg.DaysLoaded(daysResult.value))
            is Outcome.Err -> emit(MensaMsg.DaysFailed(daysResult.error))
        }
        loadDayPlan(state.selectedDate, forceRefresh = true)
    }

    private suspend fun EffectScope<MensaMsg, MensaEffect>.selectAndLoadDate(
        date: LocalDate,
        state: MensaState
    ) {
        emit(MensaMsg.DateSelected(date))
        val cachedPlan = state.dayPlans[date]
        if (cachedPlan == null || cachedPlan.isStale) {
            loadDayPlan(date, forceRefresh = false)
        }
    }

    private suspend fun EffectScope<MensaMsg, MensaEffect>.loadDayPlan(
        date: LocalDate,
        forceRefresh: Boolean
    ) {
        emit(MensaMsg.PlanLoadStarted(date))
        when (val planResult = getMensaDayPlan(date, forceRefresh = forceRefresh)) {
            is Outcome.Ok -> emit(MensaMsg.PlanLoaded(planResult.value))
            is Outcome.Err -> emit(MensaMsg.PlanFailed(planResult.error))
        }
    }

    private fun pickInitialDate(current: LocalDate, days: List<MensaDay>): LocalDate {
        if (days.isEmpty()) return current
        val currentEntry = days.firstOrNull { it.date == current }
        if (currentEntry != null && !currentEntry.isClosed) return current
        val referenceToday = today()
        val nextOpen = days.firstOrNull { !it.isClosed && it.date >= referenceToday }
            ?: days.firstOrNull { !it.isClosed }
        return nextOpen?.date ?: current
    }

    private fun adjacentDate(
        current: LocalDate,
        days: List<MensaDay>,
        forward: Boolean
    ): LocalDate {
        if (days.isEmpty()) {
            return current.plus(if (forward) 1 else -1, DateTimeUnit.DAY)
        }
        val sorted = days.map { it.date }.sorted()
        return if (forward) {
            sorted.firstOrNull { it > current } ?: current.plus(1, DateTimeUnit.DAY)
        } else {
            sorted.lastOrNull { it < current } ?: current.plus(-1, DateTimeUnit.DAY)
        }
    }
}

/**
 * Pure reducer for [MensaState].
 */
fun reduceMensa(state: MensaState, msg: MensaMsg): MensaState = when (msg) {
    MensaMsg.DaysLoadStarted -> state.copy(isLoadingDays = true, error = null)

    is MensaMsg.DaysLoaded -> state.copy(
        availableDays = msg.days,
        isLoadingDays = false,
        hasLoaded = true
    )

    is MensaMsg.DaysFailed -> state.copy(
        isLoadingDays = false,
        error = msg.error
    )

    is MensaMsg.PlanLoadStarted -> state.copy(
        isLoadingPlan = true,
        error = null
    )

    is MensaMsg.PlanLoaded -> state.copy(
        dayPlans = state.dayPlans + (msg.plan.date to msg.plan),
        isLoadingPlan = false,
        error = null,
        hasLoaded = true
    )

    is MensaMsg.PlanFailed -> state.copy(
        isLoadingPlan = false,
        error = msg.error
    )

    is MensaMsg.DateSelected -> state.copy(
        selectedDate = msg.date,
        error = null
    )

    is MensaMsg.CardBalanceLoaded -> state.copy(
        cardBalance = msg.balance,
        isScanningCard = false,
        cardError = null
    )

    MensaMsg.CardScanStarted -> state.copy(
        isScanningCard = true,
        cardError = null
    )

    is MensaMsg.CardScanFailed -> state.copy(
        isScanningCard = false,
        cardError = msg.error
    )

    MensaMsg.CardScanCancelled -> state.copy(
        isScanningCard = false
    )

    MensaMsg.CardBalanceCleared -> state.copy(
        cardBalance = null,
        cardError = null
    )

    MensaMsg.CardErrorDismissed -> state.copy(
        cardError = null
    )
}
