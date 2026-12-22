/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.data.status

import de.fampopprol.dhbwhorb.core.error.Outcome
import de.fampopprol.dhbwhorb.data.storage.settings.PlatformSettings
import de.fampopprol.dhbwhorb.domain.model.ServiceStatus
import de.fampopprol.dhbwhorb.domain.repository.ServiceStatusRepository
import de.fampopprol.dhbwhorb.util.currentLanguage
import io.github.aakira.napier.Napier
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.time.ExperimentalTime

/**
 * Decides whether Dualis is in maintenance, from the published flag and from what Dualis answered.
 *
 * The Dualis side reports in: [reportDetected] when a response was a 503 or a maintenance page,
 * [reportReachable] when a real page came back. A detection holds for [DETECTION_TTL] and then
 * lapses on its own, so one bad answer cannot keep the banner up after Dualis is back.
 *
 * The flag is kept in [PlatformSettings] — not secret, and read by the background check and the iOS
 * widget process, which do not want to fetch it first. Deliberately not through `SettingsStorage`:
 * these keys never lived in the secure store, and its read-through migration would ask the desktop
 * keyring about every one of them.
 *
 * Fails open everywhere: no flag, an unreachable server or a broken file all mean "as before".
 */
class MaintenanceMonitor(
    private val flagClient: MaintenanceFlagClient,
    private val settings: PlatformSettings,
    private val language: () -> String = { currentLanguage() },
    private val clock: () -> Long = { systemNow() },
) : ServiceStatusRepository {

    companion object {
        private const val TAG = "MaintenanceMonitor"

        internal const val KEY_FLAG = "maintenance_flag_json"
        internal const val KEY_FETCHED_AT = "maintenance_flag_fetched_at"
        internal const val KEY_ENABLED = "maintenance_check_enabled"

        /** Where the stored flag came from, so a copy from another URL is never used. */
        internal const val KEY_FLAG_SOURCE = "maintenance_flag_source"

        /**
         * Fetches the flag from this URL instead of the published file, for trying a flag in a
         * debug build before it goes to `main`. Set by hand — see
         * `documentation/maintenance-status.md`.
         */
        const val KEY_FLAG_URL = "debug_maintenance_flag_url"

        private const val DEFAULT_SOURCE = "default"

        /**
         * Pretends Dualis is in maintenance, for trying the banner and the guards without an
         * outage. No switch in the UI; set by hand — see `documentation/maintenance-status.md`.
         */
        const val KEY_SIMULATE = "debug_simulate_maintenance"

        /** How long a fetched flag counts as current. */
        val FLAG_TTL = 30.minutes

        /** How long one maintenance answer from Dualis keeps the app in maintenance. */
        val DETECTION_TTL = 30.minutes

        /** How far ahead an announced window is shown. */
        val ANNOUNCE_AHEAD = 3.days

        @OptIn(ExperimentalTime::class)
        private fun systemNow(): Long = Clock.System.now().toEpochMilliseconds()
    }

    private val mutex = Mutex()
    private val detectedAt = MutableStateFlow<Long?>(null)

    // Lazy, so building the Koin graph reads no settings.
    private val _status by lazy { MutableStateFlow(compute(clock())) }

    override val status: StateFlow<ServiceStatus> get() = _status.asStateFlow()

    /**
     * True while Dualis is in maintenance. Recomputes first, so a window that ended a minute ago
     * does not hold anything back.
     */
    fun isActive(): Boolean = recompute() is ServiceStatus.Maintenance

    /** A Dualis response was a 503 or a maintenance page. */
    fun reportDetected() {
        if (detectedAt.value == null) Napier.w("Dualis answered with maintenance", tag = TAG)
        detectedAt.value = clock()
        recompute()
    }

    /** A Dualis response was a real page: whatever was detected before is over. */
    fun reportReachable() {
        if (detectedAt.value == null) return
        Napier.i("Dualis is reachable again", tag = TAG)
        detectedAt.value = null
        recompute()
    }

    override suspend fun refresh(force: Boolean) {
        if (isStatusCheckEnabled()) {
            mutex.withLock {
                val url = settings.getStringOrNull(KEY_FLAG_URL)?.trim()?.takeIf { it.isNotEmpty() }
                val source = url ?: DEFAULT_SOURCE
                val sourceChanged = settings.getStringOrNull(KEY_FLAG_SOURCE) != source
                if (sourceChanged) {
                    // A test flag must not outlive the test, and the published flag must not be
                    // mistaken for the test one: a copy from another URL is dropped, not kept as
                    // "the last good copy".
                    settings.remove(KEY_FLAG)
                    settings.remove(KEY_FETCHED_AT)
                }
                val fetchedAt = settings.getStringOrNull(KEY_FETCHED_AT)?.toLongOrNull() ?: 0L
                if (force || sourceChanged || clock() - fetchedAt >= FLAG_TTL.inWholeMilliseconds) {
                    fetchFlag(url, source)
                }
            }
        }
        recompute()
    }

    private suspend fun fetchFlag(url: String?, source: String) {
        if (url != null) Napier.i("Maintenance flag from $url instead of the published one", tag = TAG)
        val result = if (url != null) flagClient.fetch(url) else flagClient.fetch()
        settings.setString(KEY_FLAG_SOURCE, source)
        when (result) {
            is Outcome.Ok -> {
                settings.setString(KEY_FLAG, result.value)
                settings.setString(KEY_FETCHED_AT, clock().toString())
            }
            // The last good copy stays: an announced window must not vanish because the flag's
            // server had a bad minute — least of all during the maintenance it announced.
            is Outcome.Err -> Napier.d("Maintenance flag not updated: ${result.error}", tag = TAG)
        }
    }

    override fun isStatusCheckEnabled(): Boolean = settings.getStringOrNull(KEY_ENABLED) != "false"

    override fun setStatusCheckEnabled(enabled: Boolean) {
        settings.setString(KEY_ENABLED, enabled.toString())
        if (!enabled) {
            // Switched off means nothing from the flag is used any more, not even the last copy.
            settings.remove(KEY_FLAG)
            settings.remove(KEY_FETCHED_AT)
            settings.remove(KEY_FLAG_SOURCE)
        }
        recompute()
    }

    private fun recompute(): ServiceStatus = compute(clock()).also { _status.value = it }

    private fun compute(now: Long): ServiceStatus {
        if (settings.getStringOrNull(KEY_SIMULATE) == "true") {
            return ServiceStatus.Maintenance(untilEpochMillis = null, message = null, detected = false)
        }

        val flag = if (isStatusCheckEnabled()) {
            settings.getStringOrNull(KEY_FLAG)?.let { MaintenanceFlagParser.parse(it) }
        } else {
            null
        }
        val lang = language()
        val windows = flag?.let { MaintenanceFlagParser.windows(it) }.orEmpty()

        if (flag != null && flag.maintenance) {
            val until = flag.until?.let { MaintenanceFlagParser.epochMillis(it) }
            if (until == null || now < until) {
                return ServiceStatus.Maintenance(until, MaintenanceFlagParser.pick(flag.message, lang), detected = false)
            }
        }

        windows.firstOrNull { now >= it.fromEpochMillis && (it.untilEpochMillis == null || now < it.untilEpochMillis) }
            ?.let {
                return ServiceStatus.Maintenance(it.untilEpochMillis, MaintenanceFlagParser.pick(it.message, lang), detected = false)
            }

        val detected = detectedAt.value
        if (detected != null && now - detected < DETECTION_TTL.inWholeMilliseconds) {
            return ServiceStatus.Maintenance(untilEpochMillis = null, message = null, detected = true)
        }

        windows.filter { it.fromEpochMillis > now && it.fromEpochMillis - now <= ANNOUNCE_AHEAD.inWholeMilliseconds }
            .minByOrNull { it.fromEpochMillis }
            ?.let {
                return ServiceStatus.Announced(it.fromEpochMillis, it.untilEpochMillis, MaintenanceFlagParser.pick(it.message, lang))
            }

        return ServiceStatus.Available
    }
}
