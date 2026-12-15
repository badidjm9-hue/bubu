import SwiftUI
import Combine
import UIKit

// BUBU AI chat (passenger app): consent -> chat (bubbles, processing indicator, server confirm card), history, voice.
// Entry gate: the caller shows this ONLY when `capabilities.bubu_ai == true` (AppCapabilities.aiEnabled, strict).
// NOT VERIFIED: never compiled against the SDK, never rendered, never run against a backend / Gemini / microphone.

@MainActor
struct AIFlowView: View {
    @EnvironmentObject private var settings: SettingsViewModel
    @Environment(\.dismiss) private var dismiss
    @StateObject private var vm: AIChatViewModel
    @State private var showHistory = false
    @State private var showPrivacy = false
    private let ticker = Timer.publish(every: 15, on: .main, in: .common).autoconnect()

    init(language: String, capabilityOn: Bool) {
        _vm = StateObject(wrappedValue: AIChatViewModel(lang: { language }, capabilityOn: { capabilityOn }))
    }

    var body: some View {
        ZStack {
            AIStageBackground()
            VStack(spacing: 0) {
                header
                OfflineBanner().padding(.horizontal, BubuSpace.screen)
                content
            }
        }
        .task { vm.open() }
        .onDisappear { vm.shutdown() }
        .onReceive(ticker) { _ in vm.tick() }
        .sheet(isPresented: $showHistory) {
            AIHistorySheet(vm: vm) { id in
                showHistory = false
                vm.openConversation(id)
            }
            .environmentObject(settings)
        }
        .sheet(isPresented: $showPrivacy) {
            NavigationStack { PrivacyConsentView(requireAcceptance: false, onDismiss: { showPrivacy = false }) }
                .environmentObject(settings)
        }
    }

    /// Board "BUBU AI" header on the white top light: lavender back circle, Space Mono eyebrow, history / new chat.
    private var header: some View {
        HStack(spacing: 8) {
            BubuCircleButton("arrow_back", style: .lavender, mirror: true, accessibilityText: L("ai.back")) { dismiss() }
            Spacer(minLength: 4)
            VStack(spacing: 2) {
                BubuEyebrow(L("ai.title"), color: BubuColor.stageDeep)
                Text(L("ai.subtitle")).bubuText(.caption).lineLimit(1)
            }
            Spacer(minLength: 4)
            if vm.s.gate == .ready {
                BubuCircleButton("history", style: .lavender, size: 38, accessibilityText: L("ai.history")) {
                    vm.loadHistory()
                    showHistory = true
                }
                BubuCircleButton("add", style: .lavender, size: 38, accessibilityText: L("ai.new_chat")) {
                    vm.newConversation()
                }
            } else {
                Color.clear.frame(width: 44, height: 44)
            }
        }
        .padding(.horizontal, BubuSpace.screen)
        .padding(.vertical, 8)
    }

    @ViewBuilder private var content: some View {
        switch vm.s.gate {
        case .loading:
            VStack(spacing: 12) { SkeletonCard(lines: 2); SkeletonCard(lines: 3) }
                .padding(BubuSpace.screen)
            Spacer()
        case .unavailable:
            Spacer()
            // White working card so the state text reads on the deep stage.
            GlassCard(strong: true) {
                EmptyState(title: L("ai.unavailable_title"), message: L("ai.unavailable_body"), illustration: "empty_box")
            }
            .padding(BubuSpace.screen)
            Spacer()
        case .offline:
            Spacer()
            GlassCard(strong: true) {
                EmptyState(title: L("ai.offline_title"), message: L("ai.offline_body"),
                           actionTitle: L("ai.try_again"), action: { vm.open() }, illustration: "error_cloud")
            }
            .padding(BubuSpace.screen)
            Spacer()
        case .consent:
            AIConsentView(busy: vm.s.consentBusy, error: vm.s.consentError,
                          onAccept: { vm.acceptConsent() },
                          onPrivacy: { showPrivacy = true },
                          onNotNow: { dismiss() })
        case .ready:
            AIChatBody(vm: vm)
        }
    }
}

// MARK: - Consent (shown before first use; nothing is sent to the assistant before the user agrees)

