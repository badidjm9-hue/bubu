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
    @Environment(\.dismiss) private var dismiss
    @StateObject private var vm: BubuChatViewModel

    init(language: Language, rideId: String? = nil, parcelId: String? = nil) {
        _vm = StateObject(wrappedValue: BubuChatViewModel(language: language, rideId: rideId, parcelId: parcelId))
    }

    var body: some View {
        NavigationStack {
            BubuBackground { VStack(spacing: 0) {
                BubuTopBar(title: L("bubu.chat.title"), trailingIcon: "close", trailingLabel: L("bubu.chat.close"),
                           onTrailing: { dismiss() })
                OfflineBanner()
                chatScroll
                quickChips
                if let error = vm.errorMessage {
                    Text(error).bubuText(.bodySm, color: BubuColor.burgundy)
                        .padding(.horizontal).padding(.top, 4)
                }
                inputBar
            } }
            .toolbar(.hidden, for: .navigationBar)
            .task { await vm.loadHistory() }
        }
    }

    private var chatScroll: some View {
        ScrollViewReader { proxy in
            ScrollView {
                LazyVStack(alignment: .leading, spacing: 10) {
                    ForEach(vm.messages) { item in
                        messageRow(item)
                            .id(item.id)
                            .transition(BubuMotionKit.listItem)
                    }
                    if vm.isTyping {
                        typingRow.id("typing")
                    }
                    if vm.hasPending {
                        BubuButton(L("bubu.chat.retry"), style: .glass, enabled: NetworkMonitor.shared.isOnline, height: 44) {
                            Task { await vm.retryPending() }
                        }
                        .frame(maxWidth: 220)
                        .id("retry")
                    }
                }
                .padding()
                .bubuListAnimation(value: vm.messages.count)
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
                ZStack {
                    Circle().fill(BubuColor.navy)
                    BubuIcon("auto_awesome", size: 16, tint: .white)
                }
                .frame(width: 32, height: 32)
            }
            VStack(alignment: item.role == .user ? .trailing : .leading, spacing: 4) {
                Text(item.text)
                    .bubuText(.body, color: item.role == .user ? .white : BubuColor.textPrimary)
                    .padding(.horizontal, 14).padding(.vertical, 10)
                    .background(
                        RoundedRectangle(cornerRadius: 20, style: .continuous)
                            .fill(item.role == .user ? BubuColor.navy : BubuColor.card.opacity(0.9)))
                    .overlay(RoundedRectangle(cornerRadius: 20, style: .continuous)
                        .strokeBorder(item.role == .user ? Color.clear : Color.white, lineWidth: 1))
                if item.isOfflineCached {
                    HStack(spacing: 4) {
                        BubuIcon("wifi_off", size: 12, tint: BubuColor.textSecondary)
                        Text(L("bubu.chat.offline_cached")).bubuText(.labelSm, color: BubuColor.textSecondary)
                    }
                }
                if item.isPending {
                    HStack(spacing: 4) {
                        BubuIcon("sync", size: 12, tint: BubuColor.warning)
                        Text(L("sync.pending")).bubuText(.labelSm, color: BubuColor.warning)
                    }
                }
                if let ticketId = item.ticketId {
                    Text(String(format: L("bubu.chat.ticket"), ticketId))
                        .bubuText(.labelSm, color: BubuColor.textSecondary)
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
                    Button(action: { vm.sendChip(key) }) {
                        Text(L(key)).bubuText(.labelMd, color: BubuColor.onLightBlue)
                            .padding(.horizontal, 14).frame(minHeight: 44)
                            .background(Capsule().fill(Color.white.opacity(0.9)))
                            .overlay(Capsule().strokeBorder(Color.white, lineWidth: 1))
                    }
                    .buttonStyle(BubuPressStyle())
                    .disabled(vm.isTyping || vm.isRateLimited)
                }
            }
            .padding(.horizontal)
        }
        .padding(.vertical, 8)
    }

    private var inputBar: some View {
        HStack(spacing: 8) {
            TextField(L("bubu.chat.placeholder"), text: $vm.inputText, axis: .vertical)
                .bubuText(.body)
                .lineLimit(1...4)
                .padding(.horizontal, 16).padding(.vertical, 12)
                .background(Capsule().fill(Color.white.opacity(0.9)))
                .overlay(Capsule().strokeBorder(Color.white, lineWidth: 1))
                .submitLabel(.send)
                .onSubmit { vm.sendInput() }
            Button(action: { vm.sendInput() }) {
                ZStack {
                    Circle().fill(vm.canSend ? BubuColor.navy : BubuColor.textTertiary.opacity(0.5))
                    BubuIcon("arrow_upward", size: 20, tint: .white)
                }
                .frame(width: 44, height: 44)
            }
            .buttonStyle(BubuPressStyle())
            .disabled(!vm.canSend)
                .accessibilityLabel(L("bubu.chat.send"))
                .accessibilityHint(L("bubu.chat.placeholder"))
        }
        .padding()
    }

    private var typingRow: some View {
        HStack(alignment: .bottom, spacing: 8) {
            ZStack {
                Circle().fill(BubuColor.navy)
                BubuIcon("auto_awesome", size: 16, tint: .white)
            }
            .frame(width: 32, height: 32)
            TypingDots(animationsAllowed: settings.animationsAllowed)
                .padding(.horizontal, 12).padding(.vertical, 10)
                .background(Color.white.opacity(0.9), in: RoundedRectangle(cornerRadius: 20, style: .continuous))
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
                Circle().fill(BubuColor.navy).frame(width: 7, height: 7)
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
                Button(action: { onTap(action) }) {
                    Text(action.label).bubuText(.labelMd, color: BubuColor.onLightBlue)
                        .padding(.horizontal, 14).frame(minHeight: 44)
                        .background(Capsule().fill(BubuColor.lightBlue))
                }
                .buttonStyle(BubuPressStyle())
            }
        }
    }
}
