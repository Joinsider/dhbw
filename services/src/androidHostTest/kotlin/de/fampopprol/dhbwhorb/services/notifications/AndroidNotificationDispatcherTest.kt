/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.services.notifications

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AndroidNotificationDispatcherTest {

    private fun grantedApp(): Application {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        return app
    }

    private fun registerLauncher(app: Application) {
        val component = ComponentName(app.packageName, "${app.packageName}.MainActivity")
        val packageManagerShadow = shadowOf(app.packageManager)
        packageManagerShadow.addActivityIfNotPresent(component)
        packageManagerShadow.addIntentFilterForActivity(
            component,
            IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) },
        )
    }

    @Test
    fun showNotification_forChange_attachesChangeHistoryTapIntent() = runTest {
        val app = grantedApp()
        registerLauncher(app)
        val dispatcher = AndroidNotificationDispatcher(app)

        dispatcher.showNotification(
            title = "Room changed",
            message = "MATHE moved to HOR-200",
            notificationKey = "change_1",
            opensChangeHistory = true,
        )

        val notification = shadowOf(app.getSystemService(NotificationManager::class.java))
            .allNotifications
            .single()
        val contentIntent = notification.contentIntent
        assertNotNull(contentIntent)
        assertTrue(NotificationTapIntent.opensChangeHistory(shadowOf(contentIntent).savedIntent))
    }

    @Test
    fun showNotification_forReminder_setsNoChangeHistoryIntent() = runTest {
        val app = grantedApp()
        registerLauncher(app)
        val dispatcher = AndroidNotificationDispatcher(app)

        dispatcher.showNotification(
            title = "Upcoming lecture",
            message = "MATHE in 15 min",
            notificationKey = "reminder_1",
            opensChangeHistory = false,
        )

        val notification = shadowOf(app.getSystemService(NotificationManager::class.java))
            .allNotifications
            .single()
        assertNull(notification.contentIntent)
    }

    @Test
    fun showNotification_forChangeWithoutLauncher_postsWithoutContentIntent() = runTest {
        val app = grantedApp()
        val dispatcher = AndroidNotificationDispatcher(app)

        dispatcher.showNotification(
            title = "Room changed",
            message = "MATHE moved to HOR-200",
            notificationKey = "change_no_launcher",
            opensChangeHistory = true,
        )

        val notification = shadowOf(app.getSystemService(NotificationManager::class.java))
            .allNotifications
            .single()
        assertNull(notification.contentIntent)
    }

    @Test
    fun showSummaryNotification_attachesChangeHistoryTapIntent() = runTest {
        val app = grantedApp()
        registerLauncher(app)
        val dispatcher = AndroidNotificationDispatcher(app)

        dispatcher.showSummaryNotification(
            title = "Timetable changes",
            message = "Multiple lectures changed",
            changeCount = 3,
        )

        val notification = shadowOf(app.getSystemService(NotificationManager::class.java))
            .allNotifications
            .single()
        assertEquals(1, shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications.size)
        val contentIntent = notification.contentIntent
        assertNotNull(contentIntent)
        assertTrue(NotificationTapIntent.opensChangeHistory(shadowOf(contentIntent).savedIntent))
    }
}
