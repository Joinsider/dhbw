/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.data.repository

import de.fampopprol.dhbwhorb.core.error.AppError
import de.fampopprol.dhbwhorb.core.error.Outcome
import de.fampopprol.dhbwhorb.data.dualis.remote.services.AuthenticationService
import de.fampopprol.dhbwhorb.data.dualis.remote.session.ReAuthenticator
import de.fampopprol.dhbwhorb.data.storage.credentials.CredentialsStorageProvider
import de.fampopprol.dhbwhorb.data.storage.database.AppDatabase
import de.fampopprol.dhbwhorb.domain.model.Session
import de.fampopprol.dhbwhorb.domain.repository.AuthRepository
import de.fampopprol.dhbwhorb.domain.repository.MensaCardRepository
import io.github.aakira.napier.Napier

/**
 * Login, re-login and logout on top of the Dualis services.
 */
class AuthRepositoryImpl(
    private val authenticationService: AuthenticationService,
    private val reAuthenticator: ReAuthenticator,
    private val credentialsProvider: CredentialsStorageProvider,
    private val database: AppDatabase,
    private val mensaCardRepository: MensaCardRepository? = null
) : AuthRepository {

    private companion object {
        const val TAG = "AuthRepositoryImpl"
    }

    /**
     * The manual login — the one the user typed — and therefore the only thing that re-opens
     * [de.fampopprol.dhbwhorb.data.dualis.remote.session.AutoLoginGuard] after the stored
     * credentials were rejected. The automatic path is [reAuthenticate].
     *
     * A closed guard shows the login screen without a logout, so the previous account's cache is
     * still on disk. When a different account logs in there, that cache goes first, as it would
     * have on logout — before the request, so that a failure to clear it cannot leave the new
     * account logged in on top of the old one's grades.
     */
    override suspend fun login(username: String, password: String): Outcome<Session> {
        val sessionManager = authenticationService.sessionManager
        val previousUser = sessionManager.getStoredCredentials()?.first
        if (previousUser != null && !previousUser.equals(username, ignoreCase = true)) {
            clearCachedData()?.let { return it }
        }

        return authenticationService.login(username, password).also { outcome ->
            if (outcome is Outcome.Ok) sessionManager.autoLoginGuard.reset()
        }
    }

    override suspend fun reAuthenticate(): Outcome<Session> = reAuthenticator.reAuthenticate()

    /**
     * Ends the session and removes everything derived from it.
     *
     * Cached lectures and grades have to go with it: leaving them behind would show the previous
     * user's data to the next one.
     */
    override suspend fun logout(): Outcome<Unit> {
        authenticationService.logout()
        credentialsProvider.clearCredentials()

        // The session is already gone, so the user is logged out either way — but the caller is
        // told, because stale cached data on disk is worth surfacing.
        return clearCachedData() ?: Outcome.Ok(Unit)
    }

    private suspend fun clearCachedData(): Outcome.Err? = try {
        database.clearAllData()
        mensaCardRepository?.clearBalance()
        null
    } catch (e: Exception) {
        Napier.e("Could not clear cached data: ${e.message}", e, tag = TAG)
        Outcome.Err(AppError.Storage("clearing cached data: ${e.message}"))
    }
}
