// SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
// SPDX-License-Identifier: AGPL-3.0-or-later

import SwiftUI
import Shared

/// How a week is drawn.
///
/// Persisted, because it is a preference rather than a navigation state: whoever reads the week
/// as a grid wants it as a grid tomorrow too. `@AppStorage` and not the settings store — no other
/// platform has this choice, so putting it in `SettingsState` would export an iOS-only field to
/// Android and Desktop.
enum TimetableLayout: String {
    case grid
    case list

    var symbol: String { self == .grid ? "list.bullet" : "square.grid.3x3.topleft.filled" }
    var switchLabel: LocalizedStringKey { self == .grid ? "timetable.showList" : "timetable.showGrid" }
}

/// The weekly timetable.
///
/// One horizontally paged scroll view over week offsets, the way the Compose pager works, so the
/// store sees the same `WeekFocused` intents on both platforms and keeps loading exactly one week
/// ahead. The range is finite rather than the pager's fake-infinite 2001 pages: a `LazyHStack`
/// only builds the pages it shows, and two years in each direction is more than Dualis serves.
struct TimetableScreen: View {

    @Environment(AppModel.self) private var model
    @Environment(\.accentChoice) private var accentChoice
    @AppStorage("timetableLayout") private var layoutRaw = TimetableLayout.grid.rawValue
    @State private var focusedOffset = 0
    @State private var refreshError: String?
    @State private var showsChanges = false

    /// A year in each direction. `TabView` keeps a handful of pages alive around the current one,
    /// so the range costs nothing until it is scrolled through.
    private static let offsets = Array(-52...52)

    private var layout: TimetableLayout { TimetableLayout(rawValue: layoutRaw) ?? .grid }
    private var unseenChanges: Int { Int(model.timetableChanges.state.unseenCount) }
    private var state: TimetableState { model.timetable.state }
    private var week: WeekState { state.week(offset: Int32(focusedOffset)) }

    var body: some View {
        VStack(spacing: 0) {
            #if os(iOS)
            weekBar
            #endif
            pages
        }
        #if os(iOS)
        // One background behind the whole screen, running under the bars to every edge — a bar
        // material above and the bare window beside the side tab bar broke it into grey and white.
        // White for the grid, as in Apple's Calendar; grouped grey for the agenda, as on Grades.
        .background {
            (layout == .grid ? Color.platformBackground : Color.platformGroupedBackground)
                .ignoresSafeArea()
        }
        #endif
        .navigationTitle("timetable.title")
        #if os(iOS)
        // Large, like the other four tabs, but in one row with the toolbar buttons: `.large` would
        // put the buttons on a row of their own above the title, which on an iPhone leaves a gap
        // over the week bar.
        .toolbarTitleDisplayMode(.inlineLarge)
        #endif
        #if os(macOS)
        .navigationSubtitle(Text(verbatim: weekSubtitle))
        #endif
        .toolbar { toolbarContent }
        .onChange(of: focusedOffset) { _, new in
            model.timetable.dispatch(TimetableIntentWeekFocused(offset: Int32(new)))
        }
        .task {
            // The first page never "changes", so the store would otherwise never hear about it.
            model.timetable.dispatch(TimetableIntentWeekFocused(offset: Int32(focusedOffset)))
            model.timetable.onEffect { effect in
                if let failed = effect as? TimetableEffectRefreshFailed {
                    refreshError = failed.error.userMessage
                }
            }
        }
        .sheet(isPresented: lectureSheetBinding) {
            if let lecture = state.selectedLecture {
                LectureDetailsView(lecture: lecture)
                    #if os(macOS)
                    // The macOS sheet is as tall as its content; a medium detent would leave a gap.
                    .presentationSizing(.fitted)
                    #else
                    .presentationDetents([.medium, .large])
                    .presentationDragIndicator(.visible)
                    #endif
            }
        }
        .onChange(of: model.app.state.changeHistoryRequested, initial: true) { _, requested in
            guard requested else { return }
            showsChanges = true
            model.app.dispatch(AppIntentChangeHistoryShown())
        }
        .sheet(isPresented: $showsChanges) {
            TimetableChangesSheet()
                #if os(iOS)
                .presentationDetents([.large])
                .presentationDragIndicator(.visible)
                #endif
        }
        .alert(
            Text("common.error"),
            isPresented: Binding(get: { refreshError != nil }, set: { if !$0 { refreshError = nil } })
        ) {
            Button("common.ok", role: .cancel) { refreshError = nil }
        } message: {
            Text(refreshError ?? "")
        }
    }

