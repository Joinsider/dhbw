/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.presentation.app

import de.fampopprol.dhbwhorb.core.error.AppError
import de.fampopprol.dhbwhorb.core.error.Outcome
import de.fampopprol.dhbwhorb.domain.model.ServiceStatus
import de.fampopprol.dhbwhorb.domain.model.Session
import de.fampopprol.dhbwhorb.domain.usecase.Logout
import de.fampopprol.dhbwhorb.domain.usecase.PurgeExpiredDocuments
import de.fampopprol.dhbwhorb.presentation.TestScopes
import de.fampopprol.dhbwhorb.presentation.collectEffects
import de.fampopprol.dhbwhorb.presentation.store.SessionScopedStore
import de.fampopprol.dhbwhorb.testutil.fakes.FakeAuthRepository
import de.fampopprol.dhbwhorb.testutil.fakes.FakeDocumentRepository
import de.fampopprol.dhbwhorb.testutil.fakes.FakeSessionRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

class AppStoreTest {

    private fun store(
        session: FakeSessionRepository,
        auth: FakeAuthRepository = FakeAuthRepository(),
        documents: FakeDocumentRepository = FakeDocumentRepository(),
        sessionScopedStores: () -> List<SessionScopedStore> = { emptyList() },
        scope: CoroutineScope = TestScopes.immediate(),
        lockedRetryDelay: Duration = 30.seconds
    ) = AppStore(
        sessionRepository = session,
        logout = Logout(auth),
        purgeExpiredDocuments = PurgeExpiredDocuments(documents),
        scope = scope,
        sessionScopedStores = sessionScopedStores,
        lockedRetryDelay = lockedRetryDelay
    )

    /** A store scope on the test's own clock, so the locked-retry delays can be advanced. */
    private fun TestScope.onTestClock(): CoroutineScope =
        CoroutineScope(UnconfinedTestDispatcher(testScheduler) + Job())

    @Test
    fun beforeTheSessionIsChecked_theRootIsRestoring() {
        // The first frame must not guess. Guessing is what sent users with an expired session to
        // the timetable and then bounced them back.
        assertTrue(AppState().isRestoring)
        assertFalse(AppState().isLoggedIn)
    }

    @Test
    fun aStoredSession_opensTheTimetable() = runTest {
        val store = store(FakeSessionRepository(session = Session(userFullName = "Max Mustermann")))

        store.dispatch(AppIntent.Started)

        val state = store.state.value
        assertTrue(state.isLoggedIn)
        assertFalse(state.isRestoring)
        assertEquals("Max Mustermann", state.userFullName)
        store.close()
    }

    @Test
    fun noStoredSession_opensTheLogin() = runTest {
        val store = store(FakeSessionRepository(session = null))

        store.dispatch(AppIntent.Started)

        val state = store.state.value
        assertFalse(state.isLoggedIn)
        assertFalse(state.isRestoring)
        store.close()
    }

    @Test
    fun noSessionWhileTheCredentialStoreIsLocked_keepsTheRootRestoring() = runTest {
        // A locked device is not a logged-out user: the login screen must wait for the unlock.
        val sessions = FakeSessionRepository(session = null).apply { credentialStoreLocked = true }
        val store = store(sessions)

        store.dispatch(AppIntent.Started)

        val state = store.state.value
        assertTrue(state.isRestoring, "the root keeps showing the splash until the store is readable")
        assertFalse(state.isLoggedIn)
        assertFalse(state.reLoginRequired)
        store.close()
    }

    @Test
    fun aLockedStoreThatOpensDuringTheRetry_restoresTheSession() = runTest {
        // Desktop has no unlock notification, so the store asks again after a delay.
        val sessions = FakeSessionRepository(session = null).apply { credentialStoreLocked = true }
        val store = store(sessions, scope = onTestClock())

        store.dispatch(AppIntent.Started)
        assertTrue(store.state.value.isRestoring)

        sessions.credentialStoreLocked = false
        sessions.session = Session("Max Mustermann")
        advanceTimeBy(29.seconds)
        assertTrue(store.state.value.isRestoring, "the first retry is not due yet")

        advanceUntilIdle()
        val state = store.state.value
        assertTrue(state.isLoggedIn)
        assertFalse(state.isRestoring)
        assertEquals("Max Mustermann", state.userFullName)
        store.close()
    }

