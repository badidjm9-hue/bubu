import SwiftUI

// P40 Parcel home · P41 Send parcel · P42 Sender details · P43 Recipient details · P44 Parcel price ·
// P45 Parcel confirmation · P46 Parcel tracking · P47 Parcel PIN · P48 Parcel completed.
// The server generates the delivery PIN at creation (shown once, to the sender); the client never invents one.
// Confirmation is PIN-only — no QR / scan anywhere. Visual check: NOT VERIFIED (needs macOS).

// MARK: - P40 Parcel home

struct ParcelHomeView: View {
    @State private var showBooking = false

    var body: some View {
        BubuScreen(title: L("tab.parcel"), scrolls: true) {
            OfflineBanner()
            photoPanel("photo_parcel_panel")
            VStack(spacing: 6) {
                Text(L("parcel.home.title")).bubuText(.heading)
                Text(L("parcel.home.subtitle")).bubuText(.body, color: BubuColor.textSecondary)
            }
            .frame(maxWidth: .infinity)
            .multilineTextAlignment(.center)
            BubuButton(L("parcel.home.cta"), trailingIcon: "chevron_right") { showBooking = true }
            photoPanel("photo_trolley_panel")
            GlassCard {
                HStack(spacing: 12) {
                    BubuIcon("parcel_pin", size: 36)
                    Text(L("parcel.home.pin_note")).bubuText(.bodySm)
                }
            }
        }
        .navigationDestination(isPresented: $showBooking) { ParcelBookingView() }
    }

    private func photoPanel(_ name: String) -> some View {
        BubuIllustration(name, fill: true)
            .frame(maxWidth: .infinity)
            .frame(height: 170)
            .clipped()
            .clipShape(RoundedRectangle(cornerRadius: BubuRadius.card, style: .continuous))
            .overlay(RoundedRectangle(cornerRadius: BubuRadius.card, style: .continuous)
                .strokeBorder(BubuGlassStyle.border, lineWidth: 1))
            .shadow(color: BubuColor.glassShadow.opacity(BubuElevation.cardAlpha), radius: 12, x: 0, y: 8)
    }
}

// MARK: - P41–P45 booking (stateless content)

enum ParcelBookingStep: Int { case details = 0, sender, recipient, review }

struct ParcelBookingContentState {
    var senderName: String
    var senderPhone: String
    var priceDZD: Int?
    var savedPlaces: [SavedAddress] = []
    var isBooking = false
    var errorMessage: String? = nil
}

struct ParcelBookingContent: View {
    let state: ParcelBookingContentState
    @Binding var step: ParcelBookingStep
    @Binding var size: ParcelSize
    @Binding var weightKg: Double
    @Binding var descriptionText: String
    @Binding var pickup: Place
    @Binding var destination: Place
    @Binding var recipientName: String
    @Binding var recipientPhone: String
    @Binding var payment: Payment.Method
    let location: LocationService?
    let onBook: () -> Void
    let onSizeOrWeightChanged: () -> Void
    /// Women-driver option (backend v3): shown only for a female profile when the capability is on.
    var showWomenToggle: Bool = false
    var womenPreference: Binding<Bool> = .constant(false)

    @Environment(\.dismiss) private var dismiss

    private var phoneError: String? {
        let trimmed = recipientPhone.trimmingCharacters(in: .whitespaces)
        if trimmed.isEmpty { return nil }
        return AuthService.normalizedPhone(trimmed) == nil ? L("auth.phone.invalid") : nil
    }

    private var canContinue: Bool {
        switch step {
        case .details: return true
        case .sender: return !pickup.address.trimmingCharacters(in: .whitespaces).isEmpty
        case .recipient:
            return !recipientName.trimmingCharacters(in: .whitespaces).isEmpty
                && AuthService.normalizedPhone(recipientPhone) != nil
                && !destination.address.trimmingCharacters(in: .whitespaces).isEmpty
        case .review: return !state.isBooking
        }
    }

    private var stepTitle: String {
        switch step {
        case .details: return L("parcel.book_title")
        case .sender: return L("parcel.sender_title")
        case .recipient: return L("parcel.recipient_title")
        case .review: return L("parcel.review_title")
        }
    }

