/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.data.repository

import de.fampopprol.dhbwhorb.core.error.AppError
import de.fampopprol.dhbwhorb.core.error.Outcome
import de.fampopprol.dhbwhorb.data.dualis.remote.session.SessionManager
import de.fampopprol.dhbwhorb.data.mensa.OpenMensaApiClient
import de.fampopprol.dhbwhorb.data.storage.credentials.FakeSecureStorage
import de.fampopprol.dhbwhorb.data.storage.database.entities.mensa.MensaDayCacheEntity
import de.fampopprol.dhbwhorb.domain.mensa.MensaDay
import de.fampopprol.dhbwhorb.domain.mensa.MensaDayPlan
import de.fampopprol.dhbwhorb.testutil.InMemoryMensaDayCacheDao
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MensaRepositoryTest {

    private class ThrowingDao(
        private val failReads: Boolean = false,
        private val failWrites: Boolean = false
    ) : InMemoryMensaDayCacheDao() {
        override suspend fun getAllDays(): List<MensaDayCacheEntity> {
            if (failReads) throw IllegalStateException("read error")
            return super.getAllDays()
        }

        override suspend fun getDay(dateIso: String): MensaDayCacheEntity? {
            if (failReads) throw IllegalStateException("getDay error")
            return super.getDay(dateIso)
        }

        override suspend fun upsertDay(day: MensaDayCacheEntity) {
            if (failWrites) throw IllegalStateException("upsertDay error")
            super.upsertDay(day)
        }

        override suspend fun upsertDays(days: List<MensaDayCacheEntity>) {
            if (failWrites) throw IllegalStateException("upsertDays error")
            super.upsertDays(days)
        }

        override suspend fun deleteAll() {
            if (failWrites) throw IllegalStateException("deleteAll error")
            super.deleteAll()
        }
    }

    private val targetDate = LocalDate(2026, 11, 30)

    @Test
    fun cacheHitWithinTtlAvoidsNetwork_andExpiredCacheRefetches() = runTest {
        var nowMs = 1_796_040_000_000L
        var networkCalls = 0
        var failing = false

        val client = HttpClient(MockEngine {
            networkCalls++
            if (failing) {
                respond("Down", HttpStatusCode.ServiceUnavailable)
            } else {
                respond(
                    content = """[{"id":1,"name":"Käsespätzle","category":"Hauptgericht","prices":{"students":4.5},"notes":["vegetarisch"]}]""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                )
            }
        })
        val repo = MensaRepositoryImpl(
            apiClient = OpenMensaApiClient(client),
            dao = InMemoryMensaDayCacheDao(),
            sessionManager = SessionManager(FakeSecureStorage()),
            clock = { nowMs }
        )

        // First call populates cache
        val first = assertIs<Outcome.Ok<MensaDayPlan>>(repo.getDayPlan(targetDate))
        assertEquals(1, networkCalls)
        assertFalse(first.value.isStale)
        assertEquals("Käsespätzle", first.value.meals.single().name)

        // Within 4h TTL -> served from cache without network call
        nowMs += 60 * 60 * 1000L
        val second = assertIs<Outcome.Ok<MensaDayPlan>>(repo.getDayPlan(targetDate))
        assertEquals(1, networkCalls)
        assertFalse(second.value.isStale)

        // After 4h TTL when server fails -> stale cache returned with refreshError
        nowMs += MensaRepositoryImpl.CACHE_TTL_MS
        failing = true
        val third = assertIs<Outcome.Ok<MensaDayPlan>>(repo.getDayPlan(targetDate))
        assertEquals(2, networkCalls)
        assertTrue(third.value.isStale)
        assertEquals(AppError.Http(503), third.value.refreshError)
        assertEquals("Käsespätzle", third.value.meals.single().name)
    }

    @Test
    fun networkFailureWithoutCache_returnsError() = runTest {
        val client = HttpClient(MockEngine {
            respond("Error", HttpStatusCode.InternalServerError)
        })
        val repo = MensaRepositoryImpl(
            apiClient = OpenMensaApiClient(client),
            dao = InMemoryMensaDayCacheDao(),
            sessionManager = SessionManager(FakeSecureStorage())
        )

        val err = assertIs<Outcome.Err>(repo.getDayPlan(targetDate))
        assertEquals(AppError.Http(500), err.error)
    }

    @Test
    fun demoMode_bypassesNetwork() = runTest {
        var networkCalls = 0
        val client = HttpClient(MockEngine {
            networkCalls++
            respond("[]", HttpStatusCode.OK)
        })
        val sessionManager = SessionManager(FakeSecureStorage()).apply { setDemoMode(true) }
        val repo = MensaRepositoryImpl(
            apiClient = OpenMensaApiClient(client),
            dao = InMemoryMensaDayCacheDao(),
            sessionManager = sessionManager
        )

        val days = assertIs<Outcome.Ok<List<MensaDay>>>(repo.getAvailableDays())
        val plan = assertIs<Outcome.Ok<MensaDayPlan>>(repo.getDayPlan(targetDate))
        assertEquals(0, networkCalls)
        assertTrue(days.value.isNotEmpty())
        assertTrue(plan.value.meals.isNotEmpty())
    }

    @Test
    fun getDayPlan_preservesClosedStatusWhenOpenMensaReturnsEmptyArray() = runTest {
        val saturday = LocalDate(2026, 12, 5)
        val client = HttpClient(MockEngine { request ->
            val path = request.url.encodedPath
            if (path.endsWith("/days")) {
                respond(
                    content = """[{"date":"2026-12-05","closed":true}]""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                )
            } else {
                respond(
                    content = "[]",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                )
            }
        })
        val repo = MensaRepositoryImpl(
            apiClient = OpenMensaApiClient(client),
            dao = InMemoryMensaDayCacheDao(),
            sessionManager = SessionManager(FakeSecureStorage())
        )

        val initialDays = assertIs<Outcome.Ok<List<MensaDay>>>(repo.getAvailableDays())
        assertTrue(initialDays.value.single().isClosed)

        val plan = assertIs<Outcome.Ok<MensaDayPlan>>(repo.getDayPlan(saturday))
        assertTrue(plan.value.isClosed)
        assertTrue(plan.value.meals.isEmpty())

        val cachedDays = assertIs<Outcome.Ok<List<MensaDay>>>(repo.getAvailableDays())
        assertTrue(cachedDays.value.single().isClosed)
    }

    @Test
    fun getAvailableDays_coversTtlCacheHitForceRefreshKeepMealsFallbackAndCorruptRows() = runTest {
        var nowMs = 1_796_040_000_000L
        var daysCalls = 0
        var daysPayload = """[{"date":"2026-11-30","closed":false}]"""
        var failNetwork = false
        val dao = InMemoryMensaDayCacheDao()

        val client = HttpClient(MockEngine { request ->
            if (request.url.encodedPath.endsWith("/days")) {
                daysCalls++
                if (failNetwork) {
                    respond("Down", HttpStatusCode.ServiceUnavailable)
                } else {
                    respond(
                        content = daysPayload,
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                    )
                }
            } else {
                respond(
                    content = """[{"id":1,"name":"Pasta","category":"Haupt","prices":{"students":3.5},"notes":[]}]""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                )
            }
        })
        val repo = MensaRepositoryImpl(
            apiClient = OpenMensaApiClient(client),
            dao = dao,
            sessionManager = SessionManager(FakeSecureStorage()),
            clock = { nowMs }
        )

        // Fetch days + meals so mealsJson is populated
        assertIs<Outcome.Ok<List<MensaDay>>>(repo.getAvailableDays())
        assertIs<Outcome.Ok<MensaDayPlan>>(repo.getDayPlan(targetDate))
        assertEquals(1, daysCalls)

        // Cache hit within TTL avoids network
        nowMs += 60_000L
        assertIs<Outcome.Ok<List<MensaDay>>>(repo.getAvailableDays())
        assertEquals(1, daysCalls)

        // forceRefresh with same closed flag preserves mealsJson
        assertIs<Outcome.Ok<List<MensaDay>>>(repo.getAvailableDays(forceRefresh = true))
        assertEquals(2, daysCalls)
        assertFalse(dao.getDay("2026-11-30")?.mealsJson.isNullOrEmpty())

        // forceRefresh where closed flag flips clears cached mealsJson
        daysPayload = """[{"date":"2026-11-30","closed":true},{"date":"bad-date","closed":false}]"""
        val flipped = assertIs<Outcome.Ok<List<MensaDay>>>(repo.getAvailableDays(forceRefresh = true))
        assertEquals(1, flipped.value.size)
        assertNull(dao.getDay("2026-11-30")?.mealsJson)

        // After TTL, network failure falls back to cached rows
        nowMs += MensaRepositoryImpl.CACHE_TTL_MS
        failNetwork = true
        val fallback = assertIs<Outcome.Ok<List<MensaDay>>>(repo.getAvailableDays())
        assertEquals(1, fallback.value.size)

        // clearCache removes everything; then empty cache + network failure returns Err
        repo.clearCache()
        assertNull(dao.getDay("2026-11-30"))
        val err = assertIs<Outcome.Err>(repo.getAvailableDays())
        assertEquals(AppError.Http(503), err.error)

        // Empty API list returns empty Ok list
        failNetwork = false
        daysPayload = "[]"
        val emptyOk = assertIs<Outcome.Ok<List<MensaDay>>>(repo.getAvailableDays(forceRefresh = true))
        assertTrue(emptyOk.value.isEmpty())
    }

    @Test
    fun getDayPlan_covers404NotAvailableCacheHitForceRefreshAndCorruptCacheJson() = runTest {
        var nowMs = 1_796_040_000_000L
        var mealCalls = 0
        val dao = InMemoryMensaDayCacheDao()

        val client = HttpClient(MockEngine {
            mealCalls++
            if (mealCalls == 1) {
                respond("Not Found", HttpStatusCode.NotFound)
            } else {
                respond(
                    content = """[{"id":2,"name":"Salat","category":"Beilage","prices":{"students":1.5},"notes":[]}]""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                )
            }
        })
        val repo = MensaRepositoryImpl(
            apiClient = OpenMensaApiClient(client),
            dao = dao,
            sessionManager = SessionManager(FakeSecureStorage()),
            clock = { nowMs }
        )

        // 404 stores isClosed = true
        val notAvail = assertIs<Outcome.Ok<MensaDayPlan>>(repo.getDayPlan(targetDate))
        assertTrue(notAvail.value.isClosed)
        assertTrue(notAvail.value.meals.isEmpty())
        assertEquals(1, mealCalls)

        // Within TTL, cached closed plan is returned without network
        val cachedClosed = assertIs<Outcome.Ok<MensaDayPlan>>(repo.getDayPlan(targetDate))
        assertTrue(cachedClosed.value.isClosed)
        assertEquals(1, mealCalls)

        // forceRefresh bypasses cache
        val refreshed = assertIs<Outcome.Ok<MensaDayPlan>>(repo.getDayPlan(targetDate, forceRefresh = true))
        assertFalse(refreshed.value.isClosed)
        assertEquals("Salat", refreshed.value.meals.single().name)
        assertEquals(2, mealCalls)

        // Corrupt mealsJson or null mealsJson triggers network fetch cleanly
        dao.upsertDay(
            MensaDayCacheEntity(
                dateIso = targetDate.toString(),
                isClosed = false,
                mealsJson = "{corrupt",
                fetchedAtTimestamp = nowMs,
                daysIndexFetchedAt = nowMs
            )
        )
        assertIs<Outcome.Ok<MensaDayPlan>>(repo.getDayPlan(targetDate))
        assertEquals(3, mealCalls)

        dao.upsertDay(
            MensaDayCacheEntity(
                dateIso = targetDate.toString(),
                isClosed = false,
                mealsJson = null,
                fetchedAtTimestamp = nowMs,
                daysIndexFetchedAt = nowMs
            )
        )
        assertIs<Outcome.Ok<MensaDayPlan>>(repo.getDayPlan(targetDate))
        assertEquals(4, mealCalls)
    }

    @Test
    fun repositoryHandlesDaoExceptions_andDemoWeekendPlan() = runTest {
        val client = HttpClient(MockEngine { request ->
            if (request.url.encodedPath.endsWith("/days")) {
                respond(
                    content = """[{"date":"2026-11-30","closed":false}]""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                )
            } else {
                respond(
                    content = """[{"id":1,"name":"Essen","category":"Haupt","prices":{},"notes":[]}]""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                )
            }
        })
        val repo = MensaRepositoryImpl(
            apiClient = OpenMensaApiClient(client),
            dao = ThrowingDao(failReads = true, failWrites = true),
            sessionManager = SessionManager(FakeSecureStorage())
        )

        assertIs<Outcome.Ok<List<MensaDay>>>(repo.getAvailableDays())
        assertIs<Outcome.Ok<MensaDayPlan>>(repo.getDayPlan(targetDate))
        repo.clearCache()

        // Demo mode weekend coverage
        val demoSession = SessionManager(FakeSecureStorage()).apply { setDemoMode(true) }
        val demoRepo = MensaRepositoryImpl(
            apiClient = OpenMensaApiClient(client),
            dao = InMemoryMensaDayCacheDao(),
            sessionManager = demoSession
        )
        val saturdayPlan = assertIs<Outcome.Ok<MensaDayPlan>>(demoRepo.getDayPlan(LocalDate(2026, 12, 5)))
        assertTrue(saturdayPlan.value.isClosed)
        assertTrue(saturdayPlan.value.meals.isEmpty())
    }
}