struct AIConsentView: View {
    let busy: Bool
    let error: AIFailure?
    let onAccept: () -> Void
    let onPrivacy: () -> Void
    let onNotNow: () -> Void

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                GlassCard(strong: true) {
                    VStack(alignment: .leading, spacing: 12) {
                        AIAvatar(size: 48)
                        Text(L("ai.consent_title")).bubuText(.title)
                        Text(L("ai.consent_body")).bubuText(.body, color: BubuColor.textSecondary)
                        ForEach(["ai.consent_p1", "ai.consent_p2", "ai.consent_p3"], id: \.self) { key in
                            HStack(alignment: .top, spacing: 8) {
                                BubuIcon("check_circle", size: 20, tint: BubuColor.success, filled: true)
                                Text(L(key)).bubuText(.bodySm)
                            }
                        }
                    }
                }
                .bubuSheetUp()
                if let error {
                    // A moved policy version re-reads the new one; the sentence says so.
                    BubuNoticeBanner(text: error == .consentMismatch ? L("ai.consent_changed") : error.localized,
                                     status: .danger, icon: "warning")
                }
                BubuButton(L("ai.consent_accept"), loading: busy, action: onAccept)
                BubuButton(L("ai.consent_privacy"), style: .white, leadingIcon: "privacy_tip", height: 48, action: onPrivacy)
                BubuTextButton(L("ai.consent_not_now"), color: .white, action: onNotNow)
                    .frame(maxWidth: .infinity)
            }
            .padding(BubuSpace.screen)
        }
    }
}

// MARK: - Chat body

@MainActor
struct AIChatBody: View {
    @ObservedObject var vm: AIChatViewModel
    @EnvironmentObject private var settings: SettingsViewModel
    @FocusState private var inputFocused: Bool
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    private let chips = ["ai.chip_book", "ai.chip_upcoming", "ai.chip_estimate", "ai.chip_routine"]

    var body: some View {
        VStack(spacing: 0) {
            messages
            if let sec = vm.s.rateSeconds {
                BubuNoticeBanner(text: String(format: L("ai.err_rate"), sec), status: .warning, icon: "timer")
                    .padding(.horizontal, BubuSpace.screen)
            } else if let err = vm.s.error {
                AIFailureBanner(failure: err, onDismiss: { vm.dismissError() })
                    .padding(.horizontal, BubuSpace.screen)
            }
            if vm.s.voiceMode { AIVoicePanel(vm: vm) } else { inputBar }
        }
    }

    private var messages: some View {
        ScrollViewReader { proxy in
            ScrollView {
                LazyVStack(alignment: .leading, spacing: 12) {
                    if vm.s.loadingConversation {
                        SkeletonCard(lines: 2); SkeletonCard(lines: 3)
                    } else if vm.s.messages.isEmpty {
                        greeting
                    }
                    ForEach(vm.s.messages) { msg in
                        VStack(alignment: .leading, spacing: 8) {
                            AIBubble(msg: msg, showSpeaker: vm.voiceAvailable,
                                     onSpeak: { vm.speak(msg.id) }, onRetry: { vm.retry(msg.id) })
                            if let p = msg.pending {
                                AIPendingCard(pending: p, fallbackText: msg.text,
                                              onConfirm: { vm.confirm(msg.id) },
                                              onChange: { vm.change(msg.id, prefix: L("ai.change_prefix")) },
                                              onCancel: { vm.cancelAction(msg.id) })
                                    .padding(.leading, 40)
                            }
                        }
                        .id(msg.id)
                        .transition(BubuMotionKit.listItem)
                    }
                    if vm.s.sending { processing.id("typing") }
                }
                .padding(BubuSpace.screen)
                .animation(reduceMotion ? nil : BubuMotionKit.surfaceIn, value: vm.s.messages.count)
            }
            .scrollDismissesKeyboard(.interactively)
            .onChange(of: vm.s.messages.count) { _, _ in
                if let last = vm.s.messages.last { withAnimation(reduceMotion ? nil : BubuMotionKit.state) { proxy.scrollTo(last.id, anchor: .bottom) } }
            }
            .onChange(of: vm.s.sending) { _, sending in
                if sending { withAnimation(reduceMotion ? nil : BubuMotionKit.state) { proxy.scrollTo("typing", anchor: .bottom) } }
            }
        }
    }

