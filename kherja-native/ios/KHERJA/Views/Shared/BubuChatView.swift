import SwiftUI

/// BUBU AI chat screen.
///
/// Small, non-intrusive: a 64pt BUBU avatar in the header and beside BUBU's
/// bubbles, short lines, quick-action chips. User bubbles are right/blue,
/// BUBU bubbles left/light gray with the BUBU image. The typing indicator
/// is three dots that animate only when animations are allowed (user
/// setting + system reduced motion); otherwise the dots stay still.
/// The chat is opened from the BUBU companion; it is a sheet, dismissed
/// with the close button or a swipe.
struct BubuChatView: View {
    @EnvironmentObject private var settings: SettingsViewModel
    @EnvironmentObject private var appState: AppState
    @Environment(\.dismiss) private var dismiss
    @StateObject private var vm: BubuChatViewModel
    /// AI01 suggested prompt: sent as the first message once history loads.
    var initialMessage: String? = nil
    /// AI02 booking preparation (rider only): a real ride request built
    /// from a live fare estimate — nothing is booked until confirmed.
    @State private var showBookingPrep = false
    /// AI04 voice: no voice backend exists — the mic opens the honest
    /// voice/fallback-states screen instead of fake listening.
    @State private var showVoiceStates = false
    @State private var showAIHome = false

