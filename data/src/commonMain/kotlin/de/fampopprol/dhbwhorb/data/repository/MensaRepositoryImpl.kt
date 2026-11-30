/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.data.repository

import de.fampopprol.dhbwhorb.core.error.AppError
import de.fampopprol.dhbwhorb.core.error.Outcome
import de.fampopprol.dhbwhorb.data.dualis.demo.DemoDataProvider
import de.fampopprol.dhbwhorb.data.dualis.remote.session.SessionManager
import de.fampopprol.dhbwhorb.data.mensa.OpenMensaApiClient
import de.fampopprol.dhbwhorb.data.mensa.OpenMensaDayDto
import de.fampopprol.dhbwhorb.data.mensa.OpenMensaMealDto
import de.fampopprol.dhbwhorb.data.mensa.OpenMensaMealsResponse
import de.fampopprol.dhbwhorb.data.mensa.toDomain
import de.fampopprol.dhbwhorb.data.storage.database.dao.mensa.MensaDayCacheDao
import de.fampopprol.dhbwhorb.data.storage.database.entities.mensa.MensaDayCacheEntity
import de.fampopprol.dhbwhorb.domain.mensa.MensaDay
import de.fampopprol.dhbwhorb.domain.mensa.MensaDayPlan
import de.fampopprol.dhbwhorb.domain.repository.MensaRepository
import io.github.aakira.napier.Napier
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.Json
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/**
 * Cache-first repository for OpenMensa meal plans and operating days.
 *
 * Caches responses in Room for [CACHE_TTL_MS] (4 hours) to respect OpenMensa's community server
 * guidelines. When a network refresh fails and stale cached data exists, returns that cached plan
 * with [MensaDayPlan.isStale] = `true` and [MensaDayPlan.refreshError] populated.
 */