    /// The week's range as the window subtitle, where macOS puts the detail the toolbar does not show.
    private var weekSubtitle: String {
        weekRangeText(start: week.start, end: week.end) ?? ""
    }

    /// Everything the toolbar offers. The layout switch is on both platforms; on macOS the week
    /// buttons live here as well, because there is no week bar to hold them.
    @ToolbarContentBuilder
    private var toolbarContent: some ToolbarContent {
        // The change history: everything the background check notified about. The badge counts
        // what arrived since the history was last opened.
        ToolbarItem(placement: .primaryAction) {
            Button { showsChanges = true } label: {
                Image(systemName: "clock.arrow.circlepath")
                    .overlay(alignment: .topTrailing) { changesBadge }
            }
            .help(Text("changes.open"))
            .accessibilityLabel(Text("changes.open"))
            .accessibilityValue(unseenChanges > 0 ? Text("changes.unseen \(unseenChanges)") : Text(verbatim: ""))
            .accessibilityIdentifier("timetableChangesButton")
        }

        ToolbarItem(placement: .primaryAction) {
            Button {
                layoutRaw = (layout == .grid ? TimetableLayout.list : .grid).rawValue
            } label: {
                Label(layout.switchLabel, systemImage: layout.symbol)
            }
            .accessibilityIdentifier("timetableLayoutButton")
        }

        #if os(macOS)
        // ⌘← and ⌘→ are the keyboard form of the swipe: both change `focusedOffset`, and the
        // `onChange` above sends the same `WeekFocused` intent the page swipe sends.
        ToolbarItemGroup(placement: .navigation) {
            Button { step(-1) } label: {
                Label("timetable.previousWeek", systemImage: "chevron.left")
            }
            .keyboardShortcut(.leftArrow, modifiers: .command)
            .help(Text("timetable.previousWeek"))
            .accessibilityIdentifier("timetablePreviousWeek")

            Button { withAnimation { focusedOffset = 0 } } label: {
                Label("timetable.today", systemImage: "calendar")
            }
            .disabled(focusedOffset == 0)
            .help(Text("timetable.today"))
            .accessibilityIdentifier("timetableTodayButton")

            Button { step(1) } label: {
                Label("timetable.nextWeek", systemImage: "chevron.right")
            }
            .keyboardShortcut(.rightArrow, modifiers: .command)
            .help(Text("timetable.nextWeek"))
            .accessibilityIdentifier("timetableNextWeek")

            // Refresh is the same intent the pull-to-refresh and the menu bar send, but for the week on
            // screen. `Refresh` always fetches, unlike `EnsureLoaded`, which answers from the cache.
            Button {
                model.timetable.dispatch(TimetableIntentRefresh(offset: Int32(focusedOffset)))
            } label: {
                Label("timetable.reload", systemImage: "arrow.clockwise")
            }
            .keyboardShortcut("r", modifiers: .command)
            .disabled(week.isLoading || week.isRefreshing)
            .help(Text("timetable.reload"))
            .accessibilityLabel(Text("timetable.reload"))
            .accessibilityIdentifier("timetableReloadButton")
        }
        #endif
    }

    /// The count of unseen changes on the history button. Drawn by hand: toolbar items take no
    /// `.badge`, which only list rows, tabs and menus show.
    @ViewBuilder
    private var changesBadge: some View {
        if unseenChanges > 0 {
            Text(verbatim: unseenChanges > 99 ? "99+" : "\(unseenChanges)")
                .font(.system(size: 10, weight: .bold))
                .monospacedDigit()
                .foregroundStyle(.white)
                .padding(.horizontal, 4)
                .frame(minWidth: 16, minHeight: 16)
                .background(Color.red, in: Capsule())
                .offset(x: 9, y: -8)
                .accessibilityHidden(true)
        }
    }

