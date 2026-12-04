/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import de.fampopprol.dhbwhorb.data.storage.preferences.NotificationPreferencesInteractor
import de.fampopprol.dhbwhorb.presentation.app.AppIntent
import de.fampopprol.dhbwhorb.presentation.app.AppStore
import de.fampopprol.dhbwhorb.services.notifications.DesktopLectureMonitorScheduler
import de.fampopprol.dhbwhorb.services.notifications.DesktopNotificationDispatcher
import de.fampopprol.dhbwhorb.shared.initKoin
import io.github.aakira.napier.DebugAntilog
import io.github.aakira.napier.Napier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import org.koin.core.context.GlobalContext
import java.awt.Frame

private const val TAG = "Main"

/**
 * Desktop entry point. Same object graph as Android and iOS, assembled by the same [initKoin].
 */
fun main() {
    Napier.base(DebugAntilog())

    val koin = initKoin().koin

    val notificationPreferences: NotificationPreferencesInteractor = koin.get()
    val lectureMonitorScheduler: DesktopLectureMonitorScheduler = koin.get()
    val appScope: CoroutineScope = koin.get()
    val appStore: AppStore = koin.get()

    // A click on a change notification in the tray opens the change history. The request is held
    // by the app store, so App() acts on it as soon as the logged-in graph exists.
    koin.get<DesktopNotificationDispatcher>().onChangeNotificationClicked = {
        appStore.dispatch(AppIntent.ChangeHistoryRequested)
    }

    // Background monitoring runs only while both toggles are on.
    appScope.launch {
        combine(
            notificationPreferences.notificationsEnabled,
            notificationPreferences.lectureAlertsEnabled
        ) { notificationsEnabled, lectureAlertsEnabled ->
            notificationsEnabled && lectureAlertsEnabled
        }.collect { shouldSchedule ->
            if (shouldSchedule) {
                Napier.d("Notifications enabled, scheduling lecture monitoring", tag = TAG)
                lectureMonitorScheduler.schedule()
            } else {
                Napier.d("Notifications disabled, cancelling lecture monitoring", tag = TAG)
                lectureMonitorScheduler.cancel()
            }
        }
    }

    application {
        Window(
            onCloseRequest = {
                lectureMonitorScheduler.cancel()
                GlobalContext.stopKoin()
                exitApplication()
            },
            title = "Horb Studenten App",
        ) {
            val appState by appStore.state.collectAsState()
            LaunchedEffect(appState.changeHistoryRequested) {
                if (appState.changeHistoryRequested) {
                    if (window.extendedState and Frame.ICONIFIED != 0) window.extendedState = Frame.NORMAL
                    window.toFront()
                    window.requestFocus()
                }
            }
            App()
        }
    }
}