    @Test
    fun aLockedStoreThatStaysLocked_givesUpAfterTheRetriesAndOpensTheLogin() = runTest {
        // A splash that never ends is worse than the login screen; two retries, then NoSession.
        val sessions = FakeSessionRepository(session = null).apply { credentialStoreLocked = true }
        val store = store(sessions, scope = onTestClock())

        store.dispatch(AppIntent.Started)
        advanceTimeBy(59.seconds)
        assertTrue(store.state.value.isRestoring, "the second retry is not due yet")

        advanceUntilIdle()
        val state = store.state.value
        assertFalse(state.isLoggedIn)
        assertFalse(state.isRestoring)
        assertFalse(state.reLoginRequired)
        store.close()
    }

    @Test
    fun credentialsLockedMsg_changesNothingButTheRestoringFlag() {
        val before = AppState(isRestoring = false, userFullName = "Max", isDemo = true)

        val after = reduceApp(before, AppMsg.CredentialsLocked)

        assertEquals(before.copy(isRestoring = true), after)
    }

    @Test
    fun aDemoSession_isMarkedAsOne() = runTest {
        val store = store(
            FakeSessionRepository(session = Session(userFullName = null, isDemo = true))
        )

        store.dispatch(AppIntent.Started)

        assertTrue(store.state.value.isDemo)
        store.close()
    }

    @Test
    fun loggingOut_returnsToTheLoginAndForgetsTheUser() = runTest {
        val auth = FakeAuthRepository()
        val store = store(FakeSessionRepository(session = Session("Max Mustermann")), auth)

        store.dispatch(AppIntent.Started)
        store.dispatch(AppIntent.LogoutRequested)

        val state = store.state.value
        assertEquals(1, auth.logoutCount)
        assertFalse(state.isLoggedIn)
        assertNull(state.userFullName)
        assertFalse(state.isRestoring, "Logging out is not a restore")
        store.close()
    }

    @Test
    fun loggingOut_emptiesTheScreensThatHoldTheAccountsData() = runTest {
        // The stores are singletons: without this the next person to log in on this device sees
        // the previous one's grades until the first fetch comes back.
        var resets = 0
        val screens = List(3) { SessionScopedStore { resets++ } }
        val store = store(
            FakeSessionRepository(session = Session("Max Mustermann")),
            sessionScopedStores = { screens }
        )

        store.dispatch(AppIntent.LogoutRequested)

        assertEquals(3, resets)
        store.close()
    }

    @Test
    fun aLogoutThatCouldNotClearTheCache_stillLogsOutButSaysSo() = runTest {
        val auth = FakeAuthRepository(
            logoutResult = Outcome.Err(AppError.Storage("clearing cached data on logout"))
        )
        val store = store(FakeSessionRepository(session = Session("Max Mustermann")), auth)
        val effects = mutableListOf<AppEffect>()
        val collector = collectEffects(store) { effects += it }

        store.dispatch(AppIntent.LogoutRequested)

        assertFalse(store.state.value.isLoggedIn, "The session is gone either way")
        assertEquals(listOf<AppEffect>(AppEffect.CacheNotCleared), effects)
        collector.cancel()
        store.close()
    }

    @Test
    fun theStoreDoesNotTrackAScreen() {
        // Since P5 the navigation graph's back stack is the only answer to "where am I". A second
        // one here could disagree with it, which is why AppState no longer has a screen at all.
        val restored = reduceApp(AppState(), AppMsg.SessionRestored("Max", isDemo = false))

        assertTrue(restored.isLoggedIn)
        assertEquals("Max", restored.userFullName)
    }

    @Test
    fun startingTheApp_deletesDocumentsPastTheirDeadline() = runTest {
        // The cache has a four-week limit. Enforcing it only when the documents screen opens
        // would leave the files of someone who never opens it again on the device forever.
        val documents = FakeDocumentRepository()
        val store = store(FakeSessionRepository(session = null), documents = documents)

        store.dispatch(AppIntent.Started)

        assertEquals(1, documents.purges)
        store.close()
    }

    @Test
    fun aBlockedAutoLogin_opensTheLoginAndSaysWhy() = runTest {
        val sessions = FakeSessionRepository(session = null).apply { isAutoLoginBlocked = true }
        val store = store(sessions)

        store.dispatch(AppIntent.Started)

        val state = store.state.value
        assertFalse(state.isLoggedIn)
        assertFalse(state.isRestoring)
        assertTrue(state.reLoginRequired)
        store.close()
    }

    @Test
    fun aBackgroundCheckClosingTheGuard_leavesTheRunningAppForTheLogin() = runTest {
        // Only a cold start used to look at the session; a guard closed by the hourly check while
        // the app stays in memory would leave the user in tabs that can only show errors.
        var resets = 0
        val sessions = FakeSessionRepository(session = Session("Max Mustermann"))
        val store = store(sessions, sessionScopedStores = { listOf(SessionScopedStore { resets++ }) })
        store.dispatch(AppIntent.Started)
        assertTrue(store.state.value.isLoggedIn)

        sessions.session = null
        sessions.isAutoLoginBlocked = true

        val state = store.state.value
        assertFalse(state.isLoggedIn)
        assertTrue(state.reLoginRequired)
        assertEquals(1, resets, "the screens drop what they hold while the login is up")
        store.close()
    }

