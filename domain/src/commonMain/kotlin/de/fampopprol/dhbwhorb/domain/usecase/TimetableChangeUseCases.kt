/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.domain.usecase

import de.fampopprol.dhbwhorb.core.error.Outcome
import de.fampopprol.dhbwhorb.domain.model.TimetableChange
import de.fampopprol.dhbwhorb.domain.repository.TimetableChangeRepository
import kotlinx.coroutines.flow.Flow

/** The change history, newest first, followed live. */
class ObserveTimetableChanges(private val repository: TimetableChangeRepository) {
    operator fun invoke(): Flow<List<TimetableChange>> = repository.observeChanges()
}

/** The history was opened: nothing in it is new any more. */
class MarkTimetableChangesSeen(private val repository: TimetableChangeRepository) {
    suspend operator fun invoke(): Outcome<Unit> = repository.markAllSeen()
}

/** The user emptied the history. */
class ClearTimetableChanges(private val repository: TimetableChangeRepository) {
    suspend operator fun invoke(): Outcome<Unit> = repository.clear()
}