    init(language: Language, rideId: String? = nil, parcelId: String? = nil,
         initialMessage: String? = nil) {
        _vm = StateObject(wrappedValue: BubuChatViewModel(language: language, rideId: rideId, parcelId: parcelId))
        self.initialMessage = initialMessage
    }

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                OfflineBanner()
                chatScroll
                quickChips
                if appState.role == .rider {
                    Button(L("bubu.ai.prepare_ride")) { showBookingPrep = true }
                        .buttonStyle(BubuCompactSecondaryButtonStyle())
                        .padding(.horizontal)
                        .padding(.bottom, 4)
                }
                if let error = vm.errorMessage {
                    Text(error).font(.footnote).foregroundStyle(KHERJAColor.burgundy)
                        .padding(.horizontal).padding(.top, 4)
                }
                inputBar
            }
            .bubuScreenBackground()
            .navigationTitle(L("bubu.chat.title"))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .principal) {
                    HStack(spacing: 8) {
                        Image("BUBU").resizable().scaledToFit().frame(width: 28, height: 28)
                            .clipShape(Circle())
                        Text(L("bubu.chat.title")).font(.headline)
                    }
                }
                ToolbarItem(placement: .topBarLeading) {
                    Button {
                        showAIHome = true
                    } label: {
                        Image(systemName: "sparkles").foregroundStyle(KHERJAColor.royalBlue)
                    }
                    .accessibilityLabel(L("bubu.ai.title"))
                }
                ToolbarItem(placement: .topBarTrailing) {
                    Button { dismiss() } label: {
                        Image(systemName: "xmark.circle.fill").foregroundStyle(.secondary)
                    }
                    .accessibilityLabel(L("bubu.chat.close"))
                }
            }
            .task {
                await vm.loadHistory()
                if let initialMessage {
                    await vm.send(initialMessage)
                }
            }
            .sheet(isPresented: $showBookingPrep) {
                BubuBookingPrepCard()
            }
            .sheet(isPresented: $showVoiceStates) {
                BubuVoiceStatesView()
            }
            .sheet(isPresented: $showAIHome) {
                BubuAIHomeView()
            }
        }
    }

    private var chatScroll: some View {
        ScrollViewReader { proxy in
            ScrollView {
                LazyVStack(alignment: .leading, spacing: 10) {
                    ForEach(vm.messages) { item in
                        messageRow(item)
                            .id(item.id)
                    }
                    if vm.isTyping {
                        typingRow.id("typing")
                    }
                    if vm.hasPending {
                        Button(L("bubu.chat.retry")) {
                            Task { await vm.retryPending() }
                        }
                        .buttonStyle(BubuCompactSecondaryButtonStyle())
                        .disabled(!NetworkMonitor.shared.isOnline)
                        .id("retry")
                    }
                }
                .padding()
            }
            .onChange(of: vm.messages.count) { _, _ in
                guard let last = vm.messages.last else { return }
                withAnimation(settings.animationsAllowed ? .easeOut(duration: 0.25) : nil) {
                    proxy.scrollTo(last.id, anchor: .bottom)
                }
            }
            .onChange(of: vm.isTyping) { _, typing in
                if typing {
                    withAnimation(settings.animationsAllowed ? .easeOut(duration: 0.25) : nil) {
                        proxy.scrollTo("typing", anchor: .bottom)
                    }
                }
            }
        }
    }

    private func messageRow(_ item: BubuChatViewModel.ChatItem) -> some View {
        HStack(alignment: .bottom, spacing: 8) {
            if item.role == .bubu {
                Image("BUBU").resizable().scaledToFit().frame(width: 32, height: 32)
                    .clipShape(Circle())
            }
            VStack(alignment: item.role == .user ? .trailing : .leading, spacing: 4) {
                Text(item.text)
                    .padding(.horizontal, 12).padding(.vertical, 8)
                    .background(
                        item.role == .user ? KHERJAColor.royalBlue : KHERJAColor.softBlue,
                        in: RoundedRectangle(cornerRadius: 16))
                    .foregroundStyle(item.role == .user ? .white : .primary)
                if item.isOfflineCached {
                    Label(L("bubu.chat.offline_cached"), systemImage: "wifi.slash")
                        .font(.caption2).foregroundStyle(.secondary)
                }
                if item.isPending {
                    Label(L("sync.pending"), systemImage: "clock.arrow.2.circlepath")
                        .font(.caption2).foregroundStyle(KHERJAColor.warning)
                }
                if let ticketId = item.ticketId {
                    Text(String(format: L("bubu.chat.ticket"), ticketId))
                        .font(.caption2).foregroundStyle(.secondary)
                }
                if !item.actions.isEmpty {
                    actionChips(item.actions)
                }
            }
            if item.role == .user { Spacer(minLength: 0) }
        }
        .frame(maxWidth: .infinity, alignment: item.role == .user ? .trailing : .leading)
    }

    /// Action cards from the server: tapping one sends its label as the
    /// next message (with any ride/parcel context). BUBU only acts after
    /// the user taps — it never acts on its own.
    private func actionChips(_ actions: [BubuChatAction]) -> some View {
        FlowChips(actions: actions) { action in
            vm.sendAction(action)
        }
    }

    private var quickChips: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                ForEach(BubuChatViewModel.quickChips, id: \.self) { key in
                    BubuChip(label: L(key), selected: false) { vm.sendChip(key) }
                        .disabled(vm.isTyping || vm.isRateLimited)
                }
            }
            .padding(.horizontal)
        }
        .padding(.vertical, 8)
    }

    private var inputBar: some View {
        HStack(spacing: 8) {
            Button { showVoiceStates = true } label: {
                Image(systemName: "mic.fill")
                    .foregroundStyle(KHERJAColor.royalBlue)
                    .frame(width: 40, height: 40)
                    .background(KHERJAColor.softBlue, in: Circle())
            }
            .buttonStyle(.plain)
            .accessibilityLabel(L("bubu.ai.voice.title"))
            TextField(L("bubu.chat.placeholder"), text: $vm.inputText, axis: .vertical)
                .lineLimit(1...4)
                .textFieldStyle(BubuTextFieldStyle())
                .submitLabel(.send)
                .onSubmit { vm.sendInput() }
            BubuPaperPlaneSendButton { vm.sendInput() }
                .accessibilityLabel(L("bubu.chat.send"))
                .accessibilityHint(L("bubu.chat.placeholder"))
                .disabled(!vm.canSend)
        }
        .padding()
    }

    private var typingRow: some View {
        HStack(alignment: .bottom, spacing: 8) {
            Image("BUBU").resizable().scaledToFit().frame(width: 32, height: 32)
                .clipShape(Circle())
            TypingDots(animationsAllowed: settings.animationsAllowed)
                .padding(.horizontal, 12).padding(.vertical, 10)
                .background(KHERJAColor.softBlue, in: RoundedRectangle(cornerRadius: 16))
            Spacer()
        }
        .accessibilityLabel(L("bubu.chat.typing"))
    }
}

/// Three dots; they pulse in turn only when animations are allowed,
/// otherwise they sit still (reduced motion / animations disabled).
private struct TypingDots: View {
    var animationsAllowed: Bool
    @State private var animating = false