    @Test
    fun loggingInAgain_clearsTheNotice() {
        val blocked = reduceApp(AppState(), AppMsg.AutoLoginBlocked)
        val restored = reduceApp(blocked, AppMsg.SessionRestored("Max", isDemo = false))

        assertTrue(blocked.reLoginRequired)
        assertFalse(restored.reLoginRequired)
    }

    @Test
    fun aTappedChangeNotification_isHeldUntilTheScreenShowsTheHistory() {
        // Synchronous on purpose: Android dispatches it from onCreate and the UI reads it on the
        // same frame, so it must not wait for a coroutine.
        val store = store(FakeSessionRepository(session = null), scope = TestScopes.immediate())

        store.dispatch(AppIntent.ChangeHistoryRequested)
        assertTrue(store.state.value.changeHistoryRequested)

        store.dispatch(AppIntent.ChangeHistoryShown)
        assertFalse(store.state.value.changeHistoryRequested)
        store.close()
    }

    @Test
    fun aTapDuringRestore_survivesTheRestore() = runTest {
        // A cold start from the notification: the tap arrives before the session is read.
        val store = store(FakeSessionRepository(session = Session("Max Mustermann")))

        store.dispatch(AppIntent.ChangeHistoryRequested)
        store.dispatch(AppIntent.Started)

        assertTrue(store.state.value.isLoggedIn)
        assertTrue(store.state.value.changeHistoryRequested)
        store.close()
    }

    @Test
    fun aTapWhileTheLoginIsNeeded_waitsForTheLogin() {
        val requested = reduceApp(AppState(), AppMsg.ChangeHistoryRequested)

        val noSession = reduceApp(requested, AppMsg.NoSession)
        val blocked = reduceApp(requested, AppMsg.AutoLoginBlocked)
        val loggedInAgain = reduceApp(blocked, AppMsg.SessionRestored("Max", isDemo = false))

        assertTrue(noSession.changeHistoryRequested)
        assertTrue(blocked.changeHistoryRequested)
        assertTrue(loggedInAgain.changeHistoryRequested)
    }

    @Test
    fun loggingOut_dropsAPendingTap() {
        // Whoever logs in next did not tap anything.
        val requested = reduceApp(AppState(isLoggedIn = true), AppMsg.ChangeHistoryRequested)

        assertFalse(reduceApp(requested, AppMsg.LoggedOut).changeHistoryRequested)
    }

    @Test
    fun loggedInIntent_restoresSessionIntoState() = runTest {
        val sessions = FakeSessionRepository(session = null)
        val store = store(sessions)
        store.dispatch(AppIntent.Started)
        assertFalse(store.state.value.isLoggedIn)

        sessions.session = Session(userFullName = "Erika Musterfrau")
        store.dispatch(AppIntent.LoggedIn)

        val state = store.state.value
        assertTrue(state.isLoggedIn)
        assertFalse(state.isRestoring)
        assertEquals("Erika Musterfrau", state.userFullName)
        store.close()
    }

    private val maintenance = ServiceStatus.Maintenance(untilEpochMillis = null, message = "Wartung", detected = false)

    @Test
    fun aServiceStatusChange_isKeptInTheState() {
        val changed = reduceApp(AppState(), AppMsg.ServiceStatusChanged(maintenance))

        assertEquals(maintenance, changed.serviceStatus)
    }

    @Test
    fun restoringOrLosingTheSession_keepsTheServiceStatus() {
        val before = AppState(isRestoring = true, serviceStatus = maintenance)

        assertEquals(maintenance, reduceApp(before, AppMsg.SessionRestored("Max", isDemo = false)).serviceStatus)
        assertEquals(maintenance, reduceApp(before, AppMsg.NoSession).serviceStatus)
    }

    @Test
    fun loggingOut_keepsTheServiceStatus() {
        // Maintenance is about Dualis, not about the account: the banner stays on the login screen.
        val before = AppState(isLoggedIn = true, serviceStatus = maintenance)

        assertEquals(maintenance, reduceApp(before, AppMsg.LoggedOut).serviceStatus)
    }

    @Test
    fun aBlockedAutoLogin_keepsTheServiceStatus() {
        val before = AppState(isLoggedIn = true, serviceStatus = maintenance)

        assertEquals(maintenance, reduceApp(before, AppMsg.AutoLoginBlocked).serviceStatus)
    }
}
