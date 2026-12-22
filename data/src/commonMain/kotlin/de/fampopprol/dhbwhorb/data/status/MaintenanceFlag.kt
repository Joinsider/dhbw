/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.data.status

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/**
 * The maintenance flag as published in `status/maintenance.json`; the format is described in
 * `documentation/maintenance-status.md`.
 *
 * @param maintenance switches maintenance on now, whatever [windows] say — for the outage nobody
 *   announced. [until] and [message] go with it.
 * @param windows announced maintenance periods; each is shown in advance and is active between
 *   its `from` and `until`
 */
@Serializable
data class MaintenanceFlag(
    val version: Int = 1,
    val maintenance: Boolean = false,
    val until: String? = null,
    val message: Map<String, String> = emptyMap(),
    val windows: List<MaintenanceWindowDto> = emptyList(),
)

@Serializable
data class MaintenanceWindowDto(
    val from: String,
    val until: String? = null,
    val message: Map<String, String> = emptyMap(),
)

/** A window with its times parsed; one that cannot be parsed is dropped, not guessed at. */
data class MaintenanceWindow(
    val fromEpochMillis: Long,
    val untilEpochMillis: Long?,
    val message: Map<String, String>,
)

internal object MaintenanceFlagParser {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    /** Null when [text] is not a flag this version understands. */
    fun parse(text: String): MaintenanceFlag? = try {
        json.decodeFromString<MaintenanceFlag>(text)
    } catch (e: SerializationException) {
        null
    } catch (e: IllegalArgumentException) {
        null
    }

    fun windows(flag: MaintenanceFlag): List<MaintenanceWindow> = flag.windows.mapNotNull { dto ->
        val from = epochMillis(dto.from) ?: return@mapNotNull null
        val until = dto.until?.let { epochMillis(it) ?: return@mapNotNull null }
        MaintenanceWindow(from, until, dto.message)
    }

    /** ISO-8601 with an offset, e.g. `2026-12-23T16:00:00+01:00`. */
    @OptIn(ExperimentalTime::class)
    fun epochMillis(iso: String): Long? = try {
        Instant.parse(iso).toEpochMilliseconds()
    } catch (e: IllegalArgumentException) {
        null
    }

    /**
     * The message in [language], falling back to English, then German, then whatever there is.
     *
     * Shown as plain text only. The flag comes from a server, and a server can be taken over; what
     * it can then put in front of users is a sentence, never a link or markup.
     */
    fun pick(message: Map<String, String>, language: String): String? {
        val preferred = listOf(language, "en", "de").mapNotNull { message[it] }
        val text = (preferred + message.values).firstOrNull() ?: return null
        return text
            .filter { it == '\n' || !it.isISOControl() }
            .trim()
            .take(MAX_MESSAGE_LENGTH)
            .takeIf { it.isNotEmpty() }
    }

    private const val MAX_MESSAGE_LENGTH = 300
}
