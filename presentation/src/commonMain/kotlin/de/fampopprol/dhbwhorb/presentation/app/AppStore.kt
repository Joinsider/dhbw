/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.presentation.app

import de.fampopprol.dhbwhorb.core.error.Outcome
import de.fampopprol.dhbwhorb.domain.repository.SessionRepository
import de.fampopprol.dhbwhorb.domain.usecase.Logout
import de.fampopprol.dhbwhorb.domain.usecase.PurgeExpiredDocuments
import de.fampopprol.dhbwhorb.presentation.store.BaseStore
import de.fampopprol.dhbwhorb.presentation.store.EffectScope
import de.fampopprol.dhbwhorb.presentation.store.SessionScopedStore
import io.github.aakira.napier.Napier
import de.fampopprol.dhbwhorb.domain.repository.ServiceStatusRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

private const val TAG = "AppStore"

/**
 * Who is logged in.
 *
 * Replaces the half a dozen `remember { mutableStateOf(...) }` in the root composable, where the
 * session was read once during composition and again in a `LaunchedEffect` that could disagree
 * with it. Navigation moved to the graph's back stack in P5.
 */
class AppStore(
    private val sessionRepository: SessionRepository,
    private val logout: Logout,
    private val purgeExpiredDocuments: PurgeExpiredDocuments,
    scope: CoroutineScope,
    /**
     * The stores holding account data, resolved when a logout happens.
     *
     * A lambda rather than the list itself: these stores and this one are all singletons in the
     * same graph, and asking for them while this one is being built is a cycle.
     */
    private val sessionScopedStores: () -> List<SessionScopedStore> = { emptyList() },
    /**
     * How long to wait before asking again while the credential store is locked. Desktop has no
     * unlock notification, so the store polls; iOS re-dispatches [AppIntent.Started] on unlock.
     */
    private val lockedRetryDelay: Duration = 30.seconds,
    /** Where the maintenance banner comes from. Optional so tests without it need no fake. */
    private val serviceStatusRepository: ServiceStatusRepository? = null,
    /**
     * How often the maintenance flag is asked while the app runs; null asks once. The flag keeps
     * its own time to live, so a refresh inside it costs no request — it only lets an announced
     * window start and end on screen.
     */
    private val serviceStatusRefreshInterval: Duration? = null
) : BaseStore<AppState, AppIntent, AppMsg, AppEffect>(
    initialState = AppState(),
    scope = scope
) {

    init {
        dispatch(AppIntent.WatchAutoLogin)
        dispatch(AppIntent.WatchServiceStatus)
    }

    override fun dedupeKey(intent: AppIntent): Any? = when (intent) {
        AppIntent.LogoutRequested -> "logout"
        AppIntent.Started, AppIntent.LoggedIn -> "session"
        AppIntent.WatchAutoLogin -> "watch-auto-login"
        AppIntent.WatchServiceStatus -> "watch-service-status"
        // Applied immediately, see below; they never reach a coroutine.
        AppIntent.ChangeHistoryRequested, AppIntent.ChangeHistoryShown -> null
    }

    /**
     * The notification tap and its acknowledgement are plain flag flips, reduced on the caller's
     * thread so the request is in the state by the time `dispatch` returns — Android's activity and
     * Swift's notification delegate read nothing back, but the UI that reacts must not miss it.
     */
    override fun immediate(intent: AppIntent): AppMsg? = when (intent) {
        AppIntent.ChangeHistoryRequested -> AppMsg.ChangeHistoryRequested
        AppIntent.ChangeHistoryShown -> AppMsg.ChangeHistoryShown
        else -> null
    }

    override fun reduce(state: AppState, msg: AppMsg): AppState = reduceApp(state, msg)

    override suspend fun EffectScope<AppMsg, AppEffect>.handle(intent: AppIntent, state: AppState) {
        when (intent) {
            AppIntent.Started, AppIntent.LoggedIn -> {
                // Housekeeping, not part of restoring the session: cached documents have a
                // deletion deadline, and app start is the one moment every user reaches.
                purgeExpiredDocuments()

                // Unreadable is not absent: keep the splash while the store is locked, asking
                // again a couple of times. If it is still locked after that, the login screen is
                // better than a splash that never ends; iOS recovers on its unlock notification.
                var msg = restoreMsg()
                var retries = 0
                while (msg == AppMsg.CredentialsLocked && retries < MAX_LOCKED_RETRIES) {
                    emit(msg)
                    Napier.d("Credential store locked; retry ${retries + 1} in $lockedRetryDelay", tag = TAG)
                    delay(lockedRetryDelay)
                    retries++
                    msg = restoreMsg()
                }
                emit(if (msg == AppMsg.CredentialsLocked) AppMsg.NoSession else msg)
            }

            AppIntent.WatchAutoLogin -> sessionRepository.autoLoginBlocked.collect { blocked ->
                if (!blocked) return@collect
                // The screens would otherwise keep showing what they loaded while the login
                // screen is up — and whoever logs in next need not be the same person.
                sessionScopedStores().forEach { it.reset() }
                emit(AppMsg.AutoLoginBlocked)
            }

            AppIntent.WatchServiceStatus -> {
                val repository = serviceStatusRepository ?: return
                coroutineScope {
                    launch {
                        while (true) {
                            repository.refresh()
                            delay(serviceStatusRefreshInterval ?: break)
                        }
                    }
                    repository.status.collect { emit(AppMsg.ServiceStatusChanged(it)) }
                }
            }

            // Handled by immediate().
            AppIntent.ChangeHistoryRequested, AppIntent.ChangeHistoryShown -> Unit

            AppIntent.LogoutRequested -> {
                val result = logout()

                // The screens are singletons and would otherwise still be holding the previous
                // user's grades and timetable when the next one logs in — visible until the first
                // fetch replaces them.
                sessionScopedStores().forEach { it.reset() }

                // The session is gone either way, so the UI leaves regardless; a cache that could
                // not be wiped is worth telling the user about, not worth blocking on.
                emit(AppMsg.LoggedOut)
                if (result is Outcome.Err) send(AppEffect.CacheNotCleared)
            }
        }
    }

    /** What the store says about the session right now; the one place the three checks are ordered. */
    private fun restoreMsg(): AppMsg {
        val session = sessionRepository.currentSession()
        return when {
            session != null -> AppMsg.SessionRestored(session.userFullName, session.isDemo)
            sessionRepository.autoLoginBlocked.value -> AppMsg.AutoLoginBlocked
            sessionRepository.isCredentialStoreLocked() -> AppMsg.CredentialsLocked
            else -> AppMsg.NoSession
        }
    }

    private companion object {
        /** Re-checks after the first locked answer; three checks in all, roughly a minute. */
        const val MAX_LOCKED_RETRIES = 2
    }
}

