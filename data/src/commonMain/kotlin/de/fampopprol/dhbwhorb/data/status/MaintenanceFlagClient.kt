/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.data.status

import de.fampopprol.dhbwhorb.core.error.AppError
import de.fampopprol.dhbwhorb.core.error.Outcome
import de.fampopprol.dhbwhorb.data.error.toAppError
import io.github.aakira.napier.Napier
import io.ktor.client.HttpClient
import io.ktor.client.plugins.timeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess

/**
 * Fetches the maintenance flag.
 *
 * Uses the shared client, as [de.fampopprol.dhbwhorb.data.mensa.OpenMensaApiClient] does. That
 * sends no Dualis credential along: the cookie storage only returns cookies for the host that set
 * them, and the Dualis session cookie is added by hand per Dualis request, never by the client.
 * Nothing identifying is sent — no account, no device id, the same User-Agent for everyone.
 *
 * A short timeout of its own: this request must never be what keeps a screen waiting.
 */
open class MaintenanceFlagClient(
    private val client: HttpClient,
    private val defaultUrl: String = DEFAULT_URL,
) {
    companion object {
        private const val TAG = "MaintenanceFlagClient"

        /**
         * Served from the repository's default branch. raw.githubusercontent.com caches for about
         * five minutes, which is the delay between a commit and the apps seeing it.
         */
        const val DEFAULT_URL = "https://raw.githubusercontent.com/Joinsider/dhbw/main/status/maintenance.json"

        private const val TIMEOUT_MILLIS = 5_000L
        private const val USER_AGENT = "DHBW-Horb-App (https://github.com/Joinsider/dhbw; KMP)"
    }

    /**
     * The flag's JSON text, already checked to parse — a broken file is an error, not a flag.
     * [url] is the published file unless a test points the app elsewhere
     * ([MaintenanceMonitor.KEY_FLAG_URL]).
     */
    open suspend fun fetch(url: String = defaultUrl): Outcome<String> = try {
        val response = client.get(url) {
            header(HttpHeaders.UserAgent, USER_AGENT)
            header(HttpHeaders.Accept, "application/json")
            timeout {
                requestTimeoutMillis = TIMEOUT_MILLIS
                connectTimeoutMillis = TIMEOUT_MILLIS
                socketTimeoutMillis = TIMEOUT_MILLIS
            }
        }
        if (!response.status.isSuccess()) {
            Napier.w("Maintenance flag request failed with status ${response.status}", tag = TAG)
            Outcome.Err(AppError.Http(response.status.value))
        } else {
            val body = response.bodyAsText()
            if (MaintenanceFlagParser.parse(body) == null) {
                Napier.w("Maintenance flag is not valid JSON", tag = TAG)
                Outcome.Err(AppError.Parse("maintenance-flag", "invalid JSON"))
            } else {
                Outcome.Ok(body)
            }
        }
    } catch (e: Exception) {
        Napier.w("Maintenance flag request failed: ${e.message}", tag = TAG)
        Outcome.Err(e.toAppError("MaintenanceFlagClient.fetch"))
    }
}
