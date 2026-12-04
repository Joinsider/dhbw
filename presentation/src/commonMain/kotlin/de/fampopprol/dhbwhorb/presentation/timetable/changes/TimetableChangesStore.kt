/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.presentation.timetable.changes

import de.fampopprol.dhbwhorb.core.error.Outcome
import de.fampopprol.dhbwhorb.domain.usecase.ClearTimetableChanges
import de.fampopprol.dhbwhorb.domain.usecase.MarkTimetableChangesSeen
import de.fampopprol.dhbwhorb.domain.usecase.ObserveTimetableChanges
import de.fampopprol.dhbwhorb.presentation.store.BaseStore
import de.fampopprol.dhbwhorb.presentation.store.EffectScope
import io.github.aakira.napier.Napier
import kotlinx.coroutines.CoroutineScope

/**
 * The change history behind the timetable's history button.
 *
 * Not one of the session-scoped stores the app store resets on logout, and it does not need to
 * be: it holds nothing but what the database holds, logout empties that table, and the watch
 * delivers the empty list. Resetting would also cancel the watch, which nothing would restart.
 */
class TimetableChangesStore(
    private val observeChanges: ObserveTimetableChanges,
    private val markSeen: MarkTimetableChangesSeen,
    private val clearChanges: ClearTimetableChanges,
    scope: CoroutineScope,
) : BaseStore<TimetableChangesState, TimetableChangesIntent, TimetableChangesMsg, TimetableChangesEffect>(
    initialState = TimetableChangesState(),
    scope = scope,
) {
    private companion object {
        const val TAG = "TimetableChangesStore"
    }

    override fun reduce(state: TimetableChangesState, msg: TimetableChangesMsg) =
        reduceTimetableChanges(state, msg)

    override fun dedupeKey(intent: TimetableChangesIntent): Any? = when (intent) {
        TimetableChangesIntent.Watch -> "watch"
        TimetableChangesIntent.Clear -> "clear"
        else -> null
    }

    override suspend fun EffectScope<TimetableChangesMsg, TimetableChangesEffect>.handle(
        intent: TimetableChangesIntent,
        state: TimetableChangesState,
    ) {
        when (intent) {
            TimetableChangesIntent.Watch -> observeChanges().collect { changes ->
                emit(TimetableChangesMsg.ChangesLoaded(changes))
            }

            TimetableChangesIntent.Opened -> {
                // Reduced first, so the highlight is taken from the list before it turns seen.
                emit(TimetableChangesMsg.Opened)
                markAllSeen()
            }

            TimetableChangesIntent.Closed -> {
                emit(TimetableChangesMsg.Closed)
                // Whatever arrived while the screen was open has been seen too.
                markAllSeen()
            }

            TimetableChangesIntent.Clear -> when (val outcome = clearChanges()) {
                is Outcome.Ok -> Unit
                is Outcome.Err -> Napier.w("Could not clear the history: ${outcome.error}", tag = TAG)
            }
        }
    }

    private suspend fun markAllSeen() {
        val outcome = markSeen()
        if (outcome is Outcome.Err) Napier.w("Could not mark changes as seen: ${outcome.error}", tag = TAG)
    }
}

/**
 * The history state after [msg]. Top-level, so it cannot reach a repository or a clock.
 */
fun reduceTimetableChanges(state: TimetableChangesState, msg: TimetableChangesMsg): TimetableChangesState =
    when (msg) {
        is TimetableChangesMsg.ChangesLoaded -> state.copy(
            changes = msg.changes,
            hasLoaded = true,
            // A highlighted change that has since been removed (cleared, pruned) has nothing to point at.
            highlightedIds = state.highlightedIds intersect msg.changes.map { it.id }.toSet(),
        )

        TimetableChangesMsg.Opened -> state.copy(
            highlightedIds = state.highlightedIds + state.changes.filter { !it.isSeen }.map { it.id },
        )

        TimetableChangesMsg.Closed -> state.copy(highlightedIds = emptySet())
    }
