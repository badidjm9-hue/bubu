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
                OfflineBanner()
                chatScroll
                quickChips
                if let error = vm.errorMessage {
                    Text(error).font(.footnote).foregroundStyle(BubuColor.burgundy)
                        .padding(.horizontal).padding(.top, 4)
                }
                inputBar
            } }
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
                ToolbarItem(placement: .topBarTrailing) {
                    Button { dismiss() } label: {
                        Image(systemName: "xmark.circle.fill").foregroundStyle(.secondary)
                    }
                    .accessibilityLabel(L("bubu.chat.close"))
                }
            }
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
                    }
                    if vm.isTyping {
                        typingRow.id("typing")
                    }
                    if vm.hasPending {
                        Button(L("bubu.chat.retry")) {
                            Task { await vm.retryPending() }
                        }
                        .buttonStyle(.bordered)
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
                        item.role == .user ? BubuColor.blue : BubuColor.lightBlue,
                        in: RoundedRectangle(cornerRadius: 16))
                    .foregroundStyle(item.role == .user ? .white : .primary)
                if item.isOfflineCached {
                    Label(L("bubu.chat.offline_cached"), systemImage: "wifi.slash")
                        .font(.caption2).foregroundStyle(.secondary)
                }
                if item.isPending {
                    Label(L("sync.pending"), systemImage: "clock.arrow.2.circlepath")
                        .font(.caption2).foregroundStyle(.orange)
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
                    Button(L(key)) { vm.sendChip(key) }
                        .buttonStyle(.bordered)
                        .controlSize(.small)
                        .kherjaMinTouchTarget()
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
                .lineLimit(1...4)
                .padding(12)
                .background(RoundedRectangle(cornerRadius: BubuRadius.input, style: .continuous).fill(Color.white.opacity(0.8)))
                .submitLabel(.send)
                .onSubmit { vm.sendInput() }
            BubuButton(L("bubu.chat.send"), enabled: vm.canSend, height: 48) { vm.sendInput() }
                .frame(width: 110)
                .accessibilityLabel(L("bubu.chat.send"))
                .accessibilityHint(L("bubu.chat.placeholder"))
        }
        .padding()
    }

    private var typingRow: some View {
        HStack(alignment: .bottom, spacing: 8) {
            Image("BUBU").resizable().scaledToFit().frame(width: 32, height: 32)
                .clipShape(Circle())
            TypingDots(animationsAllowed: settings.animationsAllowed)
                .padding(.horizontal, 12).padding(.vertical, 10)
                .background(BubuColor.lightBlue, in: RoundedRectangle(cornerRadius: 16))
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
                Button(action.label) { onTap(action) }
                    .buttonStyle(.bordered)
                    .controlSize(.small)
                    .kherjaMinTouchTarget()
                    .tint(BubuColor.blue)
            }
        }
    }
}
