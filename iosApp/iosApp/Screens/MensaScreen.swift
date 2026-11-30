// SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
// SPDX-License-Identifier: AGPL-3.0-or-later

import SwiftUI
import Shared

/// Campus Horb Mensa meal plan (OpenMensa API v2) and NFC student card balance reader (iOS only).
struct MensaScreen: View {

    @Environment(AppModel.self) private var model
    @Environment(\.accentChoice) private var accentChoice
    @State private var scanner = IosMensaCardScanner()

    private var state: MensaState { model.mensa.state }

    var body: some View {
        List {
            #if os(iOS)
            if IosMensaCardScanner.isAvailable {
                cardSection
            }
            #endif

            daySelectorSection

            if let refreshError = state.refreshError, state.currentPlan != nil {
                Section {
                    Label {
                        Text(
                            String(
                                format: String(localized: "mensa.staleWarning"),
                                refreshError.mensaUserMessage
                            )
                        )
                        .font(.footnote)
                    } icon: {
                        Image(systemName: "exclamationmark.triangle.fill")
                            .foregroundStyle(.orange)
                    }
                }
            }

            planContentSections

            attributionSection
        }
        .platformGroupedList()
        .navigationTitle("mensa.title")
        #if os(iOS)
        .navigationBarTitleDisplayMode(.large)
        #endif
        .refreshable {
            model.mensa.dispatch(MensaIntentRefresh.shared)
        }
        .task {
            model.mensa.dispatch(MensaIntentEnsureLoaded.shared)
        }
        .accessibilityIdentifier("mensaScreen")
    }

    #if os(iOS)
    @ViewBuilder
    private var cardSection: some View {
        Section {
            if let balance = state.cardBalance {
                VStack(alignment: .leading, spacing: 6) {
                    HStack(alignment: .firstTextBaseline) {
                        Text(MensaModelsKt.formatMilliEuro(milliEuro: balance.balanceMilliEuro))
                            .font(.title.bold())
                            .foregroundStyle(accentChoice.accent)
                        Spacer()
                        Button(role: .destructive) {
                            model.mensa.dispatch(MensaIntentClearCardBalance.shared)
                        } label: {
                            Image(systemName: "trash")
                        }
                        .buttonStyle(.borderless)
                        .accessibilityLabel("mensaCard.clear")
                    }

                    if let lastTx = balance.lastTransactionMilliEuro?.int32Value, lastTx > 0 {
                        Text(
                            String(
                                format: String(localized: "mensaCard.lastTransaction"),
                                MensaModelsKt.formatMilliEuro(milliEuro: lastTx)
                            )
                        )
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                    }

                    HStack {
                        Text(
                            String(
                                format: String(localized: "mensaCard.scannedAt"),
                                "\(balance.scannedAt.dateText), \(balance.scannedAt.timeText)"
                            )
                        )
                        if !balance.cardId.isEmpty {
                            Spacer()
                            Text(
                                String(
                                    format: String(localized: "mensaCard.cardId"),
                                    balance.cardId
                                )
                            )
                        }
                    }
                    .font(.caption)
                    .foregroundStyle(.secondary)
                }
                .padding(.vertical, 4)
            } else {
                Text("mensaCard.placeholder")
                    .foregroundStyle(.secondary)
            }

            if let cardError = state.cardError, !(cardError is MensaCardErrorCancelled) {
                Text(cardError.userMessage)
                    .font(.footnote)
                    .foregroundStyle(.red)
            }

            Button {
                startCardScan()
            } label: {
                Label("mensaCard.scan", systemImage: "wave.3.right.circle.fill")
                    .frame(maxWidth: .infinity)
            }
            .disabled(state.isScanningCard)
        } header: {
            Text("mensaCard.title")
        }
    }

    private func startCardScan() {
        model.mensa.dispatch(MensaIntentCardScanStarted.shared)
        scanner.startScan(
            onResult: { balance in
                model.mensa.dispatch(MensaIntentCardScanned(balance: balance))
            },
            onError: { error in
                model.mensa.dispatch(MensaIntentCardScanFailed(error: error))
            },
            onCancel: {
                model.mensa.dispatch(MensaIntentCardScanCancelled.shared)
            }
        )
    }
    #endif

