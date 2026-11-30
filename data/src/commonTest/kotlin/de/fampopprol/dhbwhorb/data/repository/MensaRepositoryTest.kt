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
import kotlin.test.assertTrue

class MensaRepositoryTest {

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
}