    var body: some View {
        HStack(spacing: 4) {
            ForEach(0..<3) { index in
                Circle().fill(Color.secondary).frame(width: 7, height: 7)
                    .opacity(animationsAllowed && animating ? 1 : 0.35)
                    .animation(
                        animationsAllowed
                            ? .easeInOut(duration: 0.45).repeatForever(autoreverses: true)
                                .delay(Double(index) * 0.15)
                            : nil,
                        value: animating)
            }
        }
        .onAppear { animating = animationsAllowed }
    }
}

/// Simple wrapping chip row for server-suggested actions.
private struct FlowChips: View {
    var actions: [BubuChatAction]
    var onTap: (BubuChatAction) -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            ForEach(Array(actions.enumerated()), id: \.offset) { _, action in
                BubuChip(label: action.label, selected: false) { onTap(action) }
            }
        }
    }
}

/// AI01 — BUBU AI Home (Stitch).
///
/// Greeting with the real signed-in name, "Request by Chat" (the real
/// rule-based BUBU chat), "Busy Zones" (AI03), the three Stitch
/// suggested prompts (each opens the chat and sends that exact message),
/// "Voice & states" (AI04), and the Live / Historical / Estimated
/// labelling explainer. No invented demand, traffic or ETA figures.
struct BubuAIHomeView: View {
    @EnvironmentObject private var appState: AppState
    @EnvironmentObject private var settings: SettingsViewModel
    @Environment(\.dismiss) private var dismiss
    @State private var chatMessage: String? = nil
    @State private var showChat = false
    @State private var showDemand = false
    @State private var showVoiceStates = false
    @State private var appeared = false

    private var prompts: [(icon: String, key: String)] {
        [
            ("car.fill", "bubu.ai.prompt_route"),
            ("bicycle", "bubu.ai.prompt_car_moto"),
            ("car.2.fill", "bubu.ai.prompt_traffic"),
        ]
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: BubuSpacing.cardGap) {
                    OfflineBanner()
                    BubuCard {
                        HStack(spacing: 12) {
                            Image("BUBU").resizable().scaledToFit().frame(width: 56, height: 56)
                                .clipShape(Circle())
                            VStack(alignment: .leading, spacing: 4) {
                                Text(L("bubu.ai.title")).font(BubuType.screenTitle)
                                Text(L("bubu.ai.languages")).font(BubuType.caption)
                                    .foregroundStyle(.secondary)
                                let userName = appState.currentUser?.fullName ?? ""
                                Text(userName.isEmpty
                                     ? L("bubu.ai.greeting_generic")
                                     : String(format: L("bubu.ai.greeting"), userName))
                                    .font(BubuType.body)
                            }
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                    }
                    .bubuEntrance(index: 0, appeared: appeared)
                    BubuCard {
                        Text(L("bubu.ai.intro")).font(BubuType.subheadline)
                            .foregroundStyle(.secondary)
                    }
                    .bubuEntrance(index: 1, appeared: appeared)
                    Button {
                        chatMessage = nil
                        showChat = true
                    } label: {
                        aiHomeRow(systemImage: "bubble.left.fill",
                                  title: L("bubu.ai.request_chat"),
                                  subtitle: L("bubu.ai.request_chat_desc"))
                    }
                    .buttonStyle(.plain)
                    .bubuEntrance(index: 2, appeared: appeared)
                    Button { showDemand = true } label: {
                        aiHomeRow(systemImage: "flame.fill",
                                  title: L("bubu.ai.busy_zones"),
                                  subtitle: L("bubu.ai.busy_zones_desc"))
                    }
                    .buttonStyle(.plain)
                    .bubuEntrance(index: 3, appeared: appeared)
                    BubuSectionHeader(text: L("bubu.ai.prompts"))
                    ForEach(prompts, id: \.key) { prompt in
                        Button {
                            chatMessage = L(prompt.key)
                            showChat = true
                        } label: {
                            aiHomeRow(systemImage: prompt.icon,
                                      title: L(prompt.key), subtitle: nil)
                        }
                        .buttonStyle(.plain)
                    }
                    .bubuEntrance(index: 4, appeared: appeared)
                    Button { showVoiceStates = true } label: {
                        aiHomeRow(systemImage: "mic.fill",
                                  title: L("bubu.ai.voice_states"),
                                  subtitle: L("bubu.ai.voice_states_desc"))
                    }
                    .buttonStyle(.plain)
                    .bubuEntrance(index: 5, appeared: appeared)
                    BubuCard {
                        HStack(spacing: BubuSpacing.inner) {
                            Image(systemName: "checkmark.shield.fill")
                                .foregroundStyle(KHERJAColor.success)
                            Text(L("bubu.ai.labels_note")).font(BubuType.subheadline)
                                .foregroundStyle(.secondary)
                        }
                    }
                    .bubuEntrance(index: 6, appeared: appeared)
                    Spacer()
                }
                .padding(BubuSpacing.screen)
            }
            .bubuScreenBackground()
            .navigationTitle(L("bubu.ai.title"))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Button(L("bubu.chat.close")) { dismiss() }
                }
            }
            .onAppear { appeared = true }
            .sheet(isPresented: $showChat) {
                BubuChatView(language: settings.language, initialMessage: chatMessage)
            }
            .sheet(isPresented: $showDemand) {
                BubuDemandView()
            }
            .sheet(isPresented: $showVoiceStates) {
                BubuVoiceStatesView()
            }
        }
    }

    private func aiHomeRow(systemImage: String, title: String, subtitle: String?) -> some View {
        BubuCard {
            HStack(spacing: 12) {
                Image(systemName: systemImage)
                    .font(.system(size: 20))
                    .foregroundStyle(KHERJAColor.royalBlue)
                    .frame(width: 40, height: 40)
                    .background(KHERJAColor.softBlue, in: RoundedRectangle(cornerRadius: 10))
                VStack(alignment: .leading, spacing: 2) {
                    Text(title).font(BubuType.body).bold()
                        .foregroundStyle(KHERJAColor.ink)
                        .multilineTextAlignment(.leading)
                    if let subtitle {
                        Text(subtitle).font(BubuType.subheadline)
                            .foregroundStyle(.secondary)
                    }
                }
                Spacer()
                Image(systemName: "chevron.right").foregroundStyle(.secondary)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
        }
    }
}

