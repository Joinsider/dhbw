/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.testutil.fakes

import de.fampopprol.dhbwhorb.core.error.AppError
import de.fampopprol.dhbwhorb.core.error.Outcome
import de.fampopprol.dhbwhorb.domain.model.TimetableChange
import de.fampopprol.dhbwhorb.domain.repository.TimetableChangeRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The change history in a list, newest first like the real one.
 *
 * @param failWith when set, every write answers with this error and changes nothing.
 */
class FakeTimetableChangeRepository(
    initial: List<TimetableChange> = emptyList(),
    var failWith: AppError? = null,
) : TimetableChangeRepository {

    private val stored = MutableStateFlow(initial)
    private var nextId = (initial.maxOfOrNull { it.id } ?: 0) + 1

    /** What is held right now, for the assertions. */
    val changes: List<TimetableChange> get() = stored.value

    var markAllSeenCalls = 0
        private set

    override fun observeChanges(): Flow<List<TimetableChange>> = stored.asStateFlow()

    override suspend fun record(changes: List<TimetableChange>): Outcome<Unit> {
        failWith?.let { return Outcome.Err(it) }
        val added = changes.map { it.copy(id = nextId++, isSeen = false) }
        stored.value = (added + stored.value).sortedByDescending { it.detectedAtEpochMillis }
        return Outcome.Ok(Unit)
    }

    override suspend fun markAllSeen(): Outcome<Unit> {
        markAllSeenCalls++
        failWith?.let { return Outcome.Err(it) }
        stored.value = stored.value.map { it.copy(isSeen = true) }
        return Outcome.Ok(Unit)
    }

    override suspend fun clear(): Outcome<Unit> {
        failWith?.let { return Outcome.Err(it) }
        stored.value = emptyList()
        return Outcome.Ok(Unit)
    }
}
