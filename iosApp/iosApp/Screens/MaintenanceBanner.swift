// SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
// SPDX-License-Identifier: AGPL-3.0-or-later

import Foundation
import Shared
import SwiftUI

/// The notice shown above the login screen and the logged-in tabs while Dualis is in maintenance,
/// or while a maintenance is announced for later.
///
/// Nothing is shown for `ServiceStatusAvailable`. The server's `message` is printed verbatim — it
/// is plain text, never Markdown and never a link — and the app's own wording is used only when
/// the flag does not carry one.
struct MaintenanceBanner: View {

    let status: ServiceStatus

    var body: some View {
        if let maintenance = status as? ServiceStatusMaintenance {
            banner(
                symbol: "wrench.and.screwdriver",
                tint: .orange,
                title: Text("maintenance.title"),
                body: maintenanceBody(maintenance)
            )
        } else if let announced = status as? ServiceStatusAnnounced {
            banner(
                symbol: "calendar.badge.exclamationmark",
                tint: .blue,
                title: Text("maintenance.announced.title"),
                body: announcedBody(announced)
            )
        }
    }

    // MARK: Layout

    private func banner(symbol: String, tint: Color, title: Text, body: String) -> some View {
        HStack(alignment: .top, spacing: 12) {
            Image(systemName: symbol)
                .font(.title3)
                .foregroundStyle(tint)
                .accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 4) {
                title
                    .fontWeight(.semibold)
                Text(verbatim: body)
                    .font(.callout)
                    .foregroundStyle(.secondary)
                    .fixedSize(horizontal: false, vertical: true)
            }
            Spacer(minLength: 0)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(14)
        .background(tint.opacity(0.15), in: RoundedRectangle(cornerRadius: 12))
        .padding(.vertical, 8)
        .accessibilityElement(children: .combine)
        .accessibilityIdentifier("maintenanceBanner")
    }

    // MARK: Wording

    private func maintenanceBody(_ status: ServiceStatusMaintenance) -> String {
        if let message = status.message {
            return message
        }
        if let until = status.untilEpochMillis {
            return String(
                format: String(localized: "maintenance.body.until"),
                formatted(epochMillis: until.int64Value)
            )
        }
        return String(localized: "maintenance.body")
    }

    private func announcedBody(_ status: ServiceStatusAnnounced) -> String {
        if let message = status.message {
            return message
        }
        let from = formatted(epochMillis: status.fromEpochMillis)
        if let until = status.untilEpochMillis {
            return String(
                format: String(localized: "maintenance.announced.body.range"),
                from,
                formatted(epochMillis: until.int64Value)
            )
        }
        return String(format: String(localized: "maintenance.announced.body.from"), from)
    }

    /// Date and time in the device's format, as the rest of the app shows them.
    private func formatted(epochMillis: Int64) -> String {
        Date(timeIntervalSince1970: Double(epochMillis) / 1000)
            .formatted(date: .abbreviated, time: .shortened)
    }
}
