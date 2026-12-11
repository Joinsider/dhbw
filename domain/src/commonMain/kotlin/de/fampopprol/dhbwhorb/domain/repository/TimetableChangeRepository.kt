/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.domain.repository

import de.fampopprol.dhbwhorb.core.error.Outcome
import de.fampopprol.dhbwhorb.domain.model.TimetableChange
import kotlinx.coroutines.flow.Flow

/**
 * The change history: every timetable change the background check notified the user about.
 *
 * A notification is gone once it is swiped away, and before this there was nowhere in the app to
 * read what it had said. Lecture reminders are not changes and never land here.
 */
interface TimetableChangeRepository {

    /**
     * Every stored change, newest first, followed live: a background check that finds something
     * while the history is open shows up without a reload.
     */
    fun observeChanges(): Flow<List<TimetableChange>>

    /**
     * Stores [changes] as unseen and drops what has grown too old to matter.
     *
     * Their ids are ignored; the store assigns them.
     */
    suspend fun record(changes: List<TimetableChange>): Outcome<Unit>

    /** Marks every stored change as seen — the history was opened. */
    suspend fun markAllSeen(): Outcome<Unit>

    /** Empties the history. */
    suspend fun clear(): Outcome<Unit>
}