    /// Board "Posez votre question.": deep spark disc with a lilac halo, the lilac display title, the greeting,
    /// then the suggestions as translucent stage rows with a white "+" circle (they send at once, as before).
    private var greeting: some View {
        VStack(spacing: 12) {
            ZStack {
                Circle().fill(BubuColor.lilac.opacity(0.25)).frame(width: 74, height: 74)
                Circle().fill(BubuColor.stageDeep).frame(width: 58, height: 58)
                BubuIcon("auto_awesome", size: 28, tint: BubuColor.lilac)
            }
            .padding(.top, 36)
            .bubuPopIn()
            BubuDisplayTitle(line1: L("stage.ai.ask1"), line2: L("stage.ai.ask2"), size: 36, color: BubuColor.lilac,
                             accent: BubuColor.lilac, alignment: .center)
                .frame(maxWidth: .infinity)
                .bubuEnter(0)
            Text(L("ai.greeting"))
                .bubuText(.body, color: BubuColor.lavender)
                .multilineTextAlignment(.center)
                .padding(.horizontal, 8)
                .bubuEnter(1)
            VStack(spacing: 12) {
                ForEach(Array(chips.enumerated()), id: \.element) { index, key in
                    Button {
                        vm.setInput(L(key))
                        vm.sendInput()
                    } label: {
                        HStack(spacing: 12) {
                            Text(L(key))
                                .font(BubuFont.font(size: 17, weight: 600, arabic: false))
                                .foregroundColor(.white)
                                .multilineTextAlignment(.leading)
                                .frame(maxWidth: .infinity, alignment: .leading)
                            ZStack {
                                Circle().fill(Color.white)
                                BubuIcon("add", size: 16, tint: BubuColor.stageDeep)
                            }
                            .frame(width: 32, height: 32)
                        }
                        .padding(.leading, 20)
                        .padding(.trailing, 18)
                        .padding(.vertical, 16)
                        .bubuStageGlass(RoundedRectangle(cornerRadius: 24, style: .continuous), opacity: 0.18)
                        .contentShape(RoundedRectangle(cornerRadius: 24, style: .continuous))
                    }
                    .buttonStyle(BubuPressStyle())
                    .disabled(!vm.s.canSend)
                    .bubuEnter(2 + index)
                }
            }
            .padding(.top, 12)
        }
    }

    /// Processing indicator: dots + sentence, announced to VoiceOver.
    private var processing: some View {
        HStack(alignment: .bottom, spacing: 8) {
            AIAvatar()
            HStack(spacing: 8) {
                AITypingDots()
                Text(L("ai.thinking")).bubuText(.bodySm, color: BubuColor.textSecondary)
            }
            .padding(.horizontal, 12).padding(.vertical, 10)
            .background(Color.white, in: RoundedRectangle(cornerRadius: 20, style: .continuous))
            Spacer()
        }
        .accessibilityElement(children: .combine)
        .accessibilityLabel(L("ai.thinking"))
        .accessibilityAddTraits(.updatesFrequently)
    }

    /// Board composer: translucent surround, white field with the lilac ring (grows on focus), deep send circle.
    private var inputBar: some View {
        HStack(spacing: 10) {
            TextField("", text: Binding(get: { vm.s.input }, set: { vm.setInput($0) }),
                      prompt: Text(L("ai.placeholder")).foregroundColor(BubuColor.textSecondary), axis: .vertical)
                .bubuText(.bodyLg, color: BubuColor.ink)
                .lineLimit(1...4)
                .focused($inputFocused)
                .submitLabel(.send)
                .onSubmit { vm.sendInput() }
            if vm.voiceAvailable && vm.s.input.isEmpty {
                Button { vm.setVoiceMode(true) } label: {
                    ZStack {
                        Circle().fill(BubuColor.lavender)
                        BubuIcon("mic", size: 20, tint: BubuColor.stageDeep)
                    }
                    .frame(width: 42, height: 42)
                    .frame(minWidth: 44, minHeight: 44)
                }
                .buttonStyle(BubuPressStyle())
                .accessibilityLabel(L("ai.mic"))
            }
            Button { vm.sendInput() } label: {
                ZStack {
                    Circle().fill(vm.s.canSend && !vm.s.input.trimmingCharacters(in: .whitespaces).isEmpty
                                  ? BubuColor.stageDeep : BubuColor.lilac)
                    BubuIcon("arrow_upward", size: 20, tint: .white)
                }
                .frame(width: 42, height: 42)
                .frame(minWidth: 44, minHeight: 44)
            }
            .buttonStyle(BubuPressStyle())
            .disabled(!vm.s.canSend || vm.s.input.trimmingCharacters(in: .whitespaces).isEmpty)
            .accessibilityLabel(L("ai.send"))
        }
        .padding(.leading, 16)
        .padding(.trailing, 6)
        .padding(.vertical, 6)
        .background(RoundedRectangle(cornerRadius: 16, style: .continuous).fill(Color.white))
        .bubuComposerGlow(radius: 16, focused: inputFocused)
        .padding(10)
        .bubuStageGlass(RoundedRectangle(cornerRadius: 24, style: .continuous), opacity: 0.16)
        .padding(.horizontal, BubuSpace.screen)
        .padding(.bottom, 12)
    }
}

