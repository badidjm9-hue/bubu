import Combine
import Foundation

/// BUBU AI chat (`POST /bubu/chat`, `GET /bubu/chat/history`).
///
/// BUBU is the light-blue shy fluffy mascot: short, playful, cheerful,
/// curious and helpful lines, in the app's current language (AR/FR/EN —
/// the app has no separate Darija locale; "ar" is sent and the server may
/// still tag a Darija reply "dz", which is displayed verbatim).
///
/// Offline honesty (V1 spec, non-negotiable): when there is no
/// connectivity the app NEVER pretends the server replied. The message is
/// kept in `messages` with `isPending = true` (shown as Pending
/// Synchronization), and a canned local answer is shown clearly marked as
/// an offline / cached answer. Pending messages live in this ViewModel
/// (they are not sent through OfflineSyncService / `/sync/queue`: a chat
/// turn is not a replayable mutation — its reply only exists as the live
/// `POST /bubu/chat` response). When connectivity returns, pending
/// messages are sent in order, each with its original text, and the real
/// server reply replaces the canned answer. A manual retry button does
/// the same on demand.
@MainActor
final class BubuChatViewModel: ObservableObject {
    struct ChatItem: Identifiable, Equatable {
        enum Role { case user, bubu }
        var id = UUID()
        var role: Role
        var text: String
        /// Shown under a BUBU reply that came from local strings, not the server.
        var isOfflineCached = false
        /// A user message not yet accepted by the server.
        var isPending = false
        var ticketId: String?
        var actions: [BubuChatAction] = []
    }

    @Published private(set) var messages: [ChatItem] = []
    @Published var inputText = ""
    @Published private(set) var isTyping = false
    @Published private(set) var isLoadingHistory = false
    @Published var errorMessage: String?

    /// HTTP 429 state (Phase 5): seconds left before BUBU may be messaged
    /// again, from the server's `details.retry_after_seconds`. While set,
    /// `canSend` is false — the user cannot send into the rate limit.
    @Published private(set) var rateLimitSecondsRemaining: Int?
    var isRateLimited: Bool { (rateLimitSecondsRemaining ?? 0) > 0 }
    private var rateLimitTask: Task<Void, Never>?

    /// Quick-action chips. Tapping one sends its text as the user message.
    static let quickChips = [
        "bubu.chat.chip_book_ride",
        "bubu.chat.chip_negotiate",
        "bubu.chat.chip_track_parcel",
        "bubu.chat.chip_offline",
        "bubu.chat.chip_support",
    ]

    var hasPending: Bool { messages.contains { $0.isPending } }
    var canSend: Bool {
        !inputText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
            && !isTyping && !isRateLimited
    }

    private let api = APIClient.shared
    private let language: Language
    private let rideId: String?
    private let parcelId: String?
    private var cancellables = Set<AnyCancellable>()
    private var historyLoaded = false

    init(language: Language, rideId: String? = nil, parcelId: String? = nil) {
        self.language = language
        self.rideId = rideId
        self.parcelId = parcelId
        // Local greeting — BUBU's signature "BUBU!" hello. It is not a
        // server reply and is never presented as one.
        messages.append(ChatItem(role: .bubu, text: L("bubu.chat.greeting")))
        // Retry pending messages as soon as connectivity comes back.
        NetworkMonitor.shared.$isOnline
            .dropFirst()
            .sink { [weak self] online in
                guard let self else { return }
                if online { Task { await self.retryPending() } }
            }
            .store(in: &cancellables)
    }

    /// Loads past turns (oldest first) once, when the chat is opened.
    /// Offline there is no history to load: the greeting stays on its own
    /// and nothing is invented.
    func loadHistory() async {
        guard !historyLoaded, NetworkMonitor.shared.isOnline else { return }
        isLoadingHistory = true
        defer { isLoadingHistory = false }
        do {
            let history = try await api.bubuHistory()
            // Only mark loaded on success — a failed load retries next open.
            historyLoaded = true
            guard !history.isEmpty else { return }
            let items = history.map { row in
                ChatItem(role: row.role == .user ? .user : .bubu, text: row.message,
                         ticketId: row.ticketId)
            }
            // Keep the local greeting first, then the real history.
            messages.append(contentsOf: items)
        } catch {
            // History is a nice-to-have; a failed load must not block chatting.
            errorMessage = error.localizedDescription
        }
    }

    func sendInput() {
        // Rate-limited: keep the typed text (send() would drop it) so the
        // user can send it once the countdown ends.
        guard !isRateLimited else { return }
        let text = inputText.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !text.isEmpty else { return }
        inputText = ""
        Task { await send(text) }
    }

    func sendChip(_ key: String) {
        Task { await send(L(key)) }
    }

    func sendAction(_ action: BubuChatAction) {
        Task { await send(action.label, rideId: action.rideId, parcelId: action.parcelId) }
    }

