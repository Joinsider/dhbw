/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.presentation.timetable.changes

import de.fampopprol.dhbwhorb.domain.model.TimetableChange
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/** The changes found on one calendar day, newest first. */
data class TimetableChangeDay(
    val date: LocalDate,
    val changes: List<TimetableChange>,
)

/**
 * The change history.
 *
 * @param changes every stored change, newest first, as the repository delivers them.
 * @param hasLoaded false until the first list has arrived, so an empty history is not shown as
 *   "nothing changed" before it has been read.
 * @param highlightedIds the changes that were unseen when the history was opened. Opening it marks
 *   everything as seen at once, and this is what still lets the screen point at what is new for
 *   the rest of that visit.
 */
data class TimetableChangesState(
    val changes: List<TimetableChange> = emptyList(),
    val hasLoaded: Boolean = false,
    val highlightedIds: Set<Long> = emptySet(),
) {
    /** How many changes nobody has looked at yet — the badge on the timetable's history button. */
    val unseenCount: Int
        get() = changes.count { !it.isSeen }

    /** Whether a change should be marked as new on screen. */
    fun isNew(change: TimetableChange): Boolean = !change.isSeen || change.id in highlightedIds

    /**
     * The history grouped by the day each change was found, in the device's time zone.
     *
     * A getter rather than a field: the time zone is the device's, and reading it does not belong
     * in the reducer.
     */
    val days: List<TimetableChangeDay>
        get() = groupByDay(TimeZone.currentSystemDefault())

    fun groupByDay(timeZone: TimeZone): List<TimetableChangeDay> =
        changes
            .groupBy { Instant.fromEpochMilliseconds(it.detectedAtEpochMillis).toLocalDateTime(timeZone).date }
            .map { (date, list) -> TimetableChangeDay(date, list) }
            .sortedByDescending { it.date }
}

sealed interface TimetableChangesIntent {
    /**
     * Follow the stored history for as long as the store lives. A second dispatch while the first
     * runs is dropped, so every screen that shows the badge can simply send it.
     */
    data object Watch : TimetableChangesIntent

    /** The history screen appeared: remember what is new, then mark it all as seen. */
    data object Opened : TimetableChangesIntent

    /** The history screen went away: nothing is highlighted any more. */
    data object Closed : TimetableChangesIntent

    /** Empty the history. */
    data object Clear : TimetableChangesIntent
}

sealed interface TimetableChangesMsg {
    data class ChangesLoaded(val changes: List<TimetableChange>) : TimetableChangesMsg
    data object Opened : TimetableChangesMsg
    data object Closed : TimetableChangesMsg
}

sealed interface TimetableChangesEffect
