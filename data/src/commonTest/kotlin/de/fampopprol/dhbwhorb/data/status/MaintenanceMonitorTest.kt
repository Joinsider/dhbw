/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.data.status

import de.fampopprol.dhbwhorb.core.error.AppError
import de.fampopprol.dhbwhorb.core.error.Outcome
import de.fampopprol.dhbwhorb.domain.model.ServiceStatus
import de.fampopprol.dhbwhorb.testutil.TestPlatformSettings
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes

class MaintenanceMonitorTest {

    /** Hands out a scripted answer and counts how often the flag was asked for. */
    private class FakeFlagClient(
        var result: Outcome<String> = Outcome.Err(AppError.Offline),
    ) : MaintenanceFlagClient(HttpClient(MockEngine { respond("", HttpStatusCode.OK) })) {
        var calls = 0
            private set
        var lastUrl: String? = null
            private set

        override suspend fun fetch(url: String): Outcome<String> {
            calls++
            lastUrl = url
            return result
        }
    }

    private companion object {
        /** 2027-01-10 12:00 UTC. */
        const val NOW_ISO = "2027-01-10T12:00:00Z"

        fun at(iso: String): Long = MaintenanceFlagParser.epochMillis(iso)!!

        const val NO_WINDOWS = """{"version":1,"maintenance":false}"""

        const val MAINTENANCE_NOW =
            """{"version":1,"maintenance":true,"until":"2027-01-10T18:00:00Z",""" +
                """"message":{"de":"Wartung bis 18 Uhr","en":"Maintenance until 6 pm"}}"""

        fun windowFlag(from: String, until: String?, message: String = "Wartung"): String {
            val untilPart = until?.let { ""","until":"$it"""" }.orEmpty()
            return """{"version":1,"windows":[{"from":"$from"$untilPart,"message":{"de":"$message","en":"$message"}}]}"""
        }
    }

    private var now = at(NOW_ISO)
    private var language = "de"
    private val settings = TestPlatformSettings()
    private val client = FakeFlagClient()

    private fun monitor(): MaintenanceMonitor = MaintenanceMonitor(
        flagClient = client,
        settings = settings,
        language = { language },
        clock = { now },
    )

    // --- what the status says for a given flag -------------------------------------------------

    @Test
    fun noFlag_isAvailable() = runTest {
        val monitor = monitor()

        monitor.refresh(force = true)

        assertEquals(ServiceStatus.Available, monitor.status.value)
    }

    @Test
    fun maintenanceSwitchedOn_isMaintenanceNotDetected_withTheMessageForTheLanguage() = runTest {
        client.result = Outcome.Ok(MAINTENANCE_NOW)
        val monitor = monitor()

        language = "de"
        monitor.refresh(force = true)
        assertEquals(
            ServiceStatus.Maintenance(at("2027-01-10T18:00:00Z"), "Wartung bis 18 Uhr", detected = false),
            monitor.status.value,
        )

        // A language the flag has no text for falls back to English.
        language = "fr"
        monitor.refresh(force = true)
        assertEquals(
            ServiceStatus.Maintenance(at("2027-01-10T18:00:00Z"), "Maintenance until 6 pm", detected = false),
            monitor.status.value,
        )
    }

    @Test
    fun windowActiveNow_isMaintenanceUntilItsEnd() = runTest {
        client.result = Outcome.Ok(windowFlag(from = "2027-01-10T08:00:00Z", until = "2027-01-10T20:00:00Z"))
        val monitor = monitor()

        monitor.refresh(force = true)

        assertEquals(
            ServiceStatus.Maintenance(at("2027-01-10T20:00:00Z"), "Wartung", detected = false),
            monitor.status.value,
        )
    }

    @Test
    fun windowStartingInTwoDays_isAnnounced() = runTest {
        client.result = Outcome.Ok(windowFlag(from = "2027-01-12T12:00:00Z", until = "2027-01-12T18:00:00Z"))
        val monitor = monitor()

        monitor.refresh(force = true)

        assertEquals(
            ServiceStatus.Announced(at("2027-01-12T12:00:00Z"), at("2027-01-12T18:00:00Z"), "Wartung"),
            monitor.status.value,
        )
    }

    @Test
    fun windowStartingInFiveDays_isNotShownYet() = runTest {
        client.result = Outcome.Ok(windowFlag(from = "2027-01-15T12:00:00Z", until = "2027-01-15T18:00:00Z"))
        val monitor = monitor()

        monitor.refresh(force = true)

        assertEquals(ServiceStatus.Available, monitor.status.value)
    }

    @Test
    fun windowThatEnded_isAvailableAgain() = runTest {
        client.result = Outcome.Ok(windowFlag(from = "2027-01-09T00:00:00Z", until = "2027-01-10T06:00:00Z"))
        val monitor = monitor()

        monitor.refresh(force = true)

        assertEquals(ServiceStatus.Available, monitor.status.value)
    }

    @Test
    fun announcedWindow_startsByTheClock_withoutAnotherFetch() = runTest {
        client.result = Outcome.Ok(windowFlag(from = "2027-01-11T12:00:00Z", until = "2027-01-11T18:00:00Z"))
        val monitor = monitor()
        monitor.refresh(force = true)
        assertEquals(1, client.calls)

        // Two days later the window is active; the status follows the clock, not a request.
        now = at("2027-01-11T12:00:00Z")
        assertTrue(monitor.isActive())

        assertEquals(
            ServiceStatus.Maintenance(at("2027-01-11T18:00:00Z"), "Wartung", detected = false),
            monitor.status.value,
        )
        assertEquals(1, client.calls)
    }

    // --- fetching ------------------------------------------------------------------------------

    @Test
    fun withinTheTimeToLive_theFlagIsFetchedOnlyOnce() = runTest {
        client.result = Outcome.Ok(NO_WINDOWS)
        val monitor = monitor()

        monitor.refresh()
        now += MaintenanceMonitor.FLAG_TTL.inWholeMilliseconds - 1.minutes.inWholeMilliseconds
        monitor.refresh()

        assertEquals(1, client.calls)
    }

    @Test
    fun afterTheTimeToLive_theFlagIsFetchedAgain() = runTest {
        client.result = Outcome.Ok(NO_WINDOWS)
        val monitor = monitor()

        monitor.refresh()
        now += MaintenanceMonitor.FLAG_TTL.inWholeMilliseconds
        monitor.refresh()

        assertEquals(2, client.calls)
    }

    @Test
    fun forcedRefresh_fetchesEvenWhenTheCopyIsFresh() = runTest {
        client.result = Outcome.Ok(NO_WINDOWS)
        val monitor = monitor()

        monitor.refresh()
        monitor.refresh(force = true)

        assertEquals(2, client.calls)
    }

    @Test
    fun aFailedFetch_keepsTheLastGoodFlag() = runTest {
        client.result = Outcome.Ok(MAINTENANCE_NOW)
        val monitor = monitor()
        monitor.refresh(force = true)
        assertTrue(monitor.status.value is ServiceStatus.Maintenance)

        // The flag's server has a bad minute, a while later: the announced maintenance stays.
        client.result = Outcome.Err(AppError.Http(502))
        now += MaintenanceMonitor.FLAG_TTL.inWholeMilliseconds + 1.minutes.inWholeMilliseconds
        monitor.refresh()

        assertEquals(2, client.calls)
        assertEquals(
            ServiceStatus.Maintenance(at("2027-01-10T18:00:00Z"), "Wartung bis 18 Uhr", detected = false),
            monitor.status.value,
        )
    }

    @Test
    fun aTestUrl_isFetchedInsteadOfThePublishedFlag() = runTest {
        settings.setString(MaintenanceMonitor.KEY_FLAG_URL, "http://localhost:8765/maintenance.json")
        client.result = Outcome.Ok(MAINTENANCE_NOW)
        val monitor = monitor()

        monitor.refresh()

        assertEquals("http://localhost:8765/maintenance.json", client.lastUrl)
        assertTrue(monitor.status.value is ServiceStatus.Maintenance)
    }

    @Test
    fun removingTheTestUrl_dropsTheTestFlag_evenWhenThePublishedOneCannotBeFetched() = runTest {
        settings.setString(MaintenanceMonitor.KEY_FLAG_URL, "http://localhost:8765/maintenance.json")
        client.result = Outcome.Ok(MAINTENANCE_NOW)
        val monitor = monitor()
        monitor.refresh()
        assertTrue(monitor.status.value is ServiceStatus.Maintenance)

        // Within the time to live, and the published flag is a 404 — the test copy still goes.
        settings.remove(MaintenanceMonitor.KEY_FLAG_URL)
        client.result = Outcome.Err(AppError.Http(404))
        monitor.refresh()

        assertEquals(2, client.calls)
        assertEquals(MaintenanceFlagClient.DEFAULT_URL, client.lastUrl)
        assertEquals(ServiceStatus.Available, monitor.status.value)
    }

    // --- detection from Dualis' own answers ----------------------------------------------------

    @Test
    fun reportedDetection_isMaintenanceDetected() {
        val monitor = monitor()

        monitor.reportDetected()

        assertEquals(ServiceStatus.Maintenance(untilEpochMillis = null, message = null, detected = true), monitor.status.value)
        assertTrue(monitor.isActive())
    }

    @Test
    fun aDetectionLapsesAfterThirtyMinutesOfClock() {
        val monitor = monitor()
        monitor.reportDetected()

        now += MaintenanceMonitor.DETECTION_TTL.inWholeMilliseconds - 1.minutes.inWholeMilliseconds
        assertTrue(monitor.isActive(), "still inside the detection's time to live")

        now += 1.minutes.inWholeMilliseconds
        assertFalse(monitor.isActive())
        assertEquals(ServiceStatus.Available, monitor.status.value)
    }

    @Test
    fun aReachablePage_clearsTheDetection() {
        val monitor = monitor()
        monitor.reportDetected()
        assertTrue(monitor.isActive())

        monitor.reportReachable()

        assertFalse(monitor.isActive())
        assertEquals(ServiceStatus.Available, monitor.status.value)
    }

    // --- the switch and the simulation ---------------------------------------------------------

    @Test
    fun switchingTheCheckOff_ignoresTheStoredFlagAndFetchesNothing() = runTest {
        client.result = Outcome.Ok(MAINTENANCE_NOW)
        val monitor = monitor()
        monitor.refresh(force = true)
        assertTrue(monitor.status.value is ServiceStatus.Maintenance)

        monitor.setStatusCheckEnabled(false)
        val callsBefore = client.calls
        monitor.refresh(force = true)

        assertFalse(monitor.isStatusCheckEnabled())
        assertEquals(ServiceStatus.Available, monitor.status.value)
        assertEquals(callsBefore, client.calls, "a switched-off check asks nobody")
        assertNull(settings.getStringOrNull(MaintenanceMonitor.KEY_FLAG), "the last copy is dropped too")
    }

    @Test
    fun aStoredFlag_isIgnoredWhileTheCheckIsOff() = runTest {
        settings.setString(MaintenanceMonitor.KEY_ENABLED, "false")
        settings.setString(MaintenanceMonitor.KEY_FLAG, MAINTENANCE_NOW)
        val monitor = monitor()

        monitor.refresh()

        assertEquals(ServiceStatus.Available, monitor.status.value)
        assertEquals(0, client.calls)
    }

    @Test
    fun theSimulationKey_makesDualisLookInMaintenance() = runTest {
        settings.setString(MaintenanceMonitor.KEY_SIMULATE, "true")
        val monitor = monitor()

        monitor.refresh()

        assertEquals(ServiceStatus.Maintenance(untilEpochMillis = null, message = null, detected = false), monitor.status.value)
    }

    // --- the message --------------------------------------------------------------------------

    @Test
    fun aLongMessageIsTruncatedAndControlCharactersAreRemoved() = runTest {
        // \u0007 is a bell; the JSON escape is written out so the parser has to decode it.
        client.result = Outcome.Ok(
            """{"version":1,"maintenance":true,"message":{"de":"Wart\u0007ung${"x".repeat(400)}"}}"""
        )
        val monitor = monitor()

        monitor.refresh(force = true)

        val message = (monitor.status.value as ServiceStatus.Maintenance).message
        assertEquals("Wartung" + "x".repeat(300 - "Wartung".length), message)
    }
}
