/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.domain.repository

import de.fampopprol.dhbwhorb.domain.model.ServiceStatus
import kotlinx.coroutines.flow.StateFlow

/**
 * Whether Dualis is in maintenance — see [ServiceStatus] for where that comes from.
 *
 * Asking it never fails: a flag that cannot be fetched leaves the last known answer in place, and
 * without one the app behaves as it did before the flag existed.
 */
interface ServiceStatusRepository {

    /** The current answer. Changes when [refresh] runs and when a Dualis response reveals it. */
    val status: StateFlow<ServiceStatus>

    /**
     * Fetch the maintenance flag if the last copy is older than its time to live, and recompute
     * [status] either way — an announced window starts and ends by the clock, not by a fetch.
     *
     * @param force fetch even when the last copy is still fresh
     */
    suspend fun refresh(force: Boolean = false)

    /** Whether the app asks the maintenance flag at all. On by default; a switch in Settings. */
    fun isStatusCheckEnabled(): Boolean
    fun setStatusCheckEnabled(enabled: Boolean)
}
