/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.data.status

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * Reads the published `status/maintenance.json` with the app's own parser, so a typo in it fails
 * CI instead of silently switching the banner off for every user. The app fails open: a file it
 * cannot parse is simply ignored, which nobody would notice until the maintenance had begun.
 */
class PublishedMaintenanceFlagTest {

    /** The repository's copy; the test runs with the module directory as working directory. */
    private val file: File = generateSequence(File("").absoluteFile) { it.parentFile }
        .map { File(it, "status/maintenance.json") }
        .firstOrNull { it.isFile }
        ?: fail("status/maintenance.json not found above ${File("").absolutePath}")

    private val text = file.readText()

    @Test
    fun parsesWithTheAppsParser() {
        val flag = assertNotNull(MaintenanceFlagParser.parse(text), "the app would ignore this file")
        assertEquals(1, flag.version, "the app understands version 1")
        if (flag.maintenance) {
            flag.until?.let { assertNotNull(MaintenanceFlagParser.epochMillis(it), "top-level until: $it") }
        }
    }

    @Test
    fun everyWindowIsReadable_andEndsAfterItStarts() {
        val flag = assertNotNull(MaintenanceFlagParser.parse(text))
        // A window with an unreadable time is dropped by the app, not guessed at: count them.
        val windows = MaintenanceFlagParser.windows(flag)
        assertEquals(flag.windows.size, windows.size, "a window whose time cannot be read: ${flag.windows}")
        flag.windows.zip(windows).forEach { (dto, window) ->
            assertTrue(
                ZONED.containsMatchIn(dto.from) && (dto.until == null || ZONED.containsMatchIn(dto.until)),
                "times need an offset (+01:00 in winter, +02:00 in summer): ${dto.from} / ${dto.until}",
            )
            window.untilEpochMillis?.let {
                assertTrue(it > window.fromEpochMillis, "window ends before it starts: ${dto.from} – ${dto.until}")
            }
        }
    }

    @Test
    fun messagesAreShownAsWritten() {
        val flag = assertNotNull(MaintenanceFlagParser.parse(text))
        val messages = flag.windows.map { it.message } + flag.message
        messages.filter { it.isNotEmpty() }.forEach { message ->
            assertTrue("de" in message && "en" in message, "a message needs both de and en: $message")
            message.values.forEach {
                // The app cuts at 300 characters; a cut sentence is a typo nobody would see.
                assertTrue(it.length <= 300, "longer than 300 characters (${it.length}): $it")
                assertTrue(it.isNotBlank(), "empty message")
            }
        }
    }

    private companion object {
        val ZONED = Regex("""(Z|[+-]\d{2}:\d{2})$""")
    }
}
