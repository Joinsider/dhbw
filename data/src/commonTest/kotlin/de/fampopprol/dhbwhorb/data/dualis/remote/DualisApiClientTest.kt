/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.data.dualis.remote

import de.fampopprol.dhbwhorb.core.error.AppError
import de.fampopprol.dhbwhorb.core.error.Outcome
import de.fampopprol.dhbwhorb.data.status.MaintenanceFlagClient
import de.fampopprol.dhbwhorb.data.status.MaintenanceMonitor
import de.fampopprol.dhbwhorb.testutil.TestPlatformSettings
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/** While Dualis is in maintenance, nothing leaves the device; the cached data is shown instead. */
class DualisApiClientTest {

    private var requests = 0
    private var status = HttpStatusCode.OK

    private val client = HttpClient(MockEngine {
        requests++
        respond("<html>page</html>", status)
    }) { expectSuccess = false }

    private val settings = TestPlatformSettings()

    private val monitor = MaintenanceMonitor(
        flagClient = MaintenanceFlagClient(client),
        settings = settings,
        language = { "de" },
        clock = { 1_800_000_000_000L },
    )

    private val apiClient = DualisApiClient(client, monitor)

    @Test
    fun get_duringMaintenance_sendsNothing() = runTest {
        settings.setString(MaintenanceMonitor.KEY_SIMULATE, "true")

        assertEquals(Outcome.Err(AppError.Maintenance), apiClient.get("https://dualis.example/page"))
        assertEquals(Outcome.Err(AppError.Maintenance), apiClient.getRawBytes("https://dualis.example/file", null))
        assertEquals(0, requests)
    }

    @Test
    fun afterA503_furtherRequestsAreNotSent() = runTest {
        status = HttpStatusCode.ServiceUnavailable
        assertEquals(Outcome.Err(AppError.Maintenance), apiClient.get("https://dualis.example/page"))

        status = HttpStatusCode.OK
        assertEquals(Outcome.Err(AppError.Maintenance), apiClient.get("https://dualis.example/page"))
        assertEquals(1, requests, "the 503 itself is the only request")
    }

    @Test
    fun get_outsideMaintenance_isSent() = runTest {
        assertIs<Outcome.Ok<String>>(apiClient.get("https://dualis.example/page"))
        assertEquals(1, requests)
    }
}
