/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.data.dualis.remote.parser

/**
 * Recognises a page saying Dualis is switched off right now.
 *
 * Only ever asked about a page that is *not* the one expected — a timetable that parses is never
 * second-guessed. The phrases are about the present ("derzeit nicht verfügbar", "under
 * maintenance") on purpose: Dualis' welcome page announces maintenance in advance ("Geplante
 * Wartungspause", "Scheduled maintenance", "planmäßig abgeschaltet") and carries the login form,
 * and that page must keep reading as a rejected login, or a wrong password would be reported as
 * maintenance for the whole week before. `MaintenancePageDetectorTest` holds that page.
 */
object MaintenancePageDetector {

    private val PHRASES = listOf(
        "wartungsarbeiten",
        "wartungsmodus",
        "wegen wartung",
        "aufgrund von wartung",
        "derzeit nicht verfügbar",
        "derzeit nicht erreichbar",
        "zurzeit nicht verfügbar",
        "zurzeit nicht erreichbar",
        "vorübergehend nicht verfügbar",
        "vorübergehend nicht erreichbar",
        "derzeit abgeschaltet",
        "zurzeit abgeschaltet",
        "ist abgeschaltet",
        "under maintenance",
        "maintenance mode",
        "down for maintenance",
        "currently unavailable",
        "temporarily unavailable",
        "service unavailable",
        "currently switched off",
        "is switched off",
    )

    private val ENTITIES = mapOf(
        "&auml;" to "ä", "&ouml;" to "ö", "&uuml;" to "ü", "&szlig;" to "ß",
        "&Auml;" to "ä", "&Ouml;" to "ö", "&Uuml;" to "ü", "&nbsp;" to " ",
        "&#228;" to "ä", "&#246;" to "ö", "&#252;" to "ü", "&#223;" to "ß",
    )

    private val TAG_PATTERN = Regex("<[^>]*>")
    private val SPACE_PATTERN = Regex("\\s+")

    fun looksLikeMaintenance(html: String): Boolean {
        var text = html
        ENTITIES.forEach { (entity, char) -> text = text.replace(entity, char) }
        text = TAG_PATTERN.replace(text, " ").lowercase()
        text = SPACE_PATTERN.replace(text, " ")
        return PHRASES.any { it in text }
    }
}
