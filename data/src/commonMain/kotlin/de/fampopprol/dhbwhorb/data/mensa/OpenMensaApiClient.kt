/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.data.mensa

import de.fampopprol.dhbwhorb.core.error.AppError
import de.fampopprol.dhbwhorb.core.error.Outcome
import de.fampopprol.dhbwhorb.data.error.toAppError
import de.fampopprol.dhbwhorb.domain.mensa.MensaConstants
import io.github.aakira.napier.Napier
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.isSuccess
import kotlinx.datetime.LocalDate
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

sealed interface OpenMensaMealsResponse {
    data class Meals(val items: List<OpenMensaMealDto>) : OpenMensaMealsResponse
    data object NotAvailable : OpenMensaMealsResponse
}

/**
 * HTTP client for the OpenMensa API v2 (`https://openmensa.org/api/v2`).
 *
 * Reuses the shared Ktor [HttpClient] while keeping its HTTP error classification independent of
 * Dualis' session handling (a 401/403 here is [AppError.Http], never [AppError.SessionExpired]).
 */
class OpenMensaApiClient(
    private val client: HttpClient,
    private val baseUrl: String = DEFAULT_BASE_URL
) {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    suspend fun getDays(
        canteenId: Int = MensaConstants.HORB_CANTEEN_ID
    ): Outcome<List<OpenMensaDayDto>> {
        val url = "$baseUrl/canteens/$canteenId/days"
        return try {
            Napier.d("Executing GET request to: $url", tag = TAG)
            val response = client.get(url) {
                header(HttpHeaders.UserAgent, USER_AGENT)
                header(HttpHeaders.Accept, "application/json")
            }

            if (!response.status.isSuccess()) {
                Napier.w("OpenMensa days request failed with status ${response.status}", tag = TAG)
                return Outcome.Err(AppError.Http(response.status.value))
            }

            val body = response.bodyAsText()
            try {
                Outcome.Ok(json.decodeFromString<List<OpenMensaDayDto>>(body))
            } catch (e: SerializationException) {
                Napier.e("Failed to parse OpenMensa days JSON: ${e.message}", e, tag = TAG)
                Outcome.Err(AppError.Parse("openmensa-days", e.message ?: "invalid JSON"))
            }
        } catch (e: Exception) {
            Napier.e("OpenMensa days request failed: ${e.message}", e, tag = TAG)
            Outcome.Err(e.toAppError("OpenMensa.getDays"))
        }
    }

    suspend fun getMeals(
        date: LocalDate,
        canteenId: Int = MensaConstants.HORB_CANTEEN_ID
    ): Outcome<OpenMensaMealsResponse> {
        val url = "$baseUrl/canteens/$canteenId/days/$date/meals"
        return try {
            Napier.d("Executing GET request to: $url", tag = TAG)
            val response = client.get(url) {
                header(HttpHeaders.UserAgent, USER_AGENT)
                header(HttpHeaders.Accept, "application/json")
            }

            if (response.status == HttpStatusCode.NotFound) {
                Napier.d("No OpenMensa meal plan available for $date (404)", tag = TAG)
                return Outcome.Ok(OpenMensaMealsResponse.NotAvailable)
            }

            if (!response.status.isSuccess()) {
                Napier.w("OpenMensa meals request failed with status ${response.status}", tag = TAG)
                return Outcome.Err(AppError.Http(response.status.value))
            }

            val body = response.bodyAsText()
            try {
                val dtos = json.decodeFromString<List<OpenMensaMealDto>>(body)
                Outcome.Ok(OpenMensaMealsResponse.Meals(dtos))
            } catch (e: SerializationException) {
                Napier.e("Failed to parse OpenMensa meals JSON: ${e.message}", e, tag = TAG)
                Outcome.Err(AppError.Parse("openmensa-meals", e.message ?: "invalid JSON"))
            }
        } catch (e: Exception) {
            Napier.e("OpenMensa meals request failed: ${e.message}", e, tag = TAG)
            Outcome.Err(e.toAppError("OpenMensa.getMeals"))
        }
    }

    companion object {
        private const val TAG = "OpenMensaApiClient"
        const val DEFAULT_BASE_URL = "https://openmensa.org/api/v2"
        const val USER_AGENT = "DHBW-Horb-App/3.0 (https://github.com/Joinside/DHBW-Horb-App; KMP)"
    }
}
