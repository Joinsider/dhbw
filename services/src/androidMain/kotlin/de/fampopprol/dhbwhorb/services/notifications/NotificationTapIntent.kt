/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.services.notifications

import android.app.PendingIntent
import android.content.Context
import android.content.Intent

/**
 * What a tap on a timetable-change notification starts on Android.
 *
 * The app's own launch intent plus an extra, rather than an explicit `MainActivity` class (which
 * lives in `:androidApp`, out of this module's reach) or the `dhbw://changes` deep link (which the
 * navigation graph would also act on, so a cold start would navigate twice). `CLEAR_TOP` with
 * `SINGLE_TOP` hands a running activity the intent through `onNewIntent` instead of stacking a
 * second one; `MainActivity` reads it with [opensChangeHistory].
 */
object NotificationTapIntent {

    const val EXTRA_OPEN = "de.fampopprol.dhbwhorb.extra.OPEN"
    const val OPEN_CHANGE_HISTORY = "change_history"

    /** One request code for every change notification: they all lead to the same place. */
    private const val REQUEST_CHANGE_HISTORY = 4711

    /** Null only if the package has no launcher activity, which an installed app always has. */
    fun changeHistory(context: Context): PendingIntent? {
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return null
        launch.putExtra(EXTRA_OPEN, OPEN_CHANGE_HISTORY)
        launch.addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        )
        return PendingIntent.getActivity(
            context,
            REQUEST_CHANGE_HISTORY,
            launch,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun opensChangeHistory(intent: Intent?): Boolean =
        intent?.getStringExtra(EXTRA_OPEN) == OPEN_CHANGE_HISTORY
}