    /// Sends one message. Online: the server reply is appended. Offline (or
    /// a send that fails with `.offline`): the user message is kept Pending
    /// and a clearly-marked cached answer is shown instead.
    func send(_ text: String, rideId: String? = nil, parcelId: String? = nil) async {
        guard !isTyping, !isRateLimited else { return }
        errorMessage = nil
        let userItem = ChatItem(role: .user, text: text)
        messages.append(userItem)
        let userIndex = messages.count - 1

        guard NetworkMonitor.shared.isOnline else {
            markPending(at: userIndex)
            appendOfflineAnswer()
            return
        }
        isTyping = true
        defer { isTyping = false }
        do {
            let response = try await api.bubuChat(
                message: text, language: language,
                rideId: rideId ?? self.rideId, parcelId: parcelId ?? self.parcelId)
            messages.append(ChatItem(role: .bubu, text: response.reply,
                                     ticketId: response.ticketId, actions: response.actions))
        } catch let error as APIError {
            if case .rateLimited(_, let retryAfter) = error {
                // Real HTTP 429 (Phase 4 contract): NOT offline, so the
                // message is NOT marked Pending — it was refused, not lost.
                // Sending stays disabled until the countdown ends.
                startRateLimitCountdown(seconds: retryAfter ?? 60)
            } else if error == .offline {
                markPending(at: userIndex)
                appendOfflineAnswer()
            } else {
                errorMessage = error.localizedDescription
            }
        } catch {
            errorMessage = error.localizedDescription
        }
    }

    /// Sends every pending message in order and appends the real replies.
    /// Called automatically on reconnect and from the retry button.
    func retryPending() async {
        guard NetworkMonitor.shared.isOnline, hasPending, !isTyping, !isRateLimited else { return }
        errorMessage = nil
        isTyping = true
        defer { isTyping = false }
        // Snapshot the pending ids in display order; indexes shift as
        // replies are appended, so match by id.
        let pendingIds = messages.filter { $0.isPending }.map(\.id)
        for id in pendingIds {
            guard let index = messages.firstIndex(where: { $0.id == id }),
                  let text = messages[safe: index]?.text else { continue }
            do {
                let response = try await api.bubuChat(
                    message: text, language: language, rideId: rideId, parcelId: parcelId)
                messages[index].isPending = false
                removeOfflineAnswer(after: index)
                messages.append(ChatItem(role: .bubu, text: response.reply,
                                         ticketId: response.ticketId, actions: response.actions))
            } catch {
                // A 429 here also starts the countdown (and stops the loop:
                // further pending messages would be refused too).
                if let apiError = error as? APIError,
                   case .rateLimited(_, let retryAfter) = apiError {
                    startRateLimitCountdown(seconds: retryAfter ?? 60)
                } else if let error = error as? APIError, error != .offline {
                    errorMessage = error.localizedDescription
                }
                break
            }
        }
    }

    private func markPending(at index: Int) {
        guard messages.indices.contains(index) else { return }
        messages[index].isPending = true
    }

    /// Starts (or restarts) the 429 countdown: sending is disabled and the
    /// friendly localised message counts down once a second. When it hits
    /// zero the message is cleared and sending re-enables. A new 429
    /// cancels the previous countdown and starts a fresh one.
    func startRateLimitCountdown(seconds: Int) {
        rateLimitTask?.cancel()
        let total = max(1, seconds)
        rateLimitSecondsRemaining = total
        errorMessage = rateLimitMessage(seconds: total)
        rateLimitTask = Task { [weak self] in
            guard let self else { return }
            var remaining = total
            while remaining > 0 {
                do {
                    try await Task.sleep(nanoseconds: 1_000_000_000)
                } catch { return } // Cancelled by a newer 429 (or deinit).
                guard !Task.isCancelled else { return }
                remaining -= 1
                rateLimitSecondsRemaining = remaining > 0 ? remaining : nil
                if remaining > 0 {
                    errorMessage = rateLimitMessage(seconds: remaining)
                } else if errorMessage == rateLimitMessage(seconds: 1) {
                    errorMessage = nil
                }
            }
        }
    }

    private func rateLimitMessage(seconds: Int) -> String {
        String(format: L("bubu.chat.rate_limited"), seconds)
    }

    /// The canned local answer, always labelled as offline/cached — never
    /// presented as a server reply.
    private func appendOfflineAnswer() {
        messages.append(ChatItem(role: .bubu, text: L("bubu.chat.offline_reply"),
                                 isOfflineCached: true))
    }

    /// Drops the canned answer that directly followed a now-confirmed
    /// pending message, so the real reply takes its place.
    private func removeOfflineAnswer(after index: Int) {
        let next = index + 1
        guard messages.indices.contains(next),
              messages[next].isOfflineCached else { return }
        messages.remove(at: next)
    }
}

private extension Array {
    subscript(safe index: Int) -> Element? {
        indices.contains(index) ? self[index] : nil
    }
}

extension APIError: Equatable {
    static func == (lhs: APIError, rhs: APIError) -> Bool {
        switch (lhs, rhs) {
        case (.offline, .offline), (.unauthorized, .unauthorized), (.decoding, .decoding),
             (.otpExpired, .otpExpired):
            return true
        case (.server(let a), .server(let b)): return a == b
        case (.unknown(let a), .unknown(let b)): return a == b
        case (.api(let a, _, let sa, _), .api(let b, _, let sb, _)): return a == b && sa == sb
        case (.rateLimited(let a, let ar), .rateLimited(let b, let br)): return a == b && ar == br
        default: return false
        }
    }
}
