/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.domain.model

/**
 * Whether Dualis can be expected to answer, as far as the app knows.
 *
 * Two sources feed it: the maintenance flag the project publishes (a small JSON file, see
 * `documentation/maintenance-status.md`), which can announce a window in advance, and what Dualis
 * itself answered — a 503 or a maintenance page. The flag is what makes this work however Dualis
 * happens to fail; the detection is what covers a maintenance nobody announced.
 *
 * Times are epoch millis, as everywhere else the app crosses into Swift.
 */
sealed interface ServiceStatus {

    /** Nothing is known to be wrong. */
    data object Available : ServiceStatus

    /**
     * A maintenance window is announced and has not started yet.
     *
     * @param message the flag's own text in the user's language, or null to use the app's wording
     */
    data class Announced(
        val fromEpochMillis: Long,
        val untilEpochMillis: Long?,
        val message: String?,
    ) : ServiceStatus

    /**
     * Dualis is in maintenance now.
     *
     * @param untilEpochMillis when the flag says it ends; null when unknown, which is always the
     *   case for a maintenance that was only [detected]
     * @param detected true when Dualis' own answer said so rather than the flag
     */
    data class Maintenance(
        val untilEpochMillis: Long?,
        val message: String?,
        val detected: Boolean,
    ) : ServiceStatus
}

/** True while requests to Dualis are known to be pointless. */
val ServiceStatus.isUnderMaintenance: Boolean
    get() = this is ServiceStatus.Maintenance