    var body: some View {
        BubuBackground {
            VStack(spacing: 0) {
                BubuTopBar(title: stepTitle, subtitle: L("ride.step_of") + " \(step.rawValue + 1)/4",
                           onBack: { if step == .details { dismiss() } else { step = ParcelBookingStep(rawValue: step.rawValue - 1) ?? .details } })
                ScrollView {
                    VStack(alignment: .leading, spacing: 16) {
                        OfflineBanner()
                        switch step {
                        case .details: detailsStep
                        case .sender: senderStep
                        case .recipient: recipientStep
                        case .review: reviewStep
                        }
                    }
                    .padding(.horizontal, BubuSpace.screen)
                    .padding(.top, 8)
                    .padding(.bottom, 24)
                    .frame(maxWidth: .infinity, alignment: .leading)
                }
                .scrollDismissesKeyboard(.interactively)
            }
        }
        .toolbar(.hidden, for: .navigationBar)
        .modifier(BubuChromeHider(active: true))
        .bubuFooter {
            if step == .review {
                BubuButton(L("parcel.book"), enabled: canContinue, loading: state.isBooking, action: onBook)
            } else {
                BubuButton(L("ride.continue"), enabled: canContinue, trailingIcon: "chevron_right") {
                    step = ParcelBookingStep(rawValue: step.rawValue + 1) ?? .review
                }
            }
        }
    }

    // P41
    @ViewBuilder private var detailsStep: some View {
        GlassCard(strong: true) {
            VStack(alignment: .leading, spacing: 14) {
                BubuTextField(L("parcel.description"), text: $descriptionText, label: L("parcel.description"),
                              leadingIcon: "parcel")
                Text(L("parcel.size")).bubuText(.label, color: BubuColor.textSecondary)
                HStack(spacing: 10) {
                    ForEach(ParcelSize.allCases) { option in
                        let selected = option == size
                        Button(action: {
                            size = option
                            onSizeOrWeightChanged()
                        }) {
                            Text(L(option.labelKey))
                                .bubuText(.label, color: selected ? BubuColor.blue : BubuColor.navy)
                                .frame(maxWidth: .infinity, minHeight: 48)
                                .background(RoundedRectangle(cornerRadius: BubuRadius.md, style: .continuous)
                                    .fill(selected ? BubuColor.lightBlue : Color.white.opacity(0.6)))
                                .overlay(RoundedRectangle(cornerRadius: BubuRadius.md, style: .continuous)
                                    .strokeBorder(selected ? BubuColor.blue : Color.white.opacity(0.8),
                                                  lineWidth: selected ? 2 : 1))
                        }
                        .buttonStyle(BubuPressStyle())
                        .accessibilityAddTraits(selected ? [.isSelected] : [])
                    }
                }
                HStack {
                    Text(L("parcel.weight")).bubuText(.label, color: BubuColor.textSecondary)
                    Spacer()
                    Stepper("\(String(format: "%.1f", weightKg)) kg", value: $weightKg, in: 0.1...30, step: 0.1)
                        .onChange(of: weightKg) { _, _ in onSizeOrWeightChanged() }
                        .fixedSize()
                }
            }
        }
    }

    // P42
    @ViewBuilder private var senderStep: some View {
        GlassCard(strong: true) {
            VStack(alignment: .leading, spacing: 12) {
                HStack(spacing: 12) {
                    BubuAvatar(name: state.senderName, size: 48)
                    VStack(alignment: .leading, spacing: 2) {
                        Text(state.senderName).bubuText(.label)
                        Text(state.senderPhone).bubuText(.caption)
                    }
                }
                PlaceField(label: L("ride.pickup"), place: $pickup, savedPlaces: state.savedPlaces,
                           location: location, isPickup: true)
            }
        }
    }

