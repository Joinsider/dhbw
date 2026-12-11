/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.services.notifications

import kotlinx.coroutines.test.runTest
import java.awt.SystemTray
import kotlin.test.Test
import kotlin.test.assertEquals

class DesktopNotificationDispatcherTest {

    @Test
    fun showNotification_forChange_marksClickTargetAsHistory() = runTest {
        val balloons = mutableListOf<Pair<String, String>>()
        val dispatcher = DesktopNotificationDispatcher(showBalloon = { title, message ->
            balloons += title to message
        })
        var clicks = 0
        dispatcher.onChangeNotificationClicked = { clicks++ }

        dispatcher.showNotification("Moved", "MATHE moved", "k1", opensChangeHistory = true)
        dispatcher.onTrayAction()

        assertEquals(listOf("Moved" to "MATHE moved"), balloons)
        assertEquals(1, clicks)
    }

    @Test
    fun showNotification_forReminder_clearsPreviousChangeClickTarget() = runTest {
        val dispatcher = DesktopNotificationDispatcher(showBalloon = { _, _ -> })
        var clicks = 0
        dispatcher.onChangeNotificationClicked = { clicks++ }

        dispatcher.showNotification("Moved", "MATHE moved", "k1", opensChangeHistory = true)
        dispatcher.showNotification("Reminder", "Starts soon", "r1", opensChangeHistory = false)
        dispatcher.onTrayAction()

        assertEquals(0, clicks)
    }

    @Test
    fun showSummaryNotification_formatsCount_andOpensChangeHistoryOnClick() = runTest {
        val balloons = mutableListOf<Pair<String, String>>()
        val dispatcher = DesktopNotificationDispatcher(showBalloon = { title, message ->
            balloons += title to message
        })
        var clicks = 0
        dispatcher.onChangeNotificationClicked = { clicks++ }

        dispatcher.showSummaryNotification("Changes", "Details", changeCount = 3)
        dispatcher.onTrayAction()

        assertEquals(listOf("Changes" to "Details (3 changes)"), balloons)
        assertEquals(1, clicks)
    }

    @Test
    fun onTrayAction_withoutCallback_doesNothing() = runTest {
        val dispatcher = DesktopNotificationDispatcher(showBalloon = { _, _ -> })
        dispatcher.showNotification("Moved", "MATHE moved", "k1", opensChangeHistory = true)

        dispatcher.onTrayAction()
    }

    @Test
    fun missingOrFailingBalloon_doesNotPropagateOrTriggerClick() = runTest {
        val unavailable = DesktopNotificationDispatcher(showBalloon = null)
        var unavailableClicks = 0
        unavailable.onChangeNotificationClicked = { unavailableClicks++ }
        unavailable.showNotification("Moved", "MATHE", "k1", opensChangeHistory = true)
        unavailable.showSummaryNotification("Changes", "Details", changeCount = 2)
        unavailable.onTrayAction()
        assertEquals(0, unavailableClicks)

        val throwing = DesktopNotificationDispatcher(showBalloon = { _, _ ->
            throw IllegalStateException("tray unavailable")
        })
        throwing.showNotification("Moved", "MATHE", "k1", opensChangeHistory = true)
        throwing.showSummaryNotification("Changes", "Details", changeCount = 2)
    }

    @Test
    fun defaultConstructor_reportsSystemTraySupport() = runTest {
        val dispatcher = DesktopNotificationDispatcher()
        val expected = SystemTray.isSupported()

        assertEquals(expected, dispatcher.hasPermission())
        assertEquals(expected, dispatcher.requestPermission())
    }
}