/// AI02 — Conversation & Booking preparation (Stitch).
///
/// The chat itself stays the real rule-based BUBU chat; this card is the
/// "Ready to Request?" step: pickup/dropoff + live fare estimates from
/// `POST /rides/estimate` for Car and Moto (real fares, ETAs and
/// distances — never Stitch's 850/480 DZD), a vehicle pick, and
/// "Confirm & Request" which creates the real ride
/// (`POST /rides`, cash, proposed fare = the estimate). Nothing is
/// booked until the user confirms here, and the server validates the
/// fare and dispatch on submission.
struct BubuBookingPrepCard: View {
    @Environment(\.dismiss) private var dismiss
    @State private var pickupText = ""
    @State private var dropoffText = ""
    @State private var carEstimate: FareEstimate?
    @State private var motoEstimate: FareEstimate?
    @State private var selectedVehicle: VehicleType = .car
    @State private var isEstimating = false
    @State private var estimateError: String?
    @State private var isRequesting = false
    @State private var requestError: String?
    @State private var createdRide: Ride?

    private var selectedEstimate: FareEstimate? {
        selectedVehicle == .car ? carEstimate : motoEstimate
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: BubuSpacing.cardGap) {
                    BubuCard {
                        TextField(L("bubu.ai.pickup"), text: $pickupText)
                            .textFieldStyle(BubuTextFieldStyle())
                        TextField(L("bubu.ai.dropoff"), text: $dropoffText)
                            .textFieldStyle(BubuTextFieldStyle())
                        Text(L("bubu.ai.nothing_booked")).font(.footnote)
                            .foregroundStyle(.secondary).multilineTextAlignment(.center)
                    }
                    BubuPrimaryButton(label: L("bubu.ai.get_estimate"), action: {
                        Task {
                            isEstimating = true
                            defer { isEstimating = false }
                            estimateError = nil
                            carEstimate = nil
                            motoEstimate = nil
                            let pickup = Place(addressText: pickupText)
                            let destination = Place(addressText: dropoffText)
                            do {
                                async let car = APIClient.shared.estimateFare(
                                    pickup: pickup, destination: destination, vehicleType: .car)
                                async let moto = APIClient.shared.estimateFare(
                                    pickup: pickup, destination: destination, vehicleType: .motorcycle)
                                let (carResult, motoResult) = try await (car, moto)
                                carEstimate = carResult.first
                                motoEstimate = motoResult.first
                                if carEstimate == nil && motoEstimate == nil {
                                    estimateError = L("bubu.ai.estimate_failed")
                                }
                            } catch {
                                estimateError = L("bubu.ai.estimate_failed")
                            }
                        }
                    }, isLoading: isEstimating,
                    isEnabled: !pickupText.isEmpty && !dropoffText.isEmpty)
                    if let estimateError {
                        BubuFeedbackView(state: .error, message: estimateError)
                    }
                    if carEstimate != nil || motoEstimate != nil {
                        BubuSectionHeader(text: L("bubu.ai.estimate_title"))
                        if let car = carEstimate {
                            estimateCard(estimate: car, systemImage: "car.fill",
                                         title: L("negotiation.tier_car"))
                        }
                        if let moto = motoEstimate {
                            estimateCard(estimate: moto, systemImage: "bicycle",
                                         title: L("negotiation.tier_moto"))
                        }
                        if let estimate = selectedEstimate {
                            BubuCard {
                                VStack(alignment: .leading, spacing: BubuSpacing.inner) {
                                    Text(L("bubu.ai.ready_title")).font(BubuType.section)
                                    Text("\(pickupText) → \(dropoffText)").font(BubuType.body)
                                    HStack {
                                        Text(L("bubu.ai.selected_vehicle")).font(BubuType.body)
                                        Spacer()
                                        Text(selectedVehicle == .car ? L("vehicle.car") : L("vehicle.motorcycle"))
                                            .font(BubuType.body).bold()
                                    }
                                    HStack {
                                        Text(L("bubu.ai.estimated_fare")).font(BubuType.body)
                                        Spacer()
                                        Text(formatDZD(estimate.priceDZD)).font(BubuType.body).bold()
                                            .foregroundStyle(KHERJAColor.royalBlue)
                                    }
                                    HStack {
                                        Text(L("payment.method")).font(BubuType.body)
                                        Spacer()
                                        Text(L("payment.method.cash")).font(BubuType.body).bold()
                                    }
                                    Text(L("bubu.ai.nothing_booked")).font(.footnote)
                                        .foregroundStyle(.secondary)
                                }
                            }
                            if let created = createdRide {
                                BubuFeedbackView(state: .success,
                                                 message: L("bubu.ai.request_sent"))
                                Text(String(format: L("bubu.ai.request_status"),
                                            L("ride.status.\(created.status.rawValue)")))
                                    .font(BubuType.subheadline).foregroundStyle(.secondary)
                                    .multilineTextAlignment(.center)
                                BubuPrimaryButton(label: L("bubu.ai.done")) { dismiss() }
                            } else {
                                BubuPrimaryButton(label: L("bubu.ai.confirm_request"), action: {
                                    Task {
                                        isRequesting = true
                                        defer { isRequesting = false }
                                        requestError = nil
                                        do {
                                            createdRide = try await APIClient.shared.createRide(
                                                pickup: Place(addressText: pickupText),
                                                destination: Place(addressText: dropoffText),
                                                vehicleType: selectedVehicle,
                                                paymentMethod: .cash,
                                                proposedFare: estimate.priceDZD)
                                        } catch {
                                            requestError = L("bubu.ai.request_failed")
                                        }
                                    }
                                }, isLoading: isRequesting)
                                if let requestError {
                                    BubuFeedbackView(state: .error, message: requestError)
                                }
                            }
                        }
                    }
                    Spacer()
                }
                .padding(BubuSpacing.screen)
            }
            .bubuScreenBackground()
            .navigationTitle(L("bubu.ai.prepare_ride"))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Button(L("bubu.chat.close")) { dismiss() }
                }
            }
        }
    }

    private func estimateCard(estimate: FareEstimate, systemImage: String,
                              title: String) -> some View {
        Button {
            selectedVehicle = estimate.vehicleType
        } label: {
            BubuCard {
                HStack(spacing: 12) {
                    Image(systemName: systemImage)
                        .font(.system(size: 20))
                        .foregroundStyle(KHERJAColor.royalBlue)
                        .frame(width: 40, height: 40)
                        .background(KHERJAColor.softBlue, in: RoundedRectangle(cornerRadius: 10))
                    VStack(alignment: .leading, spacing: 2) {
                        Text(title).font(BubuType.body).bold()
                        Text(String(format: L("bubu.ai.estimate_eta"),
                                    estimate.etaMinutes,
                                    String(format: "%.1f", estimate.distanceKm)))
                            .font(BubuType.subheadline).foregroundStyle(.secondary)
                    }
                    Spacer()
                    Text(formatDZD(estimate.priceDZD)).font(BubuType.title)
                        .foregroundStyle(KHERJAColor.royalBlue)
                    if selectedVehicle == estimate.vehicleType {
                        Image(systemName: "checkmark.circle.fill")
                            .foregroundStyle(KHERJAColor.royalBlue)
                    }
                }
            }
        }
        .buttonStyle(.plain)
    }
}

