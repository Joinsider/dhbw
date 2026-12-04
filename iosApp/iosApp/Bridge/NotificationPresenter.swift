// SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
// SPDX-License-Identifier: AGPL-3.0-or-later

import Shared
import UserNotifications
#if os(macOS)
import AppKit
#endif

/// Lets lecture notifications show while the app is in front, and opens the change history when
/// a change notification is tapped.
///
/// UserNotifications hides a notification for the app that is currently active unless its delegate
/// asks for it in `willPresent`. Without this, the hourly check on iOS and macOS can post a change
/// and nothing appears while the window is open, which is the usual state on a Mac. The delegate
/// is held weakly by the system, so the owner keeps a strong reference (see `iOSApp`).
///
/// A tap is recognised by the notification's category, which only the change dispatchers set
/// (`NotificationTap` in Kotlin); a tapped reminder just opens the app. The request goes to the app
/// store rather than to a view, because on a cold start no view exists yet and the user may still
/// have to log in: `MainTabView` and `TimetableScreen` act on it once they are on screen.
final class NotificationPresenter: NSObject, UNUserNotificationCenterDelegate {

    func userNotificationCenter(
        _ center: UNUserNotificationCenter,
        willPresent notification: UNNotification,
        withCompletionHandler completionHandler: @escaping (UNNotificationPresentationOptions) -> Void
    ) {
        completionHandler([.banner, .sound, .list])
    }

    func userNotificationCenter(
        _ center: UNUserNotificationCenter,
        didReceive response: UNNotificationResponse,
        withCompletionHandler completionHandler: @escaping () -> Void
    ) {
        let category = response.notification.request.content.categoryIdentifier
        let opensHistory = response.actionIdentifier == UNNotificationDefaultActionIdentifier
            && NotificationTap.shared.opensChangeHistory(categoryIdentifier: category)
        guard opensHistory else {
            completionHandler()
            return
        }
        DispatchQueue.main.async {
            SharedApp.shared.start().app.dispatch(intent: AppIntentChangeHistoryRequested())
            #if os(macOS)
            // In background mode no window may be open; the menu bar label opens it. Without
            // background mode there is no one to open it, and the request waits for the window.
            if !NSApp.windows.contains(where: { $0.isUserWindow && $0.isVisible }) {
                NotificationCenter.default.post(name: MacWindow.openRequest, object: nil)
            }
            #endif
            completionHandler()
        }
    }
}