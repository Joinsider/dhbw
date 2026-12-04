/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.ui.changes

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import de.fampopprol.dhbwhorb.domain.model.TimetableChange
import de.fampopprol.dhbwhorb.domain.model.TimetableChangeKind
import de.fampopprol.dhbwhorb.resources.Res
import de.fampopprol.dhbwhorb.resources.changes_became_exam_text
import de.fampopprol.dhbwhorb.resources.changes_count
import de.fampopprol.dhbwhorb.resources.changes_count_one
import de.fampopprol.dhbwhorb.resources.changes_date
import de.fampopprol.dhbwhorb.resources.changes_empty_text
import de.fampopprol.dhbwhorb.resources.changes_empty_title
import de.fampopprol.dhbwhorb.resources.changes_kind_added
import de.fampopprol.dhbwhorb.resources.changes_kind_became_exam
import de.fampopprol.dhbwhorb.resources.changes_kind_cancelled
import de.fampopprol.dhbwhorb.resources.changes_kind_lecturer
import de.fampopprol.dhbwhorb.resources.changes_kind_moved
import de.fampopprol.dhbwhorb.resources.changes_kind_no_longer_exam
import de.fampopprol.dhbwhorb.resources.changes_kind_room
import de.fampopprol.dhbwhorb.resources.changes_new_badge
import de.fampopprol.dhbwhorb.resources.changes_no_lecturer
import de.fampopprol.dhbwhorb.resources.changes_no_longer_exam_text
import de.fampopprol.dhbwhorb.resources.changes_no_room
import de.fampopprol.dhbwhorb.resources.changes_past
import de.fampopprol.dhbwhorb.resources.changes_today
import de.fampopprol.dhbwhorb.resources.changes_unknown
import de.fampopprol.dhbwhorb.resources.changes_yesterday
import de.fampopprol.dhbwhorb.ui.schedule.modules.week.getDayName
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Instant

/**
 * One change, as a card: what kind of change on top, the course, then before and after.
 *
 * The "before" side is struck through rather than labelled, so a move reads at a glance as
 * "this slot, now that one" without the words "from" and "to" in two languages.
 *
 * @param isNew shows the "New" badge — the change arrived since the history was last opened.
 * @param isOver the lecture it is about has already ended; drawn quieter, since it no longer
 *   affects anything.
 */