    // P43
    @ViewBuilder private var recipientStep: some View {
        GlassCard(strong: true) {
            VStack(alignment: .leading, spacing: 14) {
                BubuTextField(L("parcel.recipient_name"), text: $recipientName, label: L("parcel.recipient_name"),
                              leadingIcon: "profile", contentType: .name)
                BubuTextField("+213 5XX XX XX XX", text: $recipientPhone, label: L("parcel.recipient_phone"),
                              leadingIcon: "phone", error: phoneError, keyboard: .phonePad,
                              contentType: .telephoneNumber)
                PlaceField(label: L("ride.destination"), place: $destination, savedPlaces: state.savedPlaces,
                           location: nil, isPickup: false)
            }
        }
    }

    // P44 + P45
    @ViewBuilder private var reviewStep: some View {
        GlassCard(strong: true) {
            VStack(alignment: .leading, spacing: 12) {
                summaryRow("parcel", descriptionText.isEmpty ? L("parcel.title_default") : descriptionText,
                           "\(L(size.labelKey)) · \(String(format: "%.1f", weightKg)) kg")
                summaryRow("pickup_location", pickup.name, L("ride.pickup"))
                summaryRow("destination", destination.name, "\(recipientName) · \(recipientPhone)")
            }
        }
        GlassCard {
            VStack(spacing: 8) {
                Text(L("parcel.price")).bubuText(.label, color: BubuColor.textSecondary)
                if let price = state.priceDZD {
                    Text(formatDZD(price)).bubuText(.price, color: BubuColor.blue)
                    Text(L("parcel.price_note")).bubuText(.caption).multilineTextAlignment(.center)
                } else {
                    Text("—").bubuText(.price)
                }
            }
            .frame(maxWidth: .infinity)
        }
        GlassCard {
            VStack(alignment: .leading, spacing: 8) {
                Text(L("payment.method")).bubuText(.label, color: BubuColor.textSecondary)
                HStack(spacing: 12) {
                    GlassIconTile("cash", size: BubuSize.iconTileSm)
                    Text(L("payment.cash")).bubuText(.label)
                    Spacer()
                }
                Text(L("payment.cash_hint")).bubuText(.caption)
            }
        }
        if showWomenToggle {
            WomenPreferenceCard(isOn: womenPreference)
        }
        BubuNoticeBanner(text: L("parcel.pin_note"), status: .info, icon: "parcel_pin")
        if let error = state.errorMessage {
            BubuNoticeBanner(text: error, status: .danger, icon: "error_circle")
        }
    }

    private func summaryRow(_ icon: String, _ title: String, _ subtitle: String) -> some View {
        HStack(spacing: 12) {
            GlassIconTile(icon, size: BubuSize.iconTileSm)
            VStack(alignment: .leading, spacing: 2) {
                Text(title).bubuText(.label).lineLimit(2)
                Text(subtitle).bubuText(.caption).lineLimit(2)
            }
            Spacer(minLength: 0)
        }
    }
}

// MARK: - Wiring (existing ParcelViewModel)

struct ParcelBookingView: View {
    @EnvironmentObject private var vm: ParcelViewModel
    @EnvironmentObject private var appState: AppState
    @EnvironmentObject private var capabilities: CapabilitiesStore
    @Environment(\.modelContext) private var context
    @StateObject private var savedPlacesVM = SavedPlacesViewModel()
    @State private var step: ParcelBookingStep = .details
    @State private var showTracking = false
    @State private var isBooking = false

    var body: some View {
        ParcelBookingContent(
            state: ParcelBookingContentState(senderName: appState.currentUser?.fullName ?? "",
                                             senderPhone: appState.currentUser?.phone ?? "",
                                             priceDZD: vm.estimatedPriceDZD,
                                             savedPlaces: savedPlacesVM.places, isBooking: isBooking),
            step: $step, size: $vm.size, weightKg: $vm.weightKg, descriptionText: $vm.description,
            pickup: $vm.pickup, destination: $vm.destination, recipientName: $vm.recipientName,
            recipientPhone: $vm.recipientPhone, payment: $vm.paymentMethod, location: vm.location,
            onBook: {
                isBooking = true
                Task {
                    await vm.book(senderId: appState.currentUser?.id ?? UUID(), context: context)
                    appState.activeParcelId = vm.bookedParcel?.id.uuidString
                    isBooking = false
                    showTracking = true
                }
            },
            onSizeOrWeightChanged: { Task { await vm.refreshEstimate() } },
            showWomenToggle: WomenDriver.showPreferenceToggle(
                gender: appState.currentUser?.gender,
                capabilityOn: capabilities.capabilities.womenOptionAvailable),
            womenPreference: $vm.preferFemaleDriver)
        .task {
            await savedPlacesVM.refresh()
            await vm.refreshEstimate()
        }
        .sheet(isPresented: $showTracking) { ParcelTrackingView() }
    }
}

