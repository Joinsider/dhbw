/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.data.status

import de.fampopprol.dhbwhorb.core.error.AppError
import de.fampopprol.dhbwhorb.core.error.Outcome
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class MaintenanceFlagClientTest {

    private val validFlag = """{"version":1,"maintenance":false,"windows":[]}"""

    private val requests = mutableListOf<HttpRequestData>()

    private fun client(
        status: HttpStatusCode = HttpStatusCode.OK,
        body: String = validFlag,
        fail: Throwable? = null,
    ) = MaintenanceFlagClient(
        HttpClient(MockEngine { request ->
            requests += request
            fail?.let { throw it }
            respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))
        }) {
            install(HttpTimeout)
        },
        defaultUrl = "https://example.invalid/maintenance.json",
    )

    @Test
    fun aValidFlag_isReturnedAsWritten() = runTest {
        val result = client().fetch()

        assertEquals(Outcome.Ok(validFlag), result)
        assertEquals("https://example.invalid/maintenance.json", requests.single().url.toString())
    }

    @Test
    fun theRequest_identifiesOnlyTheApp() = runTest {
        client().fetch()

        val headers = requests.single().headers
        assertEquals("application/json", headers[HttpHeaders.Accept])
        assertTrue(headers[HttpHeaders.UserAgent].orEmpty().startsWith("DHBW-Horb-App"))
        assertEquals(null, headers[HttpHeaders.Cookie])
    }

    @Test
    fun aGivenUrl_isFetchedInsteadOfTheDefault() = runTest {
        client().fetch("http://127.0.0.1:8765/maintenance.json")

        assertEquals("http://127.0.0.1:8765/maintenance.json", requests.single().url.toString())
    }

    @Test
    fun anErrorStatus_isAnHttpError() = runTest {
        val result = client(status = HttpStatusCode.NotFound, body = "404: Not Found").fetch()

        assertEquals(Outcome.Err(AppError.Http(404)), result)
    }

    @Test
    fun aBrokenFile_isAParseError_notAFlag() = runTest {
        val result = client(body = "<html>not json</html>").fetch()

        val err = assertIs<Outcome.Err>(result)
        assertIs<AppError.Parse>(err.error)
    }

    @Test
    fun noNetwork_isOffline() = runTest {
        val result = client(fail = IOException("network down")).fetch()

        assertEquals(Outcome.Err(AppError.Offline), result)
    }
}