// MARK: - Voice panel (push-to-talk + continuous live mode with barge-in; the transcript is reviewed before anything is sent)

@MainActor
struct AIVoicePanel: View {
    @ObservedObject var vm: AIChatViewModel

    private var phaseText: String {
        switch vm.s.voice.phase {
        case .idle: return L("ai.voice_idle")
        case .listening: return L("ai.voice_listening")
        case .review: return L("ai.voice_review")
        case .sending: return L("ai.voice_sending")
        case .speaking: return L("ai.voice_speaking")
        }
    }

    var body: some View {
        let voice = vm.s.voice
        GlassCard(strong: true, radius: BubuRadius.sheet, padding: 14) {
            VStack(spacing: 10) {
                Text(phaseText).bubuText(.label, color: BubuColor.textSecondary)
                    .accessibilityAddTraits(.updatesFrequently)
                Button { vm.micTapped() } label: { AIOrb(phase: voice.phase) }
                    .buttonStyle(BubuPressStyle())
                    .accessibilityLabel(voice.phase == .listening ? L("ai.stop_speaking") : L("ai.mic"))
                    .disabled(voice.phase == .sending || voice.phase == .review)
                if voice.phase == .listening && !voice.partial.isEmpty {
                    Text(voice.partial).bubuText(.body).multilineTextAlignment(.center)
                }
                if voice.phase == .review || voice.phase == .sending { review }
                if let key = voice.problem.messageKey {
                    VStack(spacing: 4) {
                        BubuNoticeBanner(text: L(key), status: .warning, icon: "warning")
                        if voice.problem == .noPermission {
                            BubuTextButton(L("ai.open_settings")) {
                                if let url = URL(string: UIApplication.openSettingsURLString) { UIApplication.shared.open(url) }
                            }
                        }
                    }
                }
                Toggle(isOn: Binding(get: { voice.live }, set: { vm.setLive($0) })) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(L("ai.voice_live")).bubuText(.label)
                        Text(L("ai.voice_live_hint")).bubuText(.caption)
                    }
                }
                .tint(BubuColor.navy)
                .frame(minHeight: 44)
                Text(L("ai.voice_confirm_tap")).bubuText(.caption).multilineTextAlignment(.center)
                BubuButton(L("ai.voice_to_text"), style: .ghost, leadingIcon: "edit", height: 48) { vm.setVoiceMode(false) }
            }
        }
        .padding(.horizontal, BubuSpace.screen)
        .padding(.bottom, 8)
        .bubuSheetUp()
    }

    /// Editable transcript: nothing is sent until the user taps Send (or the live timer fires after the visible delay).
    private var review: some View {
        VStack(spacing: 8) {
            if vm.s.voice.live && vm.s.voice.phase == .review {
                Text(L("ai.voice_review_live")).bubuText(.caption).multilineTextAlignment(.center)
            }
            TextField(L("ai.placeholder"), text: Binding(get: { vm.s.voice.review }, set: { vm.editReview($0) }), axis: .vertical)
                .bubuText(.body)
                .lineLimit(1...4)
                .padding(12)
                .background(RoundedRectangle(cornerRadius: BubuRadius.md, style: .continuous).fill(BubuColor.lightBlue.opacity(0.55)))
                .disabled(vm.s.voice.phase == .sending)
            HStack(spacing: 8) {
                BubuButton(L("ai.voice_discard"), style: .glass, enabled: vm.s.voice.phase == .review, height: 48) { vm.discardReview() }
                BubuButton(L("ai.send"), enabled: vm.s.voice.phase == .review, loading: vm.s.voice.phase == .sending,
                           height: 48) { vm.sendReview() }
            }
        }
    }
}

// MARK: - History (new / open / delete one / delete all)

