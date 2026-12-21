/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.presentation.app

import de.fampopprol.dhbwhorb.domain.model.ServiceStatus

/**
 * Who is logged in.
 *
 * No longer holds a screen: since P5 the navigation graph's back stack is the only answer to
 * "where am I", and having a second one here meant the two could disagree. What is left is the
 * one routing decision that is not navigation — login screen or app.
 *
 * [isRestoring] is what the root shows before the stored session has been checked. Without it the
 * first frame guesses, and it guessed wrong for anyone whose session had expired.
 *
 * [reLoginRequired] is why the login screen is showing when that is not obvious: Dualis rejected
 * the stored password often enough that the app stopped logging in by itself, and waits for the
 * user to type it again.
 *
 * [changeHistoryRequested] is a tap on a change notification that the UI has not acted on yet.
 * State rather than an effect on purpose: the tap can arrive while the session is still being
 * restored or the login screen is up, and it has to wait there until the timetable exists to open
 * the history from. The UI clears it with [AppIntent.ChangeHistoryShown].
 *
 * [serviceStatus] is whether Dualis is in maintenance or has a maintenance announced; the root
 * shows a banner for both, on the login screen as well as in the app. It is not account data and
 * survives logout.
 */
data class AppState(
    val isLoggedIn: Boolean = false,
    val isRestoring: Boolean = true,
    val userFullName: String? = null,
    val isDemo: Boolean = false,
    val reLoginRequired: Boolean = false,
    val changeHistoryRequested: Boolean = false,
    val serviceStatus: ServiceStatus = ServiceStatus.Available
)

sealed interface AppIntent {
    /** Check for a usable session. Dispatched once at start. */
    data object Started : AppIntent
    data object LoggedIn : AppIntent
    data object LogoutRequested : AppIntent

    /**
     * Follow the automatic-login guard for as long as the store lives. Dispatched by the store
     * itself on creation; a background check can close the guard while the app is open.
     */
    data object WatchAutoLogin : AppIntent

    /**
     * Follow the maintenance status for as long as the store lives, refreshing the flag
     * periodically. Dispatched by the store itself on creation.
     */
    data object WatchServiceStatus : AppIntent

    /** The user tapped a timetable-change notification: show the change history. */
    data object ChangeHistoryRequested : AppIntent

    /** The UI has opened the history for the pending request. */
    data object ChangeHistoryShown : AppIntent
}

sealed interface AppMsg {
    data class SessionRestored(val userFullName: String?, val isDemo: Boolean) : AppMsg
    data object NoSession : AppMsg
    data object LoggedOut : AppMsg

    /** The stored credentials were rejected too often; the user has to log in by hand. */
    data object AutoLoginBlocked : AppMsg

    /**
     * No session could be read because the credential store is locked. Not a logged-out state, so
     * the root keeps restoring instead of showing the login screen.
     */
    data object CredentialsLocked : AppMsg

    data object ChangeHistoryRequested : AppMsg
    data object ChangeHistoryShown : AppMsg
    data class ServiceStatusChanged(val status: ServiceStatus) : AppMsg
}

sealed interface AppEffect {
    /** Logout finished but the cached data could not be cleared. */
    data object CacheNotCleared : AppEffect
}
