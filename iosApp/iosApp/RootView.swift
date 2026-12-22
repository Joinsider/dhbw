// SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
// SPDX-License-Identifier: AGPL-3.0-or-later

import SwiftUI
#if os(iOS)
import UIKit
#else
import AppKit
#endif
import WidgetKit
import Shared

/// The six stores, boxed once for the whole app.
///
/// They are singletons in Koin — a tab switch must not reload anything, which is what P4 fixed —
/// so their boxes are held here rather than in the screens that read them.
@MainActor
@Observable
final class AppModel {

    let app: StoreBox<AppStoreBridge>
    let auth: StoreBox<AuthStoreBridge>
    let timetable: StoreBox<TimetableStoreBridge>
    let grades: StoreBox<GradesStoreBridge>
    let documents: StoreBox<DocumentsStoreBridge>
    let mensa: StoreBox<MensaStoreBridge>
    let settings: StoreBox<SettingsStoreBridge>
    let timetableChanges: StoreBox<TimetableChangesStoreBridge>

    init() {
        let shared = SharedApp.shared.start()
        app = StoreBox(shared.app)
        auth = StoreBox(shared.auth)
        timetable = StoreBox(shared.timetable)
        grades = StoreBox(shared.grades)
        documents = StoreBox(shared.documents)
        mensa = StoreBox(shared.mensa)
        settings = StoreBox(shared.settings)
        timetableChanges = StoreBox(shared.timetableChanges)

        // The login screen finishes by telling the app store, not by navigating itself: the root
        // decides what is on screen, from one flag, the way `DhbwNavHost` does on the other two
        // platforms.
        auth.onEffect { [app] effect in
            if effect is AuthEffectLoggedIn {
                app.dispatch(AppIntentLoggedIn())
            }
        }

        app.dispatch(AppIntentStarted())

#if os(iOS)
        // A launch while the device is locked (prewarming, background check) finds the credential
        // store unreadable, and the app store then waits instead of showing the login screen. The
        // first unlock is when it becomes readable: check the session again then.
        protectedDataObserver = NotificationCenter.default.addObserver(
            forName: UIApplication.protectedDataDidBecomeAvailableNotification,
            object: nil,
            queue: .main
        ) { [app] _ in
            app.dispatch(AppIntentStarted())
        }
#endif

        // The change history follows its table for the life of the app: the timetable's badge
        // counts what is unseen, and a background check that finds something updates it live.
        timetableChanges.dispatch(TimetableChangesIntentWatch())

        settings.dispatch(SettingsIntentLoad())
        // Keeps `lastLectureCheck` current while the app runs, so Settings and the menu bar show a
        // background run as it finishes. One watch per store; the store drops a second one.
        settings.dispatch(SettingsIntentWatchLastLectureCheck())

#if os(macOS)
        // A background launch has no timetable screen to ask for the current week, and the menu bar
        // item shows the next lecture from exactly that store. Asked here, once, at launch.
        if BackgroundMode.shared.isEnabled {
            timetable.dispatch(TimetableIntentWeekFocused(offset: 0))
        }
#endif

        // The widget extension reads the same database out of the App Group container, but it is
        // a separate process: only the app can tell WidgetKit that a fetch has landed.
        handles.append(shared.observeTimetableChanges {
            WidgetCenter.shared.reloadAllTimelines()
        })

        // Background monitoring follows both switches, the way `MainActivity` does on Android —
        // a change to either re-evaluates the schedule. The state flow replays its current value,
        // so a launch with both already on schedules straight away.
        let monitor = shared.lectureMonitor
        var scheduled: Bool?
        handles.append(shared.settings.observeState { state in
            let wanted = state.notificationsEnabled
                && (state.lectureAlertsEnabled || state.reminderLeadMinutes > 0)
            guard wanted != scheduled else { return }
            scheduled = wanted
            if wanted { monitor.schedule() } else { monitor.cancel() }
        })

        // The widget is another process and cannot read this app's preferences, so the accent is
        // mirrored into the App Group, the one store both can see. The timelines are reloaded only
        // when the value actually changes, not on every state update.
#if os(iOS)
        var mirroredAccent: String?
        handles.append(shared.settings.observeState { state in
            guard state.accentChoice != mirroredAccent else { return }
            mirroredAccent = state.accentChoice
            UserDefaults(suiteName: WidgetAccentStore.suiteName)?.set(state.accentChoice, forKey: WidgetAccentStore.key)
            WidgetCenter.shared.reloadAllTimelines()
        })
#endif

        // The reminders iOS holds are wall-clock notification requests, and nothing refreshes them
        // on its own: a reinstall or an app update clears them, and the timetable moves underneath
        // them. Replanning at launch is what MainActivity does on Android.
        shared.rescheduleReminders {}
    }

    /// Observations that live as long as the app does. Nothing cancels them; the process ending
    /// is what stops them, which is the honest lifetime for "while the app runs".
    private var handles: [ObservationHandle] = []

#if os(iOS)
    /// The unlock observer. Kept here because NotificationCenter removes nothing on its own, and
    /// the process ending is what stops it, as with `handles`.
    private var protectedDataObserver: NSObjectProtocol?
#endif
}