@MainActor
struct AIHistorySheet: View {
    @ObservedObject var vm: AIChatViewModel
    let onPick: (String) -> Void
    @State private var deleteId: String?
    @State private var showDelete = false
    @State private var showDeleteAll = false

    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            HStack {
                Text(L("ai.hist_title")).bubuText(.title)
                Spacer()
                if !vm.s.history.isEmpty {
                    BubuTextButton(L("ai.delete_all"), color: BubuColor.burgundy) { showDeleteAll = true }
                }
            }
            if let err = vm.s.historyError { AIFailureBanner(failure: err) }
            ScrollView {
                VStack(spacing: 10) {
                    if vm.s.historyLoading { SkeletonList(count: 3) }
                    else if vm.s.history.isEmpty && vm.s.historyError == nil {
                        EmptyState(title: L("ai.hist_empty"), message: L("ai.hist_empty_body"), illustration: "empty_box")
                    }
                    ForEach(vm.s.history) { c in
                        GlassCard(padding: 12) {
                            HStack(spacing: 8) {
                                Button { onPick(c.id) } label: {
                                    VStack(alignment: .leading, spacing: 2) {
                                        Text((c.title ?? "").isEmpty ? L("ai.untitled") : (c.title ?? "")).bubuText(.label).lineLimit(1)
                                        Text(BubuServerDate.short(c.updatedAt)).bubuText(.bodySm)
                                    }
                                    .frame(maxWidth: .infinity, alignment: .leading)
                                    .frame(minHeight: 44)
                                    .contentShape(Rectangle())
                                }
                                .buttonStyle(BubuPressStyle())
                                Button { deleteId = c.id; showDelete = true } label: {
                                    BubuIcon("delete", size: 22, tint: BubuColor.burgundy).frame(width: 44, height: 44)
                                }
                                .buttonStyle(BubuPressStyle())
                                .accessibilityLabel(L("ai.delete"))
                            }
                        }
                    }
                }
            }
        }
        .padding(.horizontal, BubuSpace.screen)
        .padding(.top, 24)
        .padding(.bottom, 24)
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .top)
        .presentationDetents([.medium, .large])
        .presentationDragIndicator(.visible)
        .presentationCornerRadius(32)
        .presentationBackground(Color.white)
        .bubuDialog(isPresented: $showDelete, title: L("ai.delete_title"), message: L("ai.delete_body"), icon: "delete",
                    confirmTitle: L("ai.delete"), dismissTitle: L("ai.cancel"), destructive: true) {
            if let id = deleteId { vm.deleteConversation(id) }
        }
        .bubuDialog(isPresented: $showDeleteAll, title: L("ai.delete_all_title"), message: L("ai.delete_body"), icon: "delete",
                    confirmTitle: L("ai.delete_all"), dismissTitle: L("ai.cancel"), destructive: true) { vm.deleteAll() }
    }
}

/// Floating entry button (passenger only, shown only when `bubu_ai == true`). >= 56 pt target.
/// Purple stage: deep disc with the lilac spark circle (the home tab uses the wider BubuAICapsule).
struct AIFab: View {
    let onTap: () -> Void
    var body: some View {
        Button(action: onTap) {
            ZStack {
                Circle().fill(BubuColor.stageDeep)
                    .overlay(Circle().strokeBorder(Color.white.opacity(0.18), lineWidth: 1))
                    .shadow(color: BubuColor.stageDeep.opacity(0.45), radius: 13, x: 0, y: 12)
                Circle().fill(BubuColor.lilac).frame(width: 36, height: 36)
                BubuIcon("auto_awesome", size: 18, tint: BubuColor.stageDeep)
            }
            .frame(width: 56, height: 56)
        }
        .buttonStyle(BubuPressStyle())
        .accessibilityLabel(L("ai.fab"))
    }
}

/// BUBU AI stage (board screen 10): deep purple scene whose top fades from white through lavender and lilac,
/// with a lilac band of light under the header and the electric glow low on the trailing side.
struct AIStageBackground: View {
    var body: some View {
        ZStack(alignment: .top) {
            BubuStageBackground(floorLight: false)
            LinearGradient(stops: [.init(color: .white, location: 0),
                                   .init(color: BubuColor.lavender, location: 0.42),
                                   .init(color: BubuColor.lilac.opacity(0.35), location: 0.75),
                                   .init(color: BubuColor.stageDeep.opacity(0), location: 1)],
                           startPoint: .top, endPoint: .bottom)
                .frame(height: 220)
                .ignoresSafeArea(edges: .top)
            Ellipse()
                .fill(RadialGradient(colors: [BubuColor.lilac.opacity(0.6), BubuColor.lilac.opacity(0)],
                                     center: .center, startRadius: 0, endRadius: 220))
                .frame(height: 90)
                .padding(.horizontal, -60)
                .offset(y: 120)
        }
        .allowsHitTesting(false)
        .accessibilityHidden(true)
    }
}
