/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.ui.mensa

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.ScrollWheel
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class MensaDayChipsContainerDesktopTest {

    @Test
    fun supportsMouseWheelScrollDragAndClicks() = runComposeUiTest {
        val clickedIndices = mutableListOf<Int>()
        lateinit var capturedListState: androidx.compose.foundation.lazy.LazyListState

        setContent {
            val listState = rememberLazyListState()
            capturedListState = listState
            val itemsList = remember { (0 until 20).toList() }

            Box(modifier = Modifier.width(360.dp)) {
                MensaDayChipsContainer(
                    listState = listState,
                    modifier = Modifier.testTag("chipsContainer")
                ) {
                    LazyRow(
                        state = listState,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(itemsList, key = { it }) { index ->
                            Text(
                                text = "Tag $index",
                                modifier = Modifier
                                    .width(100.dp)
                                    .clickable { clickedIndices += index }
                                    .padding(12.dp)
                            )
                        }
                    }
                }
            }
        }
        waitForIdle()

        assertTrue(capturedListState.canScrollForward)
        assertEquals(0, capturedListState.firstVisibleItemIndex)

        // Vertical wheel scroll maps to horizontal list scrolling
        onNodeWithTag("chipsContainer").performMouseInput {
            moveTo(Offset(180f, 20f))
            scroll(delta = 4f, scrollWheel = ScrollWheel.Vertical)
        }
        waitForIdle()
        assertTrue(
            capturedListState.firstVisibleItemIndex > 0 ||
                capturedListState.firstVisibleItemScrollOffset > 0
        )

        // Left-click drag scrolls horizontally without firing item click
        val beforeDragIndex = capturedListState.firstVisibleItemIndex
        val beforeDragOffset = capturedListState.firstVisibleItemScrollOffset
        val clicksBeforeDrag = clickedIndices.size
        onNodeWithTag("chipsContainer").performMouseInput {
            moveTo(Offset(260f, 20f))
            press()
            moveBy(Offset(-50f, 0f))
            moveBy(Offset(-90f, 0f))
            release()
        }
        waitForIdle()
        assertTrue(
            capturedListState.firstVisibleItemIndex > beforeDragIndex ||
                capturedListState.firstVisibleItemScrollOffset > beforeDragOffset
        )
        assertEquals(clicksBeforeDrag, clickedIndices.size)

        // Short click without drag triggers chip click
        onNodeWithTag("chipsContainer").performMouseInput {
            moveTo(Offset(40f, 20f))
            press()
            release()
        }
        waitForIdle()
        assertEquals(clicksBeforeDrag + 1, clickedIndices.size)
    }
}
