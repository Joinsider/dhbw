/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb

import androidx.compose.runtime.remember
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.runComposeUiTest
import de.fampopprol.dhbwhorb.presentation.app.AppIntent
import de.fampopprol.dhbwhorb.presentation.app.AppStore
import de.fampopprol.dhbwhorb.testutil.WithTestKoin
import de.fampopprol.dhbwhorb.ui.navigation.BottomNavItem
import de.fampopprol.dhbwhorb.ui.navigation.navItemTestTag
import org.koin.compose.koinInject
import kotlin.test.Test
import kotlin.test.assertFalse

/**
 * The one routing decision that is not navigation: login screen or app.
 *
 * The pages used to take an `isLoggedIn` flag and hide their own navigation bar when it was false
 * — four screens each deciding half of the same question. There is one place for it now, and a
 * page only ever renders inside the logged-in graph.
 */
@OptIn(ExperimentalTestApi::class)
class AppRoutingTest {

    @Test
    fun withoutASession_theLoginScreenIsShown() = runComposeUiTest {
        // The mock graph has empty secure storage, so no session can be restored.
        setContent { WithTestKoin(authenticated = false) { App() } }
        waitForIdle()

        onNodeWithTag("loginForm").assertIsDisplayed()
        onNodeWithTag(navItemTestTag(BottomNavItem.TIMETABLE)).assertDoesNotExist()
    }

    @Test
    fun withASession_theAppGraphIsShown() = runComposeUiTest {
        setContent { WithTestKoin(authenticated = true) { App() } }
        waitForIdle()

        onNodeWithTag(navItemTestTag(BottomNavItem.TIMETABLE)).assertIsDisplayed()
        onNodeWithTag("loginForm").assertDoesNotExist()
    }

    @Test
    fun aTappedChangeNotification_opensTheChangeHistory() = runComposeUiTest {
        lateinit var appStore: AppStore
        setContent { WithTestKoin(authenticated = true) { appStore = koinInject(); App() } }
        waitForIdle()

        appStore.dispatch(AppIntent.ChangeHistoryRequested)
        waitForIdle()

        onNodeWithTag("timetableChangesBack").assertIsDisplayed()
        assertFalse(appStore.state.value.changeHistoryRequested, "the request is consumed once shown")
    }

    @Test
    fun aTapThatStartedTheApp_opensTheHistoryOnceTheSessionIsRestored() = runComposeUiTest {
        // Android dispatches the tap from onCreate, before the first frame and before the restore.
        lateinit var appStore: AppStore
        setContent {
            WithTestKoin(authenticated = true) {
                appStore = koinInject()
                remember { appStore.dispatch(AppIntent.ChangeHistoryRequested) }
                App()
            }
        }
        waitForIdle()

        onNodeWithTag("timetableChangesBack").assertIsDisplayed()
        assertFalse(appStore.state.value.changeHistoryRequested)
    }
}
