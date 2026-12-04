// SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
// SPDX-License-Identifier: AGPL-3.0-or-later

import SwiftUI
import Shared

/// Every timetable change the app has notified the user about, grouped by the day it was found.
///
/// Opened from the history button in the timetable's toolbar. Appearing marks everything as seen,
/// which clears the button's badge; the rows that were new keep their "New" tag until the sheet
/// closes, so it is still visible what the badge was counting. The same store and the same
/// intents drive the Compose screen on Android and Desktop.
struct TimetableChangesSheet: View {

    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    @State private var confirmsClear = false

    private var state: TimetableChangesState { model.timetableChanges.state }

    var body: some View {
        NavigationStack {
            content
                .navigationTitle("changes.title")
                .platformInlineTitle()
                .toolbar {
                    ToolbarItem(placement: .confirmationAction) {
                        Button("common.close") { dismiss() }
                            .keyboardShortcut(.defaultAction)
                            .accessibilityIdentifier("timetableChangesCloseButton")
                    }
                    if !state.changes.isEmpty {
                        ToolbarItem(placement: .destructiveAction) {
                            Button(role: .destructive) { confirmsClear = true } label: {
                                Label("changes.clear", systemImage: "trash")
                            }
                            .help(Text("changes.clear"))
                            .accessibilityIdentifier("timetableChangesClearButton")
                        }
                    }
                }
                .confirmationDialog("changes.clearTitle", isPresented: $confirmsClear, titleVisibility: .visible) {
                    Button("changes.clearConfirm", role: .destructive) {
                        model.timetableChanges.dispatch(TimetableChangesIntentClear())
                    }
                    Button("common.cancel", role: .cancel) {}
                } message: {
                    Text("changes.clearText")
                }
                #if os(macOS)
                .frame(width: 520)
                .frame(minHeight: 320, idealHeight: 600)
                #endif
        }
        .onAppear { model.timetableChanges.dispatch(TimetableChangesIntentOpened()) }
        .onDisappear { model.timetableChanges.dispatch(TimetableChangesIntentClosed()) }
        #if os(macOS)
        // Escape and a click next to the sheet close it, as on any macOS sheet.
        .onExitCommand { dismiss() }
        #endif
        .dismissOnOutsideClick { dismiss() }
        .accessibilityIdentifier("timetableChangesSheet")
    }

    @ViewBuilder
    private var content: some View {
        if !state.hasLoaded {
            // Nothing until the first read, so an existing history does not flash "no changes".
            Color.clear
        } else if state.changes.isEmpty {
            ContentUnavailableView {
                Label("changes.emptyTitle", systemImage: "clock.arrow.circlepath")
            } description: {
                Text("changes.emptyText")
            }
        } else {
            List {
                ForEach(state.days, id: \.date) { day in
                    Section {
                        ForEach(day.changes, id: \.id) { change in
                            TimetableChangeRow(change: change, isNew: state.isNew(change: change))
                        }
                    } header: {
                        HStack {
                            Text(verbatim: Self.dayTitle(day.date))
                            Spacer()
                            Text("changes.count \(day.changes.count)")
                                .textCase(nil)
                                .foregroundStyle(.secondary)
                        }
                    }
                }
            }
            #if os(iOS)
            .listStyle(.insetGrouped)
            #else
            .listStyle(.inset)
            #endif
            .accessibilityIdentifier("timetableChangesList")
        }
    }

    /// `Heute`, `Gestern`, or `Mittwoch, 3. Dezember`.
    private static func dayTitle(_ date: Kotlinx_datetimeLocalDate) -> String {
        let foundation = date.foundationDate
        let calendar = Calendar.current
        if calendar.isDateInToday(foundation) { return String(localized: "changes.today") }
        if calendar.isDateInYesterday(foundation) { return String(localized: "changes.yesterday") }
        return foundation.formatted(.dateTime.weekday(.wide).day().month(.wide))
    }
}

/// One change: an icon in the kind's colour, what happened, the course, and before → after.
private struct TimetableChangeRow: View {

    @Environment(\.accentChoice) private var accentChoice
    let change: TimetableChange
    let isNew: Bool