    #if os(iOS)
    /// Week range with a step button on either side.
    ///
    /// The buttons exist next to the swipe because a swipe is invisible: nothing on the screen
    /// said the week could be changed at all, and on the grid the horizontal gesture competes
    /// with the columns.
    private var weekBar: some View {
        HStack(spacing: 8) {
            Button { step(-1) } label: {
                Image(systemName: "chevron.left").font(.body.weight(.semibold))
                    .frame(width: 22, height: 22)
            }
            .buttonStyle(.glass)
            .buttonBorderShape(.circle)
            .accessibilityLabel(Text("timetable.previousWeek"))
            .accessibilityIdentifier("timetablePreviousWeek")

            Spacer(minLength: 0)

            VStack(spacing: 1) {
                Text(weekRangeText(start: week.start, end: week.end) ?? " ")
                    .font(.subheadline.weight(.semibold))
                    .monospacedDigit()
                if focusedOffset != 0 {
                    Button("timetable.today") { withAnimation { focusedOffset = 0 } }
                        .font(.caption2.weight(.semibold))
                        .buttonStyle(.plain)
                        .foregroundStyle(accentChoice.accent)
                        .accessibilityIdentifier("timetableTodayButton")
                } else {
                    Text("timetable.thisWeek")
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                }
            }

            Spacer(minLength: 0)

            Button { step(1) } label: {
                Image(systemName: "chevron.right").font(.body.weight(.semibold))
                    .frame(width: 22, height: 22)
            }
            .buttonStyle(.glass)
            .buttonBorderShape(.circle)
            .accessibilityLabel(Text("timetable.nextWeek"))
            .accessibilityIdentifier("timetableNextWeek")
        }
        .tint(accentChoice.accent)
        .padding(.horizontal, 16)
        .padding(.top, 4)
        .padding(.bottom, 10)
    }
    #endif

    /// A paging `TabView` rather than a `ScrollView` with `.scrollPosition`.
    ///
    /// The scroll-view version drifted: with the pages built lazily, every relayout — a week finishing
    /// its load, the sheet closing — could leave the scroll offset between two pages, and the
    /// binding then reported a week nobody had navigated to. A `TabView` selection is the page,
    /// not a position that has to be rounded back into one.
    @ViewBuilder
    private var pages: some View {
        #if os(iOS)
        // A page of the paging view gets no safe area of its own, so both layouts were cut off
        // above the home indicator. The pager therefore reaches the bottom edge, and the bottom
        // inset measured here goes back to the page, which keeps its last row clear of the home
        // indicator. Only the bottom: a pager that overlaps the side tab bar of a wide iPhone
        // shifts its pages sideways.
        GeometryReader { proxy in
            TabView(selection: $focusedOffset) {
                ForEach(Self.offsets, id: \.self) { offset in
                    WeekPage(
                        week: state.week(offset: Int32(offset)),
                        offset: offset,
                        layout: layout,
                        listInsets: proxy.safeAreaInsets
                    )
                    .tag(offset)
                }
            }
            .tabViewStyle(.page(indexDisplayMode: .never))
        }
        .ignoresSafeArea(.container, edges: .bottom)
        #else
        // A Mac has no page swipe, and a paging TabView there would be a row of tabs across the
        // top. One week at a time, changed by the toolbar and ⌘← / ⌘→.
        WeekPage(week: week, offset: focusedOffset, layout: layout)
        #endif
    }

    private func step(_ delta: Int) {
        let target = focusedOffset + delta
        guard Self.offsets.contains(target) else { return }
        withAnimation { focusedOffset = target }
    }

    private var lectureSheetBinding: Binding<Bool> {
        Binding(
            get: { state.selectedLecture != nil },
            set: { shown in
                if !shown { model.timetable.dispatch(TimetableIntentLectureDismissed()) }
            }
        )
    }
}

/// One week, in whichever layout is selected.
private struct WeekPage: View {

    @Environment(AppModel.self) private var model
    let week: WeekState
    let offset: Int
    let layout: TimetableLayout
    /// The safe area the paging view takes from its pages, handed back to both layouts (iOS only;
    /// only the bottom is used).
    var listInsets = EdgeInsets()

