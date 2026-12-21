/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.testutil.fakes

import de.fampopprol.dhbwhorb.domain.model.ServiceStatus
import de.fampopprol.dhbwhorb.domain.repository.ServiceStatusRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The maintenance answer in a variable, for tests that need to know what the app would show.
 *
 * [set] stands in for the monitor recomputing after a flag fetch or a Dualis response. [refresh]
 * only counts: the real one fetches over the network, which a test has no business doing.
 */
class FakeServiceStatusRepository(
    initial: ServiceStatus = ServiceStatus.Available,
    private var checkEnabled: Boolean = true,
) : ServiceStatusRepository {

    private val current = MutableStateFlow(initial)

    override val status: StateFlow<ServiceStatus> = current.asStateFlow()

    /** Every [refresh] call, with its `force` flag, in order. */
    val refreshes = mutableListOf<Boolean>()

    /** Every value written through [setStatusCheckEnabled], in order. */
    val enabledWrites = mutableListOf<Boolean>()

    fun set(status: ServiceStatus) {
        current.value = status
    }

    override suspend fun refresh(force: Boolean) {
        refreshes += force
    }

    override fun isStatusCheckEnabled(): Boolean = checkEnabled

    override fun setStatusCheckEnabled(enabled: Boolean) {
        checkEnabled = enabled
        enabledWrites += enabled
    }
}