/// AI03 — Live Demand & Busy-Area Map (Stitch).
///
/// Honest version: there is NO live-demand / traffic endpoint, so no
/// demand numbers, driver counts or ETAs are shown — the zones are
/// listed by name only, with the live/offline status from the real
/// network monitor and Stitch's own "Live Demand Data Unavailable"
/// state: BUBU AI will not guess live counts. The actions are real:
/// prepare a ride with BUBU (AI02 card) or book manually (the real
/// Book Ride sheet).
struct BubuDemandView: View {
    @EnvironmentObject private var appState: AppState
    @EnvironmentObject private var settings: SettingsViewModel
    @Environment(\.dismiss) private var dismiss
    @State private var showChat = false
    @State private var showBookRide = false
    @StateObject private var bookRideVM = PassengerViewModel()
    @State private var appeared = false

    private var zones: [String] {
        [L("bubu.ai.zone_centre"), L("bubu.ai.zone_bab_ezzouar"), L("bubu.ai.zone_hydra")]
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: BubuSpacing.cardGap) {
                    OfflineBanner()
                    BubuCard {
                        HStack {
                            Text(L("bubu.ai.demand.title")).font(BubuType.section)
                            Spacer()
                            BubuStatusPill(
                                text: NetworkMonitor.shared.isOnline
                                    ? L("bubu.ai.demand.live") : L("bubu.ai.demand.offline"),
                                color: NetworkMonitor.shared.isOnline
                                    ? KHERJAColor.success : KHERJAColor.secondaryGray)
                        }
                    }
                    .bubuEntrance(index: 0, appeared: appeared)
                    ForEach(zones, id: \.self) { zone in
                        BubuCard {
                            HStack {
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(zone).font(BubuType.body).bold()
                                    Text(L("bubu.ai.demand.no_data")).font(BubuType.subheadline)
                                        .foregroundStyle(.secondary)
                                }
                                Spacer()
                                Image(systemName: "mappin.and.ellipse")
                                    .foregroundStyle(KHERJAColor.royalBlue)
                            }
                        }
                    }
                    .bubuEntrance(index: 1, appeared: appeared)
                    BubuCard {
                        VStack(alignment: .leading, spacing: BubuSpacing.inner) {
                            HStack(spacing: BubuSpacing.inner) {
                                Image(systemName: "wifi.slash")
                                    .foregroundStyle(KHERJAColor.warning)
                                Text(L("bubu.ai.demand.unavailable")).font(BubuType.section)
                            }
                            Text(L("bubu.ai.demand.unavailable_body"))
                                .font(BubuType.subheadline).foregroundStyle(.secondary)
                        }
                    }
                    .bubuEntrance(index: 2, appeared: appeared)
                    if appState.role == .rider {
                        BubuPrimaryButton(label: L("bubu.ai.demand.prepare_ride")) {
                            showChat = true
                        }
                        .bubuEntrance(index: 3, appeared: appeared)
                        BubuSecondaryButton(label: L("bubu.ai.demand.book_manually")) {
                            showBookRide = true
                        }
                        .bubuEntrance(index: 4, appeared: appeared)
                    }
                    Text(L("bubu.ai.demand.privacy")).font(.footnote)
                        .foregroundStyle(.secondary).multilineTextAlignment(.center)
                    Spacer()
                }
                .padding(BubuSpacing.screen)
            }
            .bubuScreenBackground()
            .navigationTitle(L("bubu.ai.demand.title"))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Button(L("bubu.chat.close")) { dismiss() }
                }
            }
            .onAppear { appeared = true }
            .sheet(isPresented: $showChat) {
                BubuChatView(language: settings.language)
            }
            .sheet(isPresented: $showBookRide) {
                BookRideView()
                    .environmentObject(bookRideVM)
            }
        }
    }
}