    private var daySelectorSection: some View {
        Section {
            HStack {
                Button {
                    model.mensa.dispatch(MensaIntentPreviousDay.shared)
                } label: {
                    Image(systemName: "chevron.left")
                        .frame(minWidth: 32, minHeight: 32)
                        .contentShape(Rectangle())
                }
                .buttonStyle(.borderless)
                .accessibilityLabel("mensa.previousDay")

                Spacer()

                Button {
                    model.mensa.dispatch(MensaIntentSelectToday.shared)
                } label: {
                    VStack(spacing: 2) {
                        Text(state.selectedDate.weekdayAndShortDateText)
                            .font(.headline)
                            .foregroundStyle(.primary)
                        if !Calendar.current.isDateInToday(state.selectedDate.foundationDate) {
                            Text("mensa.today")
                                .font(.caption2)
                                .foregroundStyle(accentChoice.accent)
                        }
                    }
                    .padding(.horizontal, 10)
                    .padding(.vertical, 2)
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .help("mensa.today")

                Spacer()

                Button {
                    model.mensa.dispatch(MensaIntentNextDay.shared)
                } label: {
                    Image(systemName: "chevron.right")
                        .frame(minWidth: 32, minHeight: 32)
                        .contentShape(Rectangle())
                }
                .buttonStyle(.borderless)
                .accessibilityLabel("mensa.nextDay")
            }
            .listRowSeparator(.hidden)

            if !state.availableDays.isEmpty {
                #if os(macOS)
                HorizontalDragScrollView {
                    dayChipsRow
                        .padding(.vertical, 4)
                }
                .frame(height: 44)
                .listRowInsets(EdgeInsets(top: 4, leading: 16, bottom: 6, trailing: 16))
                #else
                ScrollView(.horizontal, showsIndicators: false) {
                    dayChipsRow
                        .padding(.vertical, 4)
                }
                .listRowInsets(EdgeInsets(top: 6, leading: 16, bottom: 6, trailing: 16))
                #endif
            }
        }
    }

    private var dayChipsRow: some View {
        HStack(spacing: 8) {
            ForEach(state.availableDays, id: \.date) { day in
                let isSelected = day.date == state.selectedDate
                let cachedPlan = state.dayPlans[day.date]
                let isUnavailable = day.isClosed || (cachedPlan?.isClosed == true) || (cachedPlan?.meals.isEmpty == true)
                Button {
                    model.mensa.dispatch(MensaIntentSelectDate(date: day.date))
                } label: {
                    Text(day.date.chipLabelText)
                        .font(.subheadline.weight(isSelected ? .semibold : .regular))
                        .padding(.horizontal, 12)
                        .padding(.vertical, 6)
                        .background(
                            Capsule()
                                .fill(
                                    isSelected
                                        ? accentChoice.accent
                                        : Color.secondary.opacity(isUnavailable ? 0.06 : 0.16)
                                )
                        )
                        .foregroundStyle(
                            isSelected
                                ? Color.white
                                : (isUnavailable ? Color.secondary.opacity(0.5) : Color.primary)
                        )
                }
                .buttonStyle(.plain)
            }
        }
    }

    @ViewBuilder
    private var planContentSections: some View {
        let plan = state.currentPlan
        let isClosedDay = plan?.isClosed == true ||
            state.availableDays.first(where: { $0.date == state.selectedDate })?.isClosed == true
        if (state.isLoadingDays || state.isLoadingPlan) && plan == nil {
            Section {
                HStack {
                    ProgressView()
                    Text("common.loading")
                        .foregroundStyle(.secondary)
                }
            }
        } else if let error = state.error, plan == nil {
            Section {
                VStack(alignment: .leading, spacing: 10) {
                    Text(error.mensaUserMessage)
                        .foregroundStyle(.red)
                    HStack(spacing: 12) {
                        Button("common.retry") {
                            model.mensa.dispatch(MensaIntentRefresh.shared)
                        }
                        .buttonStyle(.borderedProminent)

                        if let url = URL(string: MensaConstants.shared.STUDIERENDENWERK_SPEISEPLAN_URL) {
                            Link("mensa.openInBrowser", destination: url)
                                .buttonStyle(.bordered)
                        }
                    }
                }
                .padding(.vertical, 4)
            }
        } else if isClosedDay {
            Section {
                ContentUnavailableView(
                    "mensa.closedTitle",
                    systemImage: "fork.knife.circle",
                    description: Text("mensa.closedDescription")
                )
                .frame(maxWidth: .infinity, minHeight: 220, alignment: .center)
                .listRowSeparator(.hidden)
            }
        } else if let plan, plan.meals.isEmpty {
            Section {
                ContentUnavailableView(
                    "mensa.noMeals",
                    systemImage: "fork.knife"
                )
                .frame(maxWidth: .infinity, minHeight: 220, alignment: .center)
                .listRowSeparator(.hidden)
            }
        } else {
            ForEach(state.groupedMeals, id: \.category) { group in
                Section {
                    ForEach(group.meals, id: \.id) { meal in
                        MensaMealRow(meal: meal)
                    }
                } header: {
                    Text(group.category)
                }
            }
        }
    }

    private var attributionSection: some View {
        Section {
            if let url = URL(string: MensaConstants.shared.OPENMENSA_URL) {
                Link("mensa.attribution", destination: url)
                    .font(.footnote)
                    .foregroundStyle(.secondary)
            }
        }
    }
}

private struct MensaMealRow: View {