@OptIn(ExperimentalTime::class)
class MensaRepositoryImpl(
    private val apiClient: OpenMensaApiClient,
    private val dao: MensaDayCacheDao,
    private val sessionManager: SessionManager,
    private val clock: () -> Long = { Clock.System.now().toEpochMilliseconds() }
) : MensaRepository {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    override suspend fun getAvailableDays(forceRefresh: Boolean): Outcome<List<MensaDay>> {
        if (sessionManager.isDemoMode()) {
            val today = Instant.fromEpochMilliseconds(clock())
                .toLocalDateTime(TimeZone.currentSystemDefault()).date
            return Outcome.Ok(DemoDataProvider.demoMensaDays(today))
        }

        val nowMs = clock()
        val cachedRows = runCatching { dao.getAllDays() }
            .getOrElse { e ->
                Napier.w("Failed to read cached mensa days: ${e.message}", e, tag = TAG)
                emptyList()
            }

        val latestIndexFetch = cachedRows.maxOfOrNull { it.daysIndexFetchedAt } ?: 0L
        if (!forceRefresh && cachedRows.isNotEmpty() && latestIndexFetch > 0L && (nowMs - latestIndexFetch) < CACHE_TTL_MS) {
            return Outcome.Ok(cachedRows.mapNotNull { it.toMensaDayOrNull() })
        }

        return when (val result = apiClient.getDays()) {
            is Outcome.Ok -> {
                val updatedEntities = buildUpdatedDayEntities(result.value, cachedRows, nowMs)
                persistDaysIndex(updatedEntities, nowMs)
                Outcome.Ok(updatedEntities.mapNotNull { it.toMensaDayOrNull() })
            }

            is Outcome.Err -> {
                val fallbackDays = cachedRows.mapNotNull { it.toMensaDayOrNull() }
                if (fallbackDays.isEmpty()) {
                    result
                } else {
                    Napier.w("Using cached mensa days after network failure: ${result.error}", tag = TAG)
                    Outcome.Ok(fallbackDays)
                }
            }
        }
    }

    private fun buildUpdatedDayEntities(
        dtos: List<OpenMensaDayDto>,
        cachedRows: List<MensaDayCacheEntity>,
        nowMs: Long
    ): List<MensaDayCacheEntity> {
        val existingByDate = cachedRows.associateBy { it.dateIso }
        return dtos.map { dto ->
            val existing = existingByDate[dto.date]
            val keepMeals = existing != null && existing.isClosed == dto.closed
            MensaDayCacheEntity(
                dateIso = dto.date,
                isClosed = dto.closed,
                mealsJson = if (keepMeals) existing.mealsJson else null,
                fetchedAtTimestamp = if (keepMeals) existing.fetchedAtTimestamp else 0L,
                daysIndexFetchedAt = nowMs
            )
        }
    }

    private suspend fun persistDaysIndex(
        entities: List<MensaDayCacheEntity>,
        nowMs: Long
    ) {
        val cutoff = Instant.fromEpochMilliseconds(nowMs)
            .toLocalDateTime(TimeZone.currentSystemDefault())
            .date
            .plus(-RETENTION_DAYS, DateTimeUnit.DAY)
            .toString()

        runCatching {
            dao.deleteBefore(cutoff)
            if (entities.isNotEmpty()) {
                dao.upsertDays(entities)
            }
        }.onFailure { e ->
            Napier.w("Failed to cache mensa days: ${e.message}", e, tag = TAG)
        }
    }

    override suspend fun getDayPlan(date: LocalDate, forceRefresh: Boolean): Outcome<MensaDayPlan> {
        if (sessionManager.isDemoMode()) {
            val nowDt = Instant.fromEpochMilliseconds(clock())
                .toLocalDateTime(TimeZone.currentSystemDefault())
            return Outcome.Ok(DemoDataProvider.demoMensaPlan(date, nowDt))
        }

        val dateIso = date.toString()
        val nowMs = clock()
        val cached = runCatching { dao.getDay(dateIso) }
            .getOrElse { e ->
                Napier.w("Failed to read cached mensa day $dateIso: ${e.message}", e, tag = TAG)
                null
            }

        val cachedPlan = cached?.takeIf { it.fetchedAtTimestamp > 0L }?.toDayPlanOrNull(date)
        if (!forceRefresh && cached != null && cachedPlan != null && (nowMs - cached.fetchedAtTimestamp) < CACHE_TTL_MS) {
            return Outcome.Ok(cachedPlan)
        }

        return when (val result = apiClient.getMeals(date)) {
            is Outcome.Ok -> {
                val entity = when (val payload = result.value) {
                    is OpenMensaMealsResponse.Meals -> {
                        val isClosed = payload.items.isEmpty() && (cached?.isClosed == true)
                        MensaDayCacheEntity(
                            dateIso = dateIso,
                            isClosed = isClosed,
                            mealsJson = json.encodeToString(payload.items),
                            fetchedAtTimestamp = nowMs,
                            daysIndexFetchedAt = cached?.daysIndexFetchedAt ?: 0L
                        )
                    }

                    OpenMensaMealsResponse.NotAvailable -> MensaDayCacheEntity(
                        dateIso = dateIso,
                        isClosed = true,
                        mealsJson = "[]",
                        fetchedAtTimestamp = nowMs,
                        daysIndexFetchedAt = cached?.daysIndexFetchedAt ?: 0L
                    )
                }

                runCatching { dao.upsertDay(entity) }
                    .onFailure { e -> Napier.w("Failed to cache mensa plan $dateIso: ${e.message}", e, tag = TAG) }

                val plan = when (val payload = result.value) {
                    is OpenMensaMealsResponse.Meals -> MensaDayPlan(
                        date = date,
                        isClosed = entity.isClosed,
                        meals = payload.items.map { it.toDomain() },
                        fetchedAt = epochMsToLocalDateTime(nowMs)
                    )

                    OpenMensaMealsResponse.NotAvailable -> MensaDayPlan(
                        date = date,
                        isClosed = true,
                        meals = emptyList(),
                        fetchedAt = epochMsToLocalDateTime(nowMs)
                    )
                }
                Outcome.Ok(plan)
            }

            is Outcome.Err -> {
                if (cachedPlan != null) {
                    Napier.w("Serving stale mensa cache for $dateIso: ${result.error}", tag = TAG)
                    Outcome.Ok(cachedPlan.copy(isStale = true, refreshError = result.error))
                } else {
                    result
                }
            }
        }
    }

    override suspend fun clearCache() {
        runCatching { dao.deleteAll() }
            .onFailure { e -> Napier.w("Failed to clear mensa cache: ${e.message}", e, tag = TAG) }
    }

    private fun MensaDayCacheEntity.toMensaDayOrNull(): MensaDay? = runCatching {
        MensaDay(date = LocalDate.parse(dateIso), isClosed = isClosed)
    }.getOrNull()

    private fun MensaDayCacheEntity.toDayPlanOrNull(
        date: LocalDate,
        isStale: Boolean = false,
        refreshError: AppError? = null
    ): MensaDayPlan? {
        if (isClosed) {
            return MensaDayPlan(
                date = date,
                isClosed = true,
                meals = emptyList(),
                fetchedAt = epochMsToLocalDateTime(fetchedAtTimestamp),
                isStale = isStale,
                refreshError = refreshError
            )
        }
        val rawJson = mealsJson ?: return null
        val dtos = runCatching { json.decodeFromString<List<OpenMensaMealDto>>(rawJson) }.getOrNull()
            ?: return null
        return MensaDayPlan(
            date = date,
            isClosed = false,
            meals = dtos.map { it.toDomain() },
            fetchedAt = epochMsToLocalDateTime(fetchedAtTimestamp),
            isStale = isStale,
            refreshError = refreshError
        )
    }

    private fun epochMsToLocalDateTime(epochMs: Long): LocalDateTime =
        Instant.fromEpochMilliseconds(epochMs).toLocalDateTime(TimeZone.currentSystemDefault())

    companion object {
        private const val TAG = "MensaRepositoryImpl"
        const val CACHE_TTL_MS: Long = 4L * 60L * 60L * 1000L
        private const val RETENTION_DAYS = 14
    }
}
