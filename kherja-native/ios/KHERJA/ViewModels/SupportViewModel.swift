import Foundation

/// Help / support tickets (`POST/GET /support/tickets`) and in-app
/// notifications (`GET /notifications`, mark-as-read). Push delivery itself
/// is a server-side placeholder (device tokens are stored, no APNs push is
/// sent yet); in-app notifications work end to end.
@MainActor
final class SupportViewModel: ObservableObject {
    @Published var tickets: [SupportTicket] = []
    @Published var notifications: [AppNotification] = []
    @Published var unreadCount = 0
    @Published var errorMessage: String?

    // New-ticket form state
    @Published var subject = ""
    @Published var category: SupportTicket.Category = .ride
    @Published var message = ""

    private let api = APIClient.shared

    var canSubmitTicket: Bool { !subject.isEmpty && !message.isEmpty }

    func refreshTickets() async {
        guard NetworkMonitor.shared.isOnline else { return }
        tickets = (try? await api.listSupportTickets()) ?? []
    }

    /// The ride/parcel this ticket is about (passed from the current
    /// ride/parcel screen when available).
    var referenceId: UUID?

    func submitTicket(referenceId: UUID? = nil) async -> Bool {
        let ref = referenceId ?? self.referenceId
        guard canSubmitTicket else { return false }
        if !NetworkMonitor.shared.isOnline {
            // Offline: queue the ticket — never claim it submitted.
            let payload: [String: JSONValue] = [
                "subject": .string(subject),
                "category": .string(category.rawValue),
                "message": .string(message),
                "reference_id": ref.map { .string($0.uuidString) } ?? .null,
            ]
            _ = OfflineSyncService.shared.enqueue(operation: .createSupportTicket, payload: payload)
            errorMessage = L("support.queued_offline")
            return false
        }
        do {
            let ticket = try await api.createSupportTicket(
                subject: subject, category: category, message: message, referenceId: ref)
            tickets.insert(ticket, at: 0)
            subject = ""; message = ""
            errorMessage = nil
            return true
        } catch {
            errorMessage = error.localizedDescription
            return false
        }
    }

    func refreshNotifications(unreadOnly: Bool = false) async {
        guard NetworkMonitor.shared.isOnline else { return }
        if let (items, unread) = try? await api.notifications(unreadOnly: unreadOnly) {
            notifications = items
            unreadCount = unread
        }
    }

    func markRead(_ notification: AppNotification) async {
        guard NetworkMonitor.shared.isOnline else { return }
        _ = try? await api.markNotificationRead(id: notification.id)
        if let index = notifications.firstIndex(where: { $0.id == notification.id }) {
            notifications[index].isRead = true
        }
        unreadCount = max(0, unreadCount - 1)
    }
}