@Composable
fun TimetableChangeCard(
    change: TimetableChange,
    isNew: Boolean,
    isOver: Boolean,
    timeZone: TimeZone,
    modifier: Modifier = Modifier,
) {
    val look = change.kind.look()

    ElevatedCard(
        modifier = modifier.fillMaxWidth().testTag("timetableChange_${change.id}"),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Row(
            modifier = Modifier
                .padding(16.dp)
                .alpha(if (isOver) 0.6f else 1f),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(look.container, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = look.icon,
                    contentDescription = null,
                    tint = look.onContainer,
                    modifier = Modifier.size(22.dp)
                )
            }

            Spacer(Modifier.width(14.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(look.label),
                        style = MaterialTheme.typography.labelLarge,
                        color = look.accent,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isNew) {
                        Spacer(Modifier.width(8.dp))
                        NewBadge()
                    }
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = detectionTime(change.detectedAtEpochMillis, timeZone),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Text(
                    text = change.courseName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                ChangeDetails(change)

                if (isOver) {
                    Text(
                        text = stringResource(Res.string.changes_past),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

/** The before/after part of a card, per kind. */
@Composable
private fun ChangeDetails(change: TimetableChange) {
    val slot = slotText(change.startTime, change.endTime)
    val secondary = MaterialTheme.colorScheme.onSurfaceVariant

    when (change.kind) {
        TimetableChangeKind.MOVED -> {
            BeforeAfter(before = slotText(change.previousStartTime, change.previousEndTime), after = slot)
        }

        TimetableChangeKind.ROOM_CHANGED -> {
            DetailLine(slot, secondary)
            val none = stringResource(Res.string.changes_no_room)
            BeforeAfter(
                before = change.previousLocation.orIfBlank(none),
                after = change.location.orIfBlank(none)
            )
        }

        TimetableChangeKind.LECTURER_CHANGED -> {
            DetailLine(slot, secondary)
            val none = stringResource(Res.string.changes_no_lecturer)
            BeforeAfter(
                before = change.previousLecturers.joinToString(", ").ifBlank { none },
                after = change.lecturers.joinToString(", ").ifBlank { none }
            )
        }

        TimetableChangeKind.BECAME_EXAM -> {
            DetailLine(slot, secondary)
            DetailLine(stringResource(Res.string.changes_became_exam_text), MaterialTheme.colorScheme.onSurface)
        }

        TimetableChangeKind.NO_LONGER_EXAM -> {
            DetailLine(slot, secondary)
            DetailLine(stringResource(Res.string.changes_no_longer_exam_text), MaterialTheme.colorScheme.onSurface)
        }

        TimetableChangeKind.CANCELLED -> {
            Text(
                text = slot,
                style = MaterialTheme.typography.bodyMedium,
                color = secondary,
                textDecoration = TextDecoration.LineThrough
            )
            change.location?.takeIf { it.isNotBlank() }?.let { DetailLine(it, secondary) }
        }

        TimetableChangeKind.ADDED -> {
            DetailLine(slot, MaterialTheme.colorScheme.onSurface)
            change.location?.takeIf { it.isNotBlank() }?.let { DetailLine(it, secondary) }
        }
    }
}

@Composable
private fun DetailLine(text: String, color: Color) {
    Text(text = text, style = MaterialTheme.typography.bodyMedium, color = color)
}

/** `~~before~~  →  after`, in one text so a long pair wraps like a sentence. */
@Composable
private fun BeforeAfter(before: String, after: String) {
    val secondary = MaterialTheme.colorScheme.onSurfaceVariant
    val primary = MaterialTheme.colorScheme.onSurface
    Text(
        text = buildAnnotatedString {
            withStyle(SpanStyle(color = secondary, textDecoration = TextDecoration.LineThrough)) {
                append(before)
            }
            withStyle(SpanStyle(color = secondary)) { append("  →  ") }
            withStyle(SpanStyle(color = primary, fontWeight = FontWeight.SemiBold)) { append(after) }
        },
        style = MaterialTheme.typography.bodyMedium
    )
}

@Composable
private fun NewBadge() {
    Surface(
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        shape = MaterialTheme.shapes.extraSmall
    ) {
        Text(
            text = stringResource(Res.string.changes_new_badge),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
        )
    }
}

/** "Today · 3 changes" above the cards of one day. */
@Composable
fun TimetableChangeDayHeader(
    date: LocalDate,
    today: LocalDate,
    count: Int,
    modifier: Modifier = Modifier,
) {
    val label = when (date) {
        today -> stringResource(Res.string.changes_today)
        today.minus(1, DateTimeUnit.DAY) -> stringResource(Res.string.changes_yesterday)
        else -> stringResource(
            Res.string.changes_date,
            getDayName(date.dayOfWeek, short = false),
            date.day.pad(),
            date.month.number.pad()
        )
    }
    Row(
        modifier = modifier.fillMaxWidth().padding(top = 8.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = if (count == 1) {
                stringResource(Res.string.changes_count_one)
            } else {
                stringResource(Res.string.changes_count, count)
            },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** What the history shows before anything has changed. */
@Composable
fun TimetableChangesEmpty(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxSize().padding(32.dp).testTag("timetableChangesEmpty"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(88.dp)
                .background(MaterialTheme.colorScheme.secondaryContainer, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.History,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(44.dp)
            )
        }
        Spacer(Modifier.size(20.dp))
        Text(
            text = stringResource(Res.string.changes_empty_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.size(8.dp))
        Text(
            text = stringResource(Res.string.changes_empty_text),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

// ── Formatting ──────────────────────────────────────────────────────────────────────────────

private data class KindLook(
    val icon: ImageVector,
    val label: org.jetbrains.compose.resources.StringResource,
    val container: Color,
    val onContainer: Color,
    val accent: Color,
)

@Composable
private fun TimetableChangeKind.look(): KindLook {
    val c = MaterialTheme.colorScheme
    return when (this) {
        TimetableChangeKind.CANCELLED ->
            KindLook(Icons.Filled.EventBusy, Res.string.changes_kind_cancelled, c.errorContainer, c.onErrorContainer, c.error)
        TimetableChangeKind.MOVED ->
            KindLook(Icons.Filled.Schedule, Res.string.changes_kind_moved, c.tertiaryContainer, c.onTertiaryContainer, c.tertiary)
        TimetableChangeKind.ADDED ->
            KindLook(Icons.Filled.EventAvailable, Res.string.changes_kind_added, c.primaryContainer, c.onPrimaryContainer, c.primary)
        TimetableChangeKind.ROOM_CHANGED ->
            KindLook(Icons.Filled.MeetingRoom, Res.string.changes_kind_room, c.secondaryContainer, c.onSecondaryContainer, c.secondary)
        TimetableChangeKind.LECTURER_CHANGED ->
            KindLook(Icons.Filled.Person, Res.string.changes_kind_lecturer, c.secondaryContainer, c.onSecondaryContainer, c.secondary)
        TimetableChangeKind.BECAME_EXAM ->
            KindLook(Icons.Filled.Quiz, Res.string.changes_kind_became_exam, c.tertiaryContainer, c.onTertiaryContainer, c.tertiary)
        TimetableChangeKind.NO_LONGER_EXAM ->
            KindLook(Icons.Filled.School, Res.string.changes_kind_no_longer_exam, c.secondaryContainer, c.onSecondaryContainer, c.secondary)
    }
}

/** `Mon, 08/12 · 09:00–12:15`, or without the end when it is not known. */
@Composable
private fun slotText(start: LocalDateTime?, end: LocalDateTime?): String {
    if (start == null) return stringResource(Res.string.changes_unknown)
    val date = stringResource(
        Res.string.changes_date,
        getDayName(start.dayOfWeek, short = true),
        start.day.pad(),
        start.month.number.pad()
    )
    val endText = end?.takeIf { it.date == start.date }?.let { "–${it.clock()}" }.orEmpty()
    return "$date · ${start.clock()}$endText"
}

private fun detectionTime(epochMillis: Long, timeZone: TimeZone): String =
    Instant.fromEpochMilliseconds(epochMillis).toLocalDateTime(timeZone).clock()

private fun LocalDateTime.clock(): String = "${hour.pad()}:${minute.pad()}"

private fun Int.pad(): String = toString().padStart(2, '0')

private fun String?.orIfBlank(fallback: String): String = if (isNullOrBlank()) fallback else this