    var body: some View {
        HStack(alignment: .top, spacing: 12) {
            Image(systemName: look.symbol)
                .font(.system(size: 15, weight: .semibold))
                .foregroundStyle(look.tint)
                .frame(width: 34, height: 34)
                .background(look.tint.opacity(0.16), in: Circle())
                .accessibilityHidden(true)

            VStack(alignment: .leading, spacing: 3) {
                HStack(spacing: 6) {
                    Text(look.title)
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(look.tint)
                    if isNew {
                        Text("changes.new")
                            .font(.caption2.weight(.bold))
                            .padding(.horizontal, 6)
                            .padding(.vertical, 1)
                            .foregroundStyle(.white)
                            .background(accentChoice.accent, in: Capsule())
                    }
                    Spacer(minLength: 4)
                    Text(verbatim: detectedAt)
                        .font(.caption)
                        .foregroundStyle(.secondary)
                        .monospacedDigit()
                }

                Text(verbatim: change.courseName)
                    .font(.body.weight(.semibold))
                    .fixedSize(horizontal: false, vertical: true)

                details
                    .font(.callout)

                if isOver {
                    Text("changes.past")
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                }
            }
        }
        .padding(.vertical, 4)
        .opacity(isOver ? 0.6 : 1)
        .accessibilityElement(children: .combine)
    }

    @ViewBuilder
    private var details: some View {
        let slot = Self.slotText(start: change.startTime, end: change.endTime)
        switch change.kind {
        case .moved:
            beforeAfter(Self.slotText(start: change.previousStartTime, end: change.previousEndTime), slot)
        case .roomChanged:
            Text(verbatim: slot).foregroundStyle(.secondary)
            beforeAfter(
                orNone(change.previousLocation, fallback: "changes.noRoom"),
                orNone(change.location, fallback: "changes.noRoom")
            )
        case .lecturerChanged:
            Text(verbatim: slot).foregroundStyle(.secondary)
            beforeAfter(
                orNone(change.previousLecturers.joined(separator: ", "), fallback: "changes.noLecturer"),
                orNone(change.lecturers.joined(separator: ", "), fallback: "changes.noLecturer")
            )
        case .becameExam:
            Text(verbatim: slot).foregroundStyle(.secondary)
            Text("changes.becameExamText")
        case .noLongerExam:
            Text(verbatim: slot).foregroundStyle(.secondary)
            Text("changes.noLongerExamText")
        case .cancelled:
            Text(verbatim: slot).strikethrough().foregroundStyle(.secondary)
            if let room = change.location, !room.isEmpty {
                Text(verbatim: room).foregroundStyle(.secondary)
            }
        default: // .added
            Text(verbatim: slot)
            if let room = change.location, !room.isEmpty {
                Text(verbatim: room).foregroundStyle(.secondary)
            }
        }
    }

    /// `~~before~~ → after`, as one text so a long pair wraps like a sentence.
    private func beforeAfter(_ before: String, _ after: String) -> Text {
        var old = AttributedString(before)
        old.strikethroughStyle = .single
        old.foregroundColor = .secondary
        var arrow = AttributedString("  →  ")
        arrow.foregroundColor = .secondary
        var new = AttributedString(after)
        new.font = .callout.weight(.semibold)
        return Text(old + arrow + new)
    }

    private func orNone(_ value: String?, fallback: String.LocalizationValue) -> String {
        guard let value, !value.trimmingCharacters(in: .whitespaces).isEmpty else {
            return String(localized: fallback)
        }
        return value
    }

    private var isOver: Bool {
        (change.endTime ?? change.startTime).foundationDate < Date()
    }

    private var detectedAt: String {
        Date(timeIntervalSince1970: TimeInterval(change.detectedAtEpochMillis) / 1000)
            .formatted(date: .omitted, time: .shortened)
    }

    /// `Mon, 13 Oct · 10:00 – 11:30`, without the end when it is not known.
    private static func slotText(start: Kotlinx_datetimeLocalDateTime?, end: Kotlinx_datetimeLocalDateTime?) -> String {
        guard let start else { return String(localized: "changes.unknown") }
        var text = "\(start.dayHeaderText) · \(start.timeText)"
        if let end, end.date == start.date {
            text += "–\(end.timeText)"
        }
        return text
    }

    private struct Look {
        let symbol: String
        let title: LocalizedStringKey
        let tint: Color
    }

    private var look: Look {
        switch change.kind {
        case .cancelled: Look(symbol: "calendar.badge.minus", title: "changes.kind.cancelled", tint: .red)
        case .moved: Look(symbol: "clock.arrow.2.circlepath", title: "changes.kind.moved", tint: .orange)
        case .roomChanged: Look(symbol: "door.left.hand.open", title: "changes.kind.room", tint: .blue)
        case .lecturerChanged: Look(symbol: "person.fill", title: "changes.kind.lecturer", tint: .indigo)
        case .becameExam: Look(symbol: "pencil.and.list.clipboard", title: "changes.kind.becameExam", tint: .pink)
        case .noLongerExam: Look(symbol: "graduationcap", title: "changes.kind.noLongerExam", tint: .teal)
        default: Look(symbol: "calendar.badge.plus", title: "changes.kind.added", tint: .green)
        }
    }
}
