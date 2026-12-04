/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.ui.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import de.fampopprol.dhbwhorb.data.helpers.TimeHelper
import de.fampopprol.dhbwhorb.presentation.timetable.changes.TimetableChangesIntent
import de.fampopprol.dhbwhorb.presentation.timetable.changes.TimetableChangesStore
import de.fampopprol.dhbwhorb.resources.Res
import de.fampopprol.dhbwhorb.resources.back
import de.fampopprol.dhbwhorb.resources.cancel
import de.fampopprol.dhbwhorb.resources.changes_clear
import de.fampopprol.dhbwhorb.resources.changes_clear_confirm
import de.fampopprol.dhbwhorb.resources.changes_clear_text
import de.fampopprol.dhbwhorb.resources.changes_clear_title
import de.fampopprol.dhbwhorb.resources.changes_title
import de.fampopprol.dhbwhorb.ui.changes.TimetableChangeCard
import de.fampopprol.dhbwhorb.ui.changes.TimetableChangeDayHeader
import de.fampopprol.dhbwhorb.ui.changes.TimetableChangesEmpty
import de.fampopprol.dhbwhorb.ui.store.collectState
import de.fampopprol.dhbwhorb.util.isMobilePlatform
import kotlinx.datetime.TimeZone
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/**
 * Every timetable change the app has notified the user about, grouped by the day it was found.
 *
 * Opened from the history button on the timetable. Opening it marks everything as seen — that is
 * what clears the badge — while the cards that were new keep their "New" badge until the screen
 * is left, so the user can still see what the badge was about.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimetableChangesPage(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    store: TimetableChangesStore = koinInject(),
) {
    val state by store.collectState()
    var confirmClear by rememberSaveable { mutableStateOf(false) }

    // Watch is deduplicated, so this is a no-op when the timetable has already started it — and
    // the start that matters when a deep link opens this screen first.
    LaunchedEffect(store) { store.dispatch(TimetableChangesIntent.Watch) }
    DisposableEffect(store) {
        store.dispatch(TimetableChangesIntent.Opened)
        onDispose { store.dispatch(TimetableChangesIntent.Closed) }
    }

    val timeZone = remember { TimeZone.currentSystemDefault() }
    val now = remember { TimeHelper.now() }

    Scaffold(
        modifier = if (isMobilePlatform()) modifier.statusBarsPadding() else modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(Res.string.changes_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("timetableChangesBack")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(Res.string.back))
                    }
                },
                actions = {
                    if (state.changes.isNotEmpty()) {
                        IconButton(
                            onClick = { confirmClear = true },
                            modifier = Modifier.testTag("timetableChangesClear")
                        ) {
                            Icon(Icons.Outlined.DeleteSweep, contentDescription = stringResource(Res.string.changes_clear))
                        }
                    }
                }
            )
        }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            when {
                // Nothing is drawn until the first read, so an empty history does not flash the
                // "no changes" text at someone who has some.
                !state.hasLoaded -> Unit
                state.changes.isEmpty() -> TimetableChangesEmpty()
                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize().testTag("timetableChangesList"),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    for (day in state.groupByDay(timeZone)) {
                        item(key = "day_${day.date}") {
                            TimetableChangeDayHeader(date = day.date, today = now.date, count = day.changes.size)
                        }
                        items(day.changes, key = { it.id }) { change ->
                            TimetableChangeCard(
                                change = change,
                                isNew = state.isNew(change),
                                isOver = (change.endTime ?: change.startTime) < now,
                                timeZone = timeZone
                            )
                        }
                    }
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(stringResource(Res.string.changes_clear_title)) },
            text = { Text(stringResource(Res.string.changes_clear_text)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmClear = false
                        store.dispatch(TimetableChangesIntent.Clear)
                    },
                    modifier = Modifier.testTag("timetableChangesClearConfirm")
                ) { Text(stringResource(Res.string.changes_clear_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text(stringResource(Res.string.cancel)) }
            }
        )
    }
}