    let meal: MensaMeal
    @Environment(\.accentChoice) private var accentChoice
    @State private var isExpanded = false

    private var hasDetails: Bool {
        !meal.allergens.isEmpty ||
            meal.nutritionInfo != nil ||
            meal.prices.employees != nil ||
            meal.prices.others != nil ||
            meal.prices.pupils != nil
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            if hasDetails {
                Button {
                    withAnimation(.easeInOut(duration: 0.2)) {
                        isExpanded.toggle()
                    }
                } label: {
                    mealSummary
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .contentShape(Rectangle())
                }
                .buttonStyle(.plain)

                if isExpanded {
                    Divider()
                    mealDetails
                }
            } else {
                mealSummary
            }
        }
        .padding(.vertical, 2)
    }

    private var mealSummary: some View {
        VStack(alignment: .leading, spacing: 6) {
            HStack(alignment: .top, spacing: 10) {
                Text(meal.name)
                    .font(.body.weight(.medium))
                    .foregroundStyle(.primary)
                Spacer()
                HStack(spacing: 6) {
                    if let primaryPrice = primaryPrice {
                        Text(MensaModelsKt.formatEuroPrice(price: primaryPrice))
                            .font(.body.bold())
                            .foregroundStyle(accentChoice.accent)
                    }
                    if hasDetails {
                        Image(systemName: isExpanded ? "chevron.up" : "chevron.down")
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(.secondary)
                    }
                }
            }

            if !meal.dietTags.isEmpty {
                HStack(spacing: 6) {
                    ForEach(meal.dietTags, id: \.self) { tag in
                        Text(tagLabel(tag))
                            .font(.caption2.weight(.medium))
                            .padding(.horizontal, 7)
                            .padding(.vertical, 3)
                            .background(Capsule().fill(tagBackground(tag)))
                            .foregroundStyle(tagForeground(tag))
                    }
                }
            }
        }
    }

    private var mealDetails: some View {
        VStack(alignment: .leading, spacing: 8) {
            let priceLines = priceEntries
            if !priceLines.isEmpty {
                HStack(spacing: 14) {
                    ForEach(priceLines, id: \.0) { label, price in
                        Text("\(label): \(MensaModelsKt.formatEuroPrice(price: price))")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    }
                }
            }

            if !meal.allergens.isEmpty {
                VStack(alignment: .leading, spacing: 2) {
                    Text("mensa.allergens")
                        .font(.caption.weight(.semibold))
                    Text(meal.allergens.joined(separator: ", "))
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
            }

            if let nutrition = meal.nutritionInfo {
                VStack(alignment: .leading, spacing: 2) {
                    Text("mensa.nutrition")
                        .font(.caption.weight(.semibold))
                    Text(nutrition)
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
            }
        }
        .padding(.top, 4)
    }

    private var primaryPrice: Double? {
        meal.prices.students?.doubleValue ??
            meal.prices.others?.doubleValue ??
            meal.prices.employees?.doubleValue
    }

    private var priceEntries: [(String, Double)] {
        var entries: [(String, Double)] = []
        if let v = meal.prices.students?.doubleValue {
            entries.append((String(localized: "mensa.price.students"), v))
        }
        if let v = meal.prices.employees?.doubleValue {
            entries.append((String(localized: "mensa.price.employees"), v))
        }
        if let v = meal.prices.pupils?.doubleValue {
            entries.append((String(localized: "mensa.price.pupils"), v))
        }
        if let v = meal.prices.others?.doubleValue {
            entries.append((String(localized: "mensa.price.others"), v))
        }
        return entries
    }

    private func tagLabel(_ tag: MensaDietTag) -> String {
        switch tag {
        case .vegan: return String(localized: "mensa.diet.vegan")
        case .vegetarian: return String(localized: "mensa.diet.vegetarian")
        case .poultry: return String(localized: "mensa.diet.poultry")
        case .pork: return String(localized: "mensa.diet.pork")
        case .beef: return String(localized: "mensa.diet.beef")
        case .fish: return String(localized: "mensa.diet.fish")
        default: return ""
        }
    }

    private func tagBackground(_ tag: MensaDietTag) -> Color {
        switch tag {
        case .vegan: return Color.green.opacity(0.18)
        case .vegetarian: return Color.teal.opacity(0.18)
        default: return Color.secondary.opacity(0.14)
        }
    }

    private func tagForeground(_ tag: MensaDietTag) -> Color {
        switch tag {
        case .vegan: return Color.green
        case .vegetarian: return Color.teal
        default: return Color.secondary
        }
    }
}
