/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.data.mensa

import de.fampopprol.dhbwhorb.core.error.AppError
import de.fampopprol.dhbwhorb.core.error.Outcome
import de.fampopprol.dhbwhorb.domain.mensa.MensaDietTag
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.io.IOException
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OpenMensaApiClientTest {

    @Test
    fun getMeals_parsesRealHorbFixtureAndSendsUserAgent() = runTest {
        var capturedUserAgent: String? = null
        val jsonFixture = """
            [
              {
                "id": 29756342,
                "name": "Tomaten-Hirse mit Haselnüssen",
                "category": "Veganer renner",
                "prices": {"students": 2.99, "employees": 5.99, "pupils": null, "others": 6.49},
                "notes": [
                  "Haselnüsse",
                  "Sellerie",
                  "vegan",
                  "Nährwerte pro 100 g\u2003\nBrennwert: 578.5 kj / 138.0 kcal\u2003\nEiweiß: 3.7 g"
                ]
              }
            ]
        """.trimIndent()

        val client = HttpClient(MockEngine { request ->
            capturedUserAgent = request.headers[HttpHeaders.UserAgent]
            respond(
                content = jsonFixture,
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            )
        })
        val api = OpenMensaApiClient(client)

        val outcome = api.getMeals(LocalDate(2026, 11, 30))
        val ok = assertIs<Outcome.Ok<OpenMensaMealsResponse>>(outcome)
        val mealsPayload = assertIs<OpenMensaMealsResponse.Meals>(ok.value)

        assertEquals(OpenMensaApiClient.USER_AGENT, capturedUserAgent)
        assertEquals(1, mealsPayload.items.size)

        val domainMeal = mealsPayload.items.single().toDomain()
        assertEquals("Tomaten-Hirse mit Haselnüssen", domainMeal.name)
        assertEquals(2.99, domainMeal.prices.students)
        assertEquals(listOf(MensaDietTag.VEGAN), domainMeal.dietTags)
        assertEquals(listOf("Haselnüsse", "Sellerie"), domainMeal.allergens)
        assertTrue(domainMeal.nutritionInfo?.contains("Nährwerte pro 100 g") == true)
        assertTrue(domainMeal.nutritionInfo?.contains('\u2003') == false)
    }

    @Test
    fun getMeals_returnsNotAvailableOn404() = runTest {
        val client = HttpClient(MockEngine {
            respond("Not Found", HttpStatusCode.NotFound)
        })
        val api = OpenMensaApiClient(client)

        val outcome = api.getMeals(LocalDate(2026, 12, 5))
        val ok = assertIs<Outcome.Ok<OpenMensaMealsResponse>>(outcome)
        assertIs<OpenMensaMealsResponse.NotAvailable>(ok.value)
    }

    @Test
    fun getMeals_maps403And500ToHttpError_notSessionExpired() = runTest {
        val client403 = HttpClient(MockEngine { respond("Forbidden", HttpStatusCode.Forbidden) })
        val err403 = assertIs<Outcome.Err>(OpenMensaApiClient(client403).getMeals(LocalDate(2026, 11, 30)))
        assertEquals(AppError.Http(403), err403.error)

        val client500 = HttpClient(MockEngine { respond("Server Error", HttpStatusCode.InternalServerError) })
        val err500 = assertIs<Outcome.Err>(OpenMensaApiClient(client500).getDays())
        assertEquals(AppError.Http(500), err500.error)
    }

    @Test
    fun getDays_returnsParseErrorOnMalformedJson() = runTest {
        val client = HttpClient(MockEngine {
            respond("{not-json", HttpStatusCode.OK)
        })
        val err = assertIs<Outcome.Err>(OpenMensaApiClient(client).getDays())
        assertIs<AppError.Parse>(err.error)
    }

    @Test
    fun getDays_andGetMeals_coverSuccessAndMalformedMealsAndNetworkExceptions() = runTest {
        val daysClient = HttpClient(MockEngine {
            respond(
                content = """[{"date":"2026-11-30","closed":false},{"date":"2026-12-05","closed":true}]""",
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            )
        })
        val daysOk = assertIs<Outcome.Ok<List<OpenMensaDayDto>>>(OpenMensaApiClient(daysClient).getDays())
        assertEquals(2, daysOk.value.size)
        assertTrue(daysOk.value[1].closed)

        val badMealsClient = HttpClient(MockEngine {
            respond("{bad", HttpStatusCode.OK)
        })
        val mealsParseErr = assertIs<Outcome.Err>(
            OpenMensaApiClient(badMealsClient).getMeals(LocalDate(2026, 11, 30))
        )
        assertIs<AppError.Parse>(mealsParseErr.error)

        val ioClient = HttpClient(MockEngine {
            throw IOException("network down")
        })
        assertIs<AppError.Offline>(assertIs<Outcome.Err>(OpenMensaApiClient(ioClient).getDays()).error)
        assertIs<AppError.Offline>(
            assertIs<Outcome.Err>(OpenMensaApiClient(ioClient).getMeals(LocalDate(2026, 11, 30))).error
        )
    }

    @Test
    fun noteParserAndDtos_handleAllDietTagsBlankNotesNutritionAndDefaults() {
        val parsed = OpenMensaNoteParser.parse(
            listOf(
                "",
                "   ",
                "vegan",
                "Vegetarisch",
                "geflügel",
                "Schwein",
                "RIND",
                "Fisch",
                "Gluten",
                "Nährwerte pro 100 g\u2003\nEiweiß: 5 g",
                "Line 1\n\nLine 2"
            )
        )
        assertEquals(MensaDietTag.entries, parsed.dietTags)
        assertEquals(listOf("Gluten"), parsed.allergens)
        assertEquals(
            "Nährwerte pro 100 g\nEiweiß: 5 g\n\nLine 1\nLine 2",
            parsed.nutritionInfo
        )

        val emptyParsed = OpenMensaNoteParser.parse(listOf("  ", "\n"))
        assertTrue(emptyParsed.dietTags.isEmpty())
        assertTrue(emptyParsed.allergens.isEmpty())
        assertNull(emptyParsed.nutritionInfo)

        // Default values in DTOs when optional fields omitted
        val minimalDto = Json.decodeFromString<OpenMensaMealDto>("""{"id":1,"name":"Test"}""")
        assertEquals("", minimalDto.category)
        assertEquals(OpenMensaPricesDto(), minimalDto.prices)
        assertTrue(minimalDto.notes.isEmpty())

        val pricesDto = OpenMensaPricesDto(students = 2.0, employees = 4.0, pupils = 2.5, others = 5.0)
        assertEquals(2.5, pricesDto.pupils)
    }
}
