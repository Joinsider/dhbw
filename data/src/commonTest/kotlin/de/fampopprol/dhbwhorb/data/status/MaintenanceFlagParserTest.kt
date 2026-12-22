/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.data.status

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MaintenanceFlagParserTest {

    @Test
    fun anEmptyObject_isAFlagWithDefaults() {
        assertEquals(MaintenanceFlag(), MaintenanceFlagParser.parse("{}"))
    }

    @Test
    fun aFlag_survivesARoundTrip_withAndWithoutDefaults() {
        val full = MaintenanceFlag(
            version = 2,
            maintenance = true,
            until = "2026-12-28T12:00:00+01:00",
            message = mapOf("de" to "Wartung", "en" to "Maintenance"),
            windows = listOf(
                MaintenanceWindowDto("2026-12-23T16:00:00+01:00", "2026-12-28T12:00:00+01:00", mapOf("en" to "x")),
                MaintenanceWindowDto("2026-12-30T16:00:00+01:00"),
            ),
        )
        val json = Json { encodeDefaults = true }

        for (flag in listOf(full, MaintenanceFlag())) {
            assertEquals(flag, MaintenanceFlagParser.parse(Json.encodeToString(MaintenanceFlag.serializer(), flag)))
            assertEquals(flag, MaintenanceFlagParser.parse(json.encodeToString(MaintenanceFlag.serializer(), flag)))
        }
    }

    @Test
    fun notAFlag_isNull() {
        assertNull(MaintenanceFlagParser.parse("[1, 2]"))
        assertNull(MaintenanceFlagParser.parse("""{"windows": [{"until": "x"}]}"""))
        assertNull(MaintenanceFlagParser.parse("""{"version": "one"}"""))
    }

    @Test
    fun aWindowWithAnUnreadableTime_isDropped() {
        val flag = MaintenanceFlag(
            windows = listOf(
                MaintenanceWindowDto("2026-12-23T16:00:00+01:00", "2026-12-28T12:00:00+01:00"),
                MaintenanceWindowDto("23.12.2026"),
                MaintenanceWindowDto("2026-12-23T16:00:00+01:00", "soon"),
                MaintenanceWindowDto("2026-12-30T16:00:00Z"),
            )
        )

        val windows = MaintenanceFlagParser.windows(flag)

        assertEquals(2, windows.size)
        assertEquals(1_798_038_000_000L, windows[0].fromEpochMillis)
        assertEquals(1_798_455_600_000L, windows[0].untilEpochMillis)
        assertNull(windows[1].untilEpochMillis)
    }

    @Test
    fun pick_prefersTheLanguage_thenEnglish_thenGerman_thenAnything() {
        val all = mapOf("fr" to "fr", "de" to "de", "en" to "en")
        assertEquals("de", MaintenanceFlagParser.pick(all, "de"))
        assertEquals("en", MaintenanceFlagParser.pick(all, "es"))
        assertEquals("de", MaintenanceFlagParser.pick(mapOf("fr" to "fr", "de" to "de"), "es"))
        assertEquals("fr", MaintenanceFlagParser.pick(mapOf("fr" to "fr"), "es"))
        assertNull(MaintenanceFlagParser.pick(emptyMap(), "de"))
    }

    @Test
    fun pick_showsPlainText_only() {
        assertEquals("a\nb", MaintenanceFlagParser.pick(mapOf("en" to "  a\n\u0007b\u001b "), "en"))
        assertEquals(300, MaintenanceFlagParser.pick(mapOf("en" to "x".repeat(500)), "en")!!.length)
        assertNull(MaintenanceFlagParser.pick(mapOf("en" to " \u0000 "), "en"))
    }
}
