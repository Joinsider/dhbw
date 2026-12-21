/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.data.dualis.remote.session

import de.fampopprol.dhbwhorb.core.error.AppError
import de.fampopprol.dhbwhorb.core.error.Outcome
import de.fampopprol.dhbwhorb.data.dualis.remote.models.AuthData
import de.fampopprol.dhbwhorb.data.dualis.remote.services.AuthenticationService
import de.fampopprol.dhbwhorb.data.status.MaintenanceFlagClient
import de.fampopprol.dhbwhorb.data.status.MaintenanceMonitor
import de.fampopprol.dhbwhorb.data.storage.credentials.FakeSecureStorage
import de.fampopprol.dhbwhorb.domain.model.Session
import de.fampopprol.dhbwhorb.testutil.TestPlatformSettings
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import io.ktor.utils.io.ByteReadChannel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The three Dualis services all react to an unusable session by re-authenticating, and the app
 * loads three screens at once on start. The previous `isReAuthenticating` boolean let the first
 * caller through and told the rest "already in progress", so their requests failed even though a
 * fresh session arrived moments later. These tests pin down that this no longer happens.
 */
class ReAuthenticatorTest {

    private class CountingAuthService(
        sessionManager: SessionManager,
        private val gate: CompletableDeferred<Unit>? = null,
        private val result: () -> Outcome<Session>
    ) : AuthenticationService(
        sessionManager = sessionManager,
        client = HttpClient(MockEngine { respond(ByteReadChannel(""), HttpStatusCode.OK) }) {
            expectSuccess = false
        }
    ) {
        var loginCount = 0
            private set

        override suspend fun login(username: String, password: String): Outcome<Session> {
            loginCount++
            gate?.await()
            return result()
        }
    }

    private fun sessionManagerWithCredentials(): SessionManager =
        SessionManager(FakeSecureStorage()).apply { storeCredentials("user@hb.dhbw-stuttgart.de", "pw") }

    @Test
    fun concurrentCallers_shareASingleLogin() = runTest {
        val sessionManager = sessionManagerWithCredentials()
        val gate = CompletableDeferred<Unit>()
        val authService = CountingAuthService(sessionManager, gate) {
            Outcome.Ok(Session(userFullName = "Test User"))
        }
        val reAuthenticator = ReAuthenticator(sessionManager, authService)

        // All three start before any of them can finish, which is the situation the old flag
        // handled by rejecting two of them.
        val calls = List(3) { async { reAuthenticator.reAuthenticate() } }
        // Let all three reach the gate before any of them can finish; otherwise the first one
        // completes and the others simply start a new attempt, which is not the race being tested.
        runCurrent()
        gate.complete(Unit)
        val results = calls.map { it.await() }

        assertEquals(1, authService.loginCount, "Dualis must see exactly one login attempt")
        assertTrue(results.all { it is Outcome.Ok }, "every caller receives the shared session")
    }

    @Test
    fun afterCompletion_theNextCallerStartsAFreshLogin() = runTest {
        val sessionManager = sessionManagerWithCredentials()
        val authService = CountingAuthService(sessionManager) {
            Outcome.Ok(Session(userFullName = "Test User"))
        }
        val reAuthenticator = ReAuthenticator(sessionManager, authService)

        reAuthenticator.reAuthenticate()
        reAuthenticator.reAuthenticate()

        assertEquals(2, authService.loginCount, "a finished attempt must not be reused")
    }

    @Test
    fun aFailedLogin_isReportedToEveryWaitingCaller() = runTest {
        val sessionManager = sessionManagerWithCredentials()
        val gate = CompletableDeferred<Unit>()
        val authService = CountingAuthService(sessionManager, gate) {
            Outcome.Err(AppError.InvalidCredentials)
        }
        val reAuthenticator = ReAuthenticator(sessionManager, authService)

        val calls = List(3) { async { reAuthenticator.reAuthenticate() } }
        runCurrent()
        gate.complete(Unit)
        val results = calls.map { it.await() }

        assertEquals(1, authService.loginCount)
        assertTrue(
            results.all { it == Outcome.Err(AppError.InvalidCredentials) },
            "followers must learn why the login failed, not just that it did"
        )
    }

    @Test
    fun withoutStoredCredentials_whileTheStoreIsLocked_itReportsStorageNotNoCredentials() = runTest {
        // Before the first unlock the keychain answers "nothing" for items that exist. That must
        // not look like a logged-out user, or the login screen replaces a working session.
        val storage = FakeSecureStorage().apply { isLocked = true }
        val sessionManager = SessionManager(storage)
        val authService = CountingAuthService(sessionManager) {
            Outcome.Ok(Session(userFullName = null))
        }
        val reAuthenticator = ReAuthenticator(sessionManager, authService)

        assertEquals(
            Outcome.Err(AppError.Storage("credential store locked")),
            reAuthenticator.reAuthenticate()
        )
        assertEquals(0, authService.loginCount)
    }