/**
 * The root state after [msg].
 *
 * Top-level and therefore unable to reach a store, a repository or a scope: the reducer's purity
 * is structural rather than a promise. Its tests call it directly, with no coroutines involved.
 */
fun reduceApp(state: AppState, msg: AppMsg): AppState = when (msg) {
    is AppMsg.SessionRestored -> state.copy(
        isLoggedIn = true,
        isRestoring = false,
        userFullName = msg.userFullName,
        isDemo = msg.isDemo,
        reLoginRequired = false
    )

    AppMsg.NoSession -> state.copy(
        isLoggedIn = false,
        isRestoring = false,
        userFullName = null,
        isDemo = false
    )

    AppMsg.LoggedOut -> AppState(isRestoring = false, serviceStatus = state.serviceStatus)

    // A pending notification tap survives: after the user logs in again, the history still opens.
    // A deliberate logout (above) drops it — whoever logs in next did not tap anything.
    AppMsg.AutoLoginBlocked -> AppState(
        isRestoring = false,
        reLoginRequired = true,
        changeHistoryRequested = state.changeHistoryRequested,
        serviceStatus = state.serviceStatus
    )

    // The session could not be read, so it is not known yet: stay restoring, change nothing else.
    AppMsg.CredentialsLocked -> state.copy(isRestoring = true)

    AppMsg.ChangeHistoryRequested -> state.copy(changeHistoryRequested = true)
    AppMsg.ChangeHistoryShown -> state.copy(changeHistoryRequested = false)
    is AppMsg.ServiceStatusChanged -> state.copy(serviceStatus = msg.status)
}
