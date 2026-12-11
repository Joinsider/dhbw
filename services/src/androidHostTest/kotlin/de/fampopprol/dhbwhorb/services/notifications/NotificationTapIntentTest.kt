/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.services.notifications

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.test.core.app.ApplicationProvider
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NotificationTapIntentTest {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @Test
    fun opensChangeHistory_matchesOnlyTheExpectedExtra() {
        val matching = Intent().putExtra(
            NotificationTapIntent.EXTRA_OPEN,
            NotificationTapIntent.OPEN_CHANGE_HISTORY,
        )
        val otherExtra = Intent().putExtra(NotificationTapIntent.EXTRA_OPEN, "something_else")

        assertTrue(NotificationTapIntent.opensChangeHistory(matching))
        assertFalse(NotificationTapIntent.opensChangeHistory(null))
        assertFalse(NotificationTapIntent.opensChangeHistory(Intent()))
        assertFalse(NotificationTapIntent.opensChangeHistory(otherExtra))
    }

    @Test
    fun changeHistory_returnsNullWhenNoLauncherActivityExists() {
        assertNull(NotificationTapIntent.changeHistory(context))
    }

    @Test
    fun changeHistory_buildsLaunchPendingIntentWithOpenExtraAndReuseFlags() {
        val component = ComponentName(context.packageName, "${context.packageName}.MainActivity")
        val packageManagerShadow = shadowOf(context.packageManager)
        packageManagerShadow.addActivityIfNotPresent(component)
        packageManagerShadow.addIntentFilterForActivity(
            component,
            IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) },
        )

        val pendingIntent = NotificationTapIntent.changeHistory(context)
        assertNotNull(pendingIntent)

        val savedIntent = shadowOf(pendingIntent).savedIntent
        assertTrue(NotificationTapIntent.opensChangeHistory(savedIntent))
        val expectedFlags =
            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        assertEquals(expectedFlags, savedIntent.flags and expectedFlags)
    }
}
