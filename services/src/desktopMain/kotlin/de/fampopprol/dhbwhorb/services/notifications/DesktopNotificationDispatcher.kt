/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.services.notifications

import io.github.aakira.napier.Napier
import java.awt.SystemTray
import java.awt.TrayIcon
import java.awt.Toolkit

/**
 * Desktop (JVM) implementation of [NotificationDispatcher] using AWT SystemTray.
 *
 * A tray balloon has no payload, so what a click opens is remembered here: AWT reports a click on
 * the last message shown (and a double click on the icon) as one action event, and
 * [lastMessageOpensChangeHistory] says whether that message was a timetable change. A reminder
 * clears it, so clicking one does not open the history. `main.kt` sets
 * [onChangeNotificationClicked].
 */
class DesktopNotificationDispatcher internal constructor(
    private var showBalloon: ((title: String, message: String) -> Unit)?,
) : NotificationDispatcher {

    companion object {
        private const val TAG = "NotificationDispatcher"
    }

    /** Called on the AWT event thread when the user clicks a change notification. */
    @Volatile
    var onChangeNotificationClicked: (() -> Unit)? = null

    @Volatile
    private var lastMessageOpensChangeHistory = false

    constructor() : this(showBalloon = null) {
        Napier.d("NotificationDispatcher (desktop) instance created", tag = TAG)
        setupSystemTray()
    }

    /**
     * Setup system tray icon for notifications.
     */
    private fun setupSystemTray() {
        Napier.d("Setting up system tray (desktop)", tag = TAG)
        if (!SystemTray.isSupported()) {
            Napier.w("System tray not supported on this platform", tag = TAG)
            return
        }

        try {
            val tray = SystemTray.getSystemTray()

            // Create a simple tray icon (use a default icon for now)
            val image = Toolkit.getDefaultToolkit().createImage(ByteArray(0))
            val icon = TrayIcon(image, "Horb Studenten App").apply {
                isImageAutoSize = true
                addActionListener { onTrayAction() }
            }
            showBalloon = { title, message -> icon.displayMessage(title, message, TrayIcon.MessageType.INFO) }

            // Only add if not already added
            if (tray.trayIcons.isEmpty()) {
                tray.add(icon)
            }

            Napier.d("System tray initialized (desktop)", tag = TAG)
        } catch (e: Exception) {
            Napier.e("Failed to setup system tray: ${e.message}", tag = TAG)
        }
    }

    internal fun onTrayAction() {
        if (!lastMessageOpensChangeHistory) return
        Napier.d("Change notification clicked (desktop)", tag = TAG)
        onChangeNotificationClicked?.invoke()
    }

    /**
     * Request notification permission (always granted on desktop).
     */
    override suspend fun requestPermission(): Boolean {
        val supported = SystemTray.isSupported()
        Napier.d("requestPermission (desktop) -> $supported", tag = TAG)
        return supported
    }

    /**
     * Check if notification permission is granted (always true if system tray supported).
     */
    override suspend fun hasPermission(): Boolean {
        val supported = SystemTray.isSupported()
        Napier.d("hasPermission (desktop) -> $supported", tag = TAG)
        return supported
    }

    /**
     * Show a notification using system tray.
     */
    override suspend fun showNotification(
        title: String,
        message: String,
        notificationKey: String,
        opensChangeHistory: Boolean,
    ) {
        Napier.d("showNotification (desktop) requested: notificationKey=$notificationKey, title='$title', message='$message'", tag = TAG)
        val balloon = showBalloon
        if (balloon == null) {
            Napier.w("Cannot show notification: system tray not available", tag = TAG)
            return
        }

        try {
            lastMessageOpensChangeHistory = opensChangeHistory
            balloon(title, message)
            Napier.d("Notification shown for lecture $notificationKey (desktop)", tag = TAG)
        } catch (e: Exception) {
            Napier.e("Failed to show notification: ${e.message}", tag = TAG)
        }
    }

    /**
     * Show a summary notification for multiple lecture changes.
     */
    override suspend fun showSummaryNotification(title: String, message: String, changeCount: Int) {
        Napier.d("showSummaryNotification (desktop) requested: count=$changeCount, title='$title', message='$message'", tag = TAG)
        val balloon = showBalloon
        if (balloon == null) {
            Napier.w("Cannot show notification: system tray not available", tag = TAG)
            return
        }

        try {
            lastMessageOpensChangeHistory = true
            balloon(title, "$message ($changeCount changes)")
            Napier.d("Summary notification shown for $changeCount changes (desktop)", tag = TAG)
        } catch (e: Exception) {
            Napier.e("Failed to show summary notification: ${e.message}", tag = TAG)
        }
    }
}