    var body: some View {
        Group {
            switch layout {
            case .grid:
                TimetableGrid(
                    week: week,
                    bottomInset: listInsets.bottom,
                    onLecture: { model.timetable.dispatch(TimetableIntentLectureOpened(lecture: $0)) },
                    onRefresh: { model.timetable.dispatch(TimetableIntentRefresh(offset: Int32(offset))) }
                )
            case .list:
                agenda
            }
        }
        .accessibilityIdentifier("timetableWeek\(offset)")
    }

    private var agenda: some View {
        List {
            if week.isLoading && week.lectures.isEmpty {
                HStack {
                    ProgressView()
                    Text("timetable.loadingWeek").foregroundStyle(.secondary)
                }
            } else if week.lectures.isEmpty {
                ContentUnavailableView(
                    "timetable.emptyTitle",
                    systemImage: "calendar.badge.exclamationmark",
                    description: Text("timetable.emptyDescription")
                )
            } else {
                ForEach(week.days, id: \.key) { day in
                    Section(day.title) {
                        ForEach(day.lectures, id: \.id) { lecture in
                            Button {
                                model.timetable.dispatch(TimetableIntentLectureOpened(lecture: lecture))
                            } label: {
                                LectureRow(lecture: lecture)
                            }
                            .buttonStyle(.plain)
                        }
                    }
                }
            }

            if let error = week.error {
                Section {
                    Text(error.userMessage)
                        .foregroundStyle(.red)
                        .accessibilityIdentifier("timetableError")
                }
            }
        }
        .platformGroupedList()
        #if os(iOS)
        .safeAreaPadding(.bottom, listInsets.bottom)
        // Explicit, because without a safe area the inset grouped list worked its side margins out
        // wrong beside the side tab bar of a wide iPhone: 20 points on the left, none on the right.
        .contentMargins(.horizontal, 20, for: .scrollContent)
        #endif
        .refreshable {
            model.timetable.dispatch(TimetableIntentRefresh(offset: Int32(offset)))
        }
    }
}

extension WeekState {

    /// Lectures grouped by calendar day, in order.
    ///
    /// Grouped here and not in the store: it is a presentation decision, and the grid below reads
    /// the same list a different way.
    var days: [(key: String, title: String, lectures: [Lecture])] {
        let grouped = Dictionary(grouping: lectures) { lecture in
            // Zero-padded, because the keys are sorted as text: unpadded, the 11th came before the 7th.
            String(format: "%04d-%02d-%02d", Int(lecture.start.year), Int(lecture.start.month.ordinal), Int(lecture.start.day))
        }
        return grouped.keys.sorted().compactMap { key in
            guard let dayLectures = grouped[key]?.sorted(by: { $0.start.compareTo(other: $1.start) < 0 }),
                  let first = dayLectures.first else { return nil }
            return (key: key, title: first.start.dayHeaderText, lectures: dayLectures)
        }
    }
}

struct LectureRow: View {

    @Environment(\.accentChoice) private var accentChoice
    let lecture: Lecture

    var body: some View {
        HStack(alignment: .top, spacing: 12) {
            VStack(alignment: .leading) {
                Text(lecture.start.timeText).font(.callout).monospacedDigit()
                Text(lecture.end.timeText).font(.caption).foregroundStyle(.secondary).monospacedDigit()
            }
            .frame(width: 56, alignment: .leading)

            RoundedRectangle(cornerRadius: 2)
                .fill(lecture.isTest ? accentChoice.examEdge : accentChoice.accent)
                .frame(width: 3)
                .accessibilityHidden(true)

            VStack(alignment: .leading, spacing: 2) {
                Text(lecture.displayName).font(.body)
                if !lecture.location.isEmpty {
                    Text(lecture.location).font(.caption).foregroundStyle(.secondary)
                }
                if !lecture.lecturers.isEmpty {
                    Text(lecture.lecturers.joined(separator: ", "))
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
            }

            Spacer()

            if lecture.isTest {
                Image(systemName: "exclamationmark.triangle.fill")
                    .foregroundStyle(accentChoice.examEdge)
                    .accessibilityLabel(Text("timetable.exam"))
            }
        }
        .contentShape(Rectangle())
        // One label per row, so VoiceOver reads a lecture as a sentence instead of six fragments.
        .accessibilityElement(children: .combine)
    }
}