// MARK: - P46 tracking · P47 PIN · P48 completed

struct ParcelTrackingContent: View {
    let parcel: Parcel?
    let events: [ParcelTrackingEvent]
    let creationPIN: String?
    @Binding var pinInput: String
    let message: String?
    let isConfirming: Bool
    let onConfirm: () -> Void
    let onClose: () -> Void

    var body: some View {
        BubuScreen(title: L("parcel.tracking_title"), showsBack: false, trailingIcon: "close",
                   trailingLabel: L("common.close"), onTrailing: onClose) {
            OfflineBanner()
            if let parcel = parcel {
                if parcel.isDelivered {
                    SuccessState(title: L("parcel.completed_title"), message: L("parcel.completed_body"))
                }
                GlassCard(strong: true) {
                    VStack(alignment: .leading, spacing: 14) {
                        HStack {
                            Text(parcel.recipientName).bubuText(.heading)
                            Spacer()
                            SyncStateBadge(state: parcel.syncState)
                        }
                        Text(formatDZD(parcel.priceDZD)).bubuText(.priceSm, color: BubuColor.blue)
                        Divider()
                        BubuTimeline(steps: ParcelStage.allCases.map { stage in
                            TimelineStep(title: L(stage.labelKey), done: stage.order <= parcel.stage.order,
                                         current: stage == parcel.stage && stage != .delivered)
                        })
                    }
                }
                if let pin = creationPIN, !pin.isEmpty, !parcel.isDelivered {
                    // Shown once, at creation, to the sender only.
                    PINCard(pin: pin, hint: L("parcel.pin.share_hint"))
                }
                if !parcel.isDelivered {
                    GlassCard {
                        VStack(alignment: .leading, spacing: 12) {
                            Text(L("parcel.pin.prompt")).bubuText(.body)
                            let pinLength = DeliveryPinPolicy.length(serverPinLength: parcel.pinLength)
                            BubuPinEntry(pin: $pinInput, length: pinLength)
                            BubuButton(L("parcel.pin.confirm"), enabled: DeliveryPinPolicy.isComplete(pinInput, length: pinLength),
                                       loading: isConfirming, action: onConfirm)
                            if let message = message {
                                Text(message).bubuText(.bodySm).multilineTextAlignment(.leading)
                            }
                        }
                    }
                }
            } else {
                EmptyState(title: L("parcels.empty"), illustration: "parcel_box")
            }
        }
    }
}

struct ParcelTrackingView: View {
    @EnvironmentObject private var vm: ParcelViewModel
    @Environment(\.dismiss) private var dismiss
    @State private var pin = ""
    @State private var confirmMessage: String?
    @State private var isConfirming = false

    var body: some View {
        ParcelTrackingContent(
            parcel: vm.tracking ?? vm.bookedParcel, events: vm.trackingEvents, creationPIN: vm.creationPIN,
            pinInput: $pin, message: confirmMessage, isConfirming: isConfirming,
            onConfirm: {
                isConfirming = true
                Task {
                    let ok = await vm.confirmDelivery(pin: pin)
                    confirmMessage = ok ? L("parcel.pin.confirmed")
                        : (vm.lastPinConfirmQueued ? L("parcel.pin.queued") : L("parcel.pin.failed"))
                    isConfirming = false
                    if ok { await vm.refreshTracking() }
                }
            },
            onClose: { dismiss() })
        .task { await vm.refreshTracking() }
    }
}
