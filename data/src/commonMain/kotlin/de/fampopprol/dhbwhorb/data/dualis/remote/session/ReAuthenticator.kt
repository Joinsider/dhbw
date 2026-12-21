/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.data.dualis.remote.session

import de.fampopprol.dhbwhorb.core.error.AppError
import de.fampopprol.dhbwhorb.core.error.Outcome
import de.fampopprol.dhbwhorb.data.dualis.remote.services.AuthenticationService
import de.fampopprol.dhbwhorb.data.status.MaintenanceMonitor
import de.fampopprol.dhbwhorb.domain.model.Session
import io.github.aakira.napier.Napier
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Logs in again with the stored credentials, at most once at a time.
 *
 * The timetable, grade and document services each answer an unusable session by re-authenticating.
 * When several of their requests come back at once — which is the normal case, the app loads three
 * screens on start — the previous `isReAuthenticating: Boolean` guard let one of them proceed and
 * told the others "already in progress", so their requests failed even though a fresh session
 * arrived a moment later.
 *
 * Here the losers of the race await the winner's result instead of being turned away: one login
 * request reaches Dualis, and every caller gets its outcome.
 *
 * It is also the only automatic login, which makes it the place for [AutoLoginGuard]: after two
 * rejections of the stored password it answers [AppError.InvalidCredentials] without asking Dualis,
 * until the user logs in by hand.
 */
class ReAuthenticator(
    private val sessionManager: SessionManager,
    private val authenticationService: AuthenticationService,
    /**
     * While Dualis is in maintenance a rejection says nothing about the password: whatever page
     * it serves then is not the verdict of a working login, so it is not counted.
     */
    private val maintenance: MaintenanceMonitor? = null
) {
    private companion object {
        const val TAG = "ReAuthenticator"
    }

    private val mutex = Mutex()
    private var inFlight: CompletableDeferred<Outcome<Session>>? = null

    /**
     * Establish a session again.
     *
     * Returns [AppError.NoCredentials] when nothing is stored to log in with — the caller has to
     * send the user to the login screen, which is not the same as a failed attempt.
     * Returns [AppError.InvalidCredentials] without a request once [AutoLoginGuard] is blocked.
     */
    suspend fun reAuthenticate(): Outcome<Session> {
        val (deferred, isLeader) = mutex.withLock {
            val running = inFlight
            if (running != null) {
                Napier.d("Joining the re-authentication already in flight", tag = TAG)
                running to false
            } else {
                CompletableDeferred<Outcome<Session>>().also { inFlight = it } to true
            }
        }

        if (!isLeader) return deferred.await()

        val result = try {
            performLogin()
        } catch (e: Exception) {
            // The leader must never leave followers waiting on a deferred nobody completes, so
            // even a cancellation has to be published before it propagates.
            val failure = Outcome.Err(AppError.Unexpected("Re-authentication failed: ${e.message}"))
            deferred.complete(failure)
            mutex.withLock { inFlight = null }
            throw e
        }

        deferred.complete(result)
        mutex.withLock { inFlight = null }
        return result
    }

    private suspend fun performLogin(): Outcome<Session> {
        val credentials = sessionManager.getStoredCredentials()
        if (credentials == null) {
            if (sessionManager.isCredentialStoreLocked()) {
                // Not "nothing stored": the store cannot be read yet. Telling the user to log in
                // again would replace a working login with the login screen.
                Napier.w("Credential store is locked; re-authentication postponed", tag = TAG)
                return Outcome.Err(AppError.Storage("credential store locked"))
            }
            Napier.w("No stored credentials for re-authentication", tag = TAG)
            return Outcome.Err(AppError.NoCredentials)
        }

        val guard = sessionManager.autoLoginGuard
        if (guard.isBlocked) {
            Napier.w("Automatic login is blocked until the user logs in again", tag = TAG)
            return Outcome.Err(AppError.InvalidCredentials)
        }

        // Before the session is cleared: a login would not be attempted anyway, and the session the
        // app still holds may well be valid again once Dualis is back.
        if (maintenance?.isActive() == true) {
            Napier.w("Dualis is in maintenance; re-authentication postponed", tag = TAG)
            return Outcome.Err(AppError.Maintenance)
        }

        Napier.d("Re-authenticating", tag = TAG)
        // The stale token has to go first: a request racing this one would otherwise send it and
        // get another rejection back.
        sessionManager.clearAuthData()

        val (username, password) = credentials
        val outcome = authenticationService.login(username, password)
        if (outcome is Outcome.Ok) {
            Napier.d("Re-authentication successful", tag = TAG)
            guard.recordSuccess()
            return outcome
        }

        Napier.e("Re-authentication failed: ${(outcome as Outcome.Err).error}", tag = TAG)
        if (outcome.error !is AppError.InvalidCredentials) return outcome

        if (maintenance?.isActive() == true) {
            Napier.w("Login rejected during maintenance; not counted against the password", tag = TAG)
            return Outcome.Err(AppError.Maintenance)
        }
        guard.recordRejection()
        return outcome
    }
}
