/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.ui.mensa

import androidx.compose.foundation.HorizontalScrollbar
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.abs

@Composable
actual fun MensaDayChipsContainer(
    listState: LazyListState,
    modifier: Modifier,
    content: @Composable () -> Unit
) {
    val scope = rememberCoroutineScope()
    val canScroll = listState.canScrollForward || listState.canScrollBackward

    Column(modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(listState) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (event.type == PointerEventType.Scroll &&
                                (listState.canScrollForward || listState.canScrollBackward)
                            ) {
                                val delta = event.changes.firstOrNull()?.scrollDelta
                                if (delta != null) {
                                    val primary = if (abs(delta.x) > abs(delta.y)) delta.x else delta.y
                                    if (primary != 0f) {
                                        scope.launch { listState.scrollBy(primary * 60f) }
                                        event.changes.forEach { it.consume() }
                                    }
                                }
                            }
                        }
                    }
                }
                .pointerInput(listState) {
                    awaitEachGesture {
                        val down = awaitFirstDown(
                            requireUnconsumed = false,
                            pass = PointerEventPass.Initial
                        )
                        var totalDragX = 0f
                        var dragging = false
                        val touchSlop = viewConfiguration.touchSlop

                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id }
                                ?: event.changes.firstOrNull()
                                ?: break

                            if (!change.pressed) {
                                if (dragging) {
                                    change.consume()
                                }
                                break
                            }

                            val dx = change.positionChange().x
                            if (!dragging) {
                                totalDragX += dx
                                if (abs(totalDragX) > touchSlop) {
                                    dragging = true
                                    scope.launch { listState.scrollBy(-totalDragX) }
                                    change.consume()
                                }
                            } else if (dx != 0f) {
                                scope.launch { listState.scrollBy(-dx) }
                                change.consume()
                            } else {
                                change.consume()
                            }
                        }
                    }
                }
        ) {
            content()
        }

        if (canScroll) {
            HorizontalScrollbar(
                adapter = rememberScrollbarAdapter(listState),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp)
            )
        }
    }
}
