/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.data.repository

import de.fampopprol.dhbwhorb.core.error.AppError
import de.fampopprol.dhbwhorb.core.error.Outcome
import de.fampopprol.dhbwhorb.data.storage.database.dao.timetable.TimetableChangeDao
import de.fampopprol.dhbwhorb.data.storage.database.entities.timetable.TimetableChangeEntity
import de.fampopprol.dhbwhorb.domain.model.TimetableChange
import de.fampopprol.dhbwhorb.domain.model.TimetableChangeKind
import de.fampopprol.dhbwhorb.domain.repository.TimetableChangeRepository
import io.github.aakira.napier.Napier
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlin.time.Clock

/**
 * The change history in the `timetable_changes` table.
 *
 * **What is kept:** changes found in the last [RETENTION_DAYS] days, at most [MAX_ENTRIES] of them.
 * The window matches how long the lecture cache keeps a week that has ended; a change to a lecture
 * two months gone answers no question anyone still has. Pruning happens on every [record], which
 * is the only time the table grows.
 *
 * @param clock now, as epoch millis; injectable for tests.
 */
class TimetableChangeRepositoryImpl(
    private val dao: TimetableChangeDao,
    private val clock: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) : TimetableChangeRepository {

    companion object {
        private const val TAG = "TimetableChangeRepo"

        const val RETENTION_DAYS = 60
        const val MAX_ENTRIES = 500

        private const val DAY_MILLIS = 24L * 60 * 60 * 1000
        private const val LIST_SEPARATOR = "\n"
    }

    override fun observeChanges(): Flow<List<TimetableChange>> =
        dao.observeAll()
            .map { rows -> rows.mapNotNull { it.toDomain() } }
            // A history that cannot be read shows as empty rather than taking the screen down.
            .catch { e -> Napier.e("Could not read the change history: ${e.message}", e, tag = TAG) }

    override suspend fun record(changes: List<TimetableChange>): Outcome<Unit> {
        if (changes.isEmpty()) return Outcome.Ok(Unit)
        return try {
            // Always unseen: whatever the caller passed, nobody has looked at it in the history yet.
            dao.insertAll(changes.map { it.toEntity().copy(seen = false) })
            dao.deleteDetectedBefore(clock() - RETENTION_DAYS * DAY_MILLIS)
            dao.keepNewest(MAX_ENTRIES)
            Outcome.Ok(Unit)
        } catch (e: Exception) {
            Napier.e("Could not record ${changes.size} change(s): ${e.message}", e, tag = TAG)
            Outcome.Err(AppError.Storage("recording timetable changes: ${e.message}"))
        }
    }

    override suspend fun markAllSeen(): Outcome<Unit> = try {
        dao.markAllSeen()
        Outcome.Ok(Unit)
    } catch (e: Exception) {
        Napier.e("Could not mark the changes as seen: ${e.message}", e, tag = TAG)
        Outcome.Err(AppError.Storage("marking timetable changes as seen: ${e.message}"))
    }

    override suspend fun clear(): Outcome<Unit> = try {
        dao.deleteAll()
        Outcome.Ok(Unit)
    } catch (e: Exception) {
        Napier.e("Could not clear the change history: ${e.message}", e, tag = TAG)
        Outcome.Err(AppError.Storage("clearing timetable changes: ${e.message}"))
    }

    private fun TimetableChange.toEntity() = TimetableChangeEntity(
        detectedAtMillis = detectedAtEpochMillis,
        kind = kind.name,
        courseName = courseName,
        startTime = startTime,
        endTime = endTime,
        previousStartTime = previousStartTime,
        previousEndTime = previousEndTime,
        previousLocation = previousLocation,
        location = location,
        previousLecturers = previousLecturers.joinToString(LIST_SEPARATOR),
        lecturers = lecturers.joinToString(LIST_SEPARATOR),
        seen = isSeen,
    )

    /** Null for a kind this build does not know — a row written by a newer version, say. */
    private fun TimetableChangeEntity.toDomain(): TimetableChange? {
        val kind = TimetableChangeKind.entries.firstOrNull { it.name == kind } ?: return null
        return TimetableChange(
            id = id,
            detectedAtEpochMillis = detectedAtMillis,
            kind = kind,
            courseName = courseName,
            startTime = startTime,
            endTime = endTime,
            previousStartTime = previousStartTime,
            previousEndTime = previousEndTime,
            previousLocation = previousLocation,
            location = location,
            previousLecturers = previousLecturers.toList(),
            lecturers = lecturers.toList(),
            isSeen = seen,
        )
    }

    private fun String.toList(): List<String> =
        if (isEmpty()) emptyList() else split(LIST_SEPARATOR)
}