struct RootView: View {

    @Environment(AppModel.self) private var model

    var body: some View {
        Group {
            if model.app.state.isRestoring {
                // Nothing is known yet about the stored session. Guessing here is what showed the
                // login screen to people who were still logged in.
                ProgressView()
                    .controlSize(.large)
                    .accessibilityLabel(Text("common.loading"))
            } else if model.app.state.isLoggedIn {
                withMaintenanceNotice { MainTabView() }
            } else {
                withMaintenanceNotice { LoginScreen() }
            }
        }
        // One accent for the whole app, chosen in Settings — see Design/Theme.swift and ADR-0002.
        // `.tint` reaches the controls; the environment reaches the views that paint with it.
        .tint(accent.accent)
        .environment(\.accentChoice, accent)
        .appColorScheme(colorScheme)
        .animation(.default, value: model.app.state.isLoggedIn)
    }

    /// Shown on both sign-in and the tabs, but not while the session is still being restored:
    /// nothing is known about the account yet, and the notice would only flicker.
    ///
    /// Stacked above the content rather than attached with `.safeAreaInset`: the tabs' navigation
    /// bars do not honour an inset set outside their `NavigationStack`, so the banner was drawn
    /// over the large title and the toolbar.
    private func withMaintenanceNotice<Content: View>(@ViewBuilder _ content: () -> Content) -> some View {
        VStack(spacing: 0) {
            MaintenanceBanner(status: model.app.state.serviceStatus)
                .padding(.horizontal)
            content()
        }
    }

    private var accent: AccentChoice {
        AccentChoice(id: model.settings.state.accentChoice)
    }

    /// `nil` means "follow the system", which is what `ThemeMode.SYSTEM` asks for.
    private var colorScheme: ColorScheme? {
        let mode = model.settings.state.themeMode
        if mode == ThemeMode.light { return .light }
        if mode == ThemeMode.dark { return .dark }
        return nil
    }
}

/// The four tabs.
///
/// A `NavigationStack` per tab, not one around the `TabView`: each tab keeps its own history, so
/// leaving Grades open on a semester and coming back shows that semester again.
struct MainTabView: View {

    private enum Section: Hashable { case timetable, grades, documents, mensa, settings }

    @Environment(AppModel.self) private var model
    @State private var selection: Section = .timetable

    var body: some View {
        TabView(selection: $selection) {
            Tab("nav.timetable", systemImage: "calendar", value: .timetable) {
                NavigationStack { TimetableScreen() }
            }
            Tab("nav.grades", systemImage: "chart.bar.doc.horizontal", value: .grades) {
                NavigationStack { GradesScreen() }
            }
            Tab("nav.documents", systemImage: "doc.text", value: .documents) {
                NavigationStack { DocumentsScreen() }
            }
            Tab("nav.mensa", systemImage: "fork.knife", value: .mensa) {
                NavigationStack { MensaScreen() }
            }
            Tab("nav.settings", systemImage: "gearshape", value: .settings) {
                NavigationStack { SettingsScreen() }
            }
        }
        #if os(macOS)
        // On a Mac the four tabs become a sidebar, which is where the platform keeps its sections.
        // iPhone and iPad keep the tab bar.
        .tabViewStyle(.sidebarAdaptable)
        #endif
        // A tapped change notification: the history is a sheet of the timetable, so go there
        // first; `TimetableScreen` opens the sheet and clears the request.
        .onChange(of: model.app.state.changeHistoryRequested, initial: true) { _, requested in
            if requested { selection = .timetable }
        }
    }
}

// MARK: - Appearance

private extension View {

    /// Light, dark or the system's appearance, for every window of the app.
    ///
    /// iOS uses `preferredColorScheme`. On macOS that modifier sets the window's `NSAppearance`
    /// when it is given a scheme but does not reliably clear it when it gets `nil` again: after
    /// Dark → System on a light Mac, parts of the window (the sidebar, the timetable header and
    /// blocks) stayed dark until something happened to redraw them. `NSApp.appearance` is the
    /// app-wide setting, and `nil` there really means "follow the system" — for the main window,
    /// its sheets and the menu bar item alike.
    @ViewBuilder
    func appColorScheme(_ scheme: ColorScheme?) -> some View {
        #if os(macOS)
        onAppear { applyAppAppearance(scheme) }
            .onChange(of: scheme) { _, newValue in applyAppAppearance(newValue) }
        #else
        preferredColorScheme(scheme)
        #endif
    }
}

#if os(macOS)
@MainActor
private func applyAppAppearance(_ scheme: ColorScheme?) {
    switch scheme {
    case .light: NSApp.appearance = NSAppearance(named: .aqua)
    case .dark: NSApp.appearance = NSAppearance(named: .darkAqua)
    default: NSApp.appearance = nil
    }
}
#endif