    @Test
    fun withoutStoredCredentials_whileTheStoreIsReadable_itReportsNoCredentials() = runTest {
        val storage = FakeSecureStorage().apply { isLocked = false }
        val sessionManager = SessionManager(storage)
        val authService = CountingAuthService(sessionManager) {
            Outcome.Ok(Session(userFullName = null))
        }
        val reAuthenticator = ReAuthenticator(sessionManager, authService)

        assertEquals(Outcome.Err(AppError.NoCredentials), reAuthenticator.reAuthenticate())
    }

    @Test
    fun withoutStoredCredentials_itReportsNoCredentials() = runTest {
        val sessionManager = SessionManager(FakeSecureStorage())
        val authService = CountingAuthService(sessionManager) {
            Outcome.Ok(Session(userFullName = null))
        }
        val reAuthenticator = ReAuthenticator(sessionManager, authService)

        assertEquals(Outcome.Err(AppError.NoCredentials), reAuthenticator.reAuthenticate())
        assertEquals(0, authService.loginCount, "there is nothing to log in with")
    }

    /** A monitor that is idle unless the test makes it otherwise; no flag is ever fetched here. */
    private fun maintenanceMonitor(simulate: Boolean = false): MaintenanceMonitor {
        val settings = TestPlatformSettings()
        if (simulate) settings.setString(MaintenanceMonitor.KEY_SIMULATE, "true")
        return MaintenanceMonitor(
            flagClient = MaintenanceFlagClient(HttpClient(MockEngine { respond("", HttpStatusCode.OK) })),
            settings = settings,
            language = { "de" },
            clock = { 1_800_000_000_000L },
        )
    }

    @Test
    fun duringMaintenance_noLoginIsAttempted_andTheSessionIsKept() = runTest {
        val sessionManager = sessionManagerWithCredentials().apply {
            storeAuthData(AuthData(sessionId = "123", authToken = "token"))
        }
        val authService = CountingAuthService(sessionManager) {
            Outcome.Err(AppError.InvalidCredentials)
        }
        val reAuthenticator = ReAuthenticator(sessionManager, authService, maintenanceMonitor(simulate = true))

        assertEquals(Outcome.Err(AppError.Maintenance), reAuthenticator.reAuthenticate())
        assertEquals(0, authService.loginCount, "no password is sent to Dualis during maintenance")
        assertEquals(0, sessionManager.autoLoginGuard.failures)
        assertEquals("123", sessionManager.getAuthData()?.sessionId, "the session must outlive the maintenance")
    }

    @Test
    fun afterDualisReportedMaintenance_noLoginIsAttempted() = runTest {
        val sessionManager = sessionManagerWithCredentials()
        val authService = CountingAuthService(sessionManager) {
            Outcome.Err(AppError.InvalidCredentials)
        }
        val monitor = maintenanceMonitor().apply { reportDetected() }
        val reAuthenticator = ReAuthenticator(sessionManager, authService, monitor)

        assertEquals(Outcome.Err(AppError.Maintenance), reAuthenticator.reAuthenticate())
        assertEquals(0, authService.loginCount)
        assertEquals(0, sessionManager.autoLoginGuard.failures)
    }

    @Test
    fun maintenanceStartingDuringTheLogin_aRejection_isNotCounted() = runTest {
        val sessionManager = sessionManagerWithCredentials()
        val monitor = maintenanceMonitor()
        val authService = CountingAuthService(sessionManager) {
            monitor.reportDetected()
            Outcome.Err(AppError.InvalidCredentials)
        }
        val reAuthenticator = ReAuthenticator(sessionManager, authService, monitor)

        assertEquals(Outcome.Err(AppError.Maintenance), reAuthenticator.reAuthenticate())
        assertEquals(1, authService.loginCount)
        assertEquals(0, sessionManager.autoLoginGuard.failures)
    }

    @Test
    fun outsideMaintenance_aRejectedLogin_isStillCounted() = runTest {
        val sessionManager = sessionManagerWithCredentials()
        val authService = CountingAuthService(sessionManager) {
            Outcome.Err(AppError.InvalidCredentials)
        }
        val reAuthenticator = ReAuthenticator(sessionManager, authService, maintenanceMonitor())

        assertEquals(Outcome.Err(AppError.InvalidCredentials), reAuthenticator.reAuthenticate())
        assertEquals(1, sessionManager.autoLoginGuard.failures)
    }
}