/// AI04 — BUBU AI Voice & Fallback States (Stitch).
///
/// Honest version: voice input has NO backend — there is no listening
/// UI, no fake transcription and nothing is recorded. The mic opens
/// this screen, which states that plainly and offers typing instead.
/// The other two states are the real ones from the chat: the empty
/// conversation and the assistant-unavailable state, each with its real
/// action (open the chat, which auto-retries pending messages, or book
/// manually with the real Book Ride sheet).
struct BubuVoiceStatesView: View {
    @EnvironmentObject private var appState: AppState
    @EnvironmentObject private var settings: SettingsViewModel
    @Environment(\.dismiss) private var dismiss
    @State private var showChat = false
    @State private var showBookRide = false
    @StateObject private var bookRideVM = PassengerViewModel()
    @State private var appeared = false

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: BubuSpacing.cardGap) {
                    OfflineBanner()
                    BubuCard {
                        VStack(spacing: BubuSpacing.inner) {
                            Image(systemName: "mic.slash.fill")
                                .font(.system(size: 36))
                                .foregroundStyle(KHERJAColor.royalBlue)
                            Text(L("bubu.ai.voice.title")).font(BubuType.screenTitle)
                                .multilineTextAlignment(.center)
                            Text(L("bubu.ai.voice.unavailable_body"))
                                .font(BubuType.subheadline).foregroundStyle(.secondary)
                                .multilineTextAlignment(.center)
                            BubuSecondaryButton(label: L("bubu.ai.voice.type_instead")) {
                                showChat = true
                            }
                        }
                        .frame(maxWidth: .infinity)
                    }
                    .bubuEntrance(index: 0, appeared: appeared)
                    BubuCard {
                        VStack(alignment: .leading, spacing: BubuSpacing.inner) {
                            HStack(spacing: BubuSpacing.inner) {
                                Image(systemName: "bubble.left.and.bubble.right")
                                    .foregroundStyle(KHERJAColor.royalBlue)
                                Text(L("bubu.ai.voice.empty_title")).font(BubuType.section)
                            }
                            Text(L("bubu.ai.voice.empty_body")).font(BubuType.subheadline)
                                .foregroundStyle(.secondary)
                            BubuSecondaryButton(label: L("bubu.ai.voice.start_chat")) {
                                showChat = true
                            }
                        }
                    }
                    .bubuEntrance(index: 1, appeared: appeared)
                    BubuCard {
                        VStack(alignment: .leading, spacing: BubuSpacing.inner) {
                            HStack(spacing: BubuSpacing.inner) {
                                Image(systemName: "exclamationmark.triangle.fill")
                                    .foregroundStyle(KHERJAColor.burgundy)
                                Text(L("bubu.ai.voice.down_title")).font(BubuType.section)
                            }
                            Text(L("bubu.ai.voice.down_body")).font(BubuType.subheadline)
                                .foregroundStyle(.secondary)
                            HStack(spacing: BubuSpacing.inner) {
                                BubuSecondaryButton(label: L("bubu.ai.voice.retry")) {
                                    showChat = true
                                }
                                if appState.role == .rider {
                                    BubuSecondaryButton(label: L("bubu.ai.voice.book_manually")) {
                                        showBookRide = true
                                    }
                                }
                            }
                        }
                    }
                    .bubuEntrance(index: 2, appeared: appeared)
                    Spacer()
                }
                .padding(BubuSpacing.screen)
            }
            .bubuScreenBackground()
            .navigationTitle(L("bubu.ai.voice.title"))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Button(L("bubu.chat.close")) { dismiss() }
                }
            }
            .onAppear { appeared = true }
            .sheet(isPresented: $showChat) {
                BubuChatView(language: settings.language)
            }
            .sheet(isPresented: $showBookRide) {
                BookRideView()
                    .environmentObject(bookRideVM)
            }
        }
    }
}
