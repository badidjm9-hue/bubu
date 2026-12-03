import Foundation

/// BUBU Offline request flow (new concept, the market differentiator).
///
/// A passenger without internet can still request a ride: the request goes
/// by SMS (`KHERJA <pickup> > <dropoff> <fare> DA`), the driver must be
/// online, and the confirmation returns by SMS. The request is stored
/// server-side as `pending_sms` and is NEVER shown as booked before that
/// confirmation arrives.
///
/// `simulateOffline` is a demo toggle for trying the flow with connectivity:
/// with it on, the app behaves as if offline (queues locally first, shows
/// the SMS card, polls for confirmation) while still attempting the
/// no-auth SMS intake endpoint. The real SMS gateway is a server-side
/// placeholder — receipt is simulated and the outbound text is logged
/// (see backend/server/README.md).
@MainActor
final class OfflineRequestViewModel: ObservableObject {
    @Published var simulateOffline = false
    @Published var phone: String = "+213555123456"
    @Published var pickup: String = "Hay Hydra"
    @Published var dropoff: String = "Grande Poste"
    @Published var vehicleType: VehicleType = .car
    /// Default proposed fare follows the selected vehicle tier (Economy
    /// car 320 / Moto 250 DZD) — never an invented figure.
    @Published var proposedFare: Int = 320
    @Published var request: OfflineRequest?
    @Published var errorMessage: String?
    @Published var isSubmitting = false
    /// SMS text to send manually when the intake could not be reached at all.
    /// This is plain text, not a request — it has no id and claims nothing.
    @Published var manualSMSText: String?

    private let api = APIClient.shared
    private let queuedKey = "kherja.offlineQueuedRequest"

    var smsText: String {
        "BUBU \(pickup) > \(dropoff) \(proposedFare) DA"
    }

    /// Honest state for the current request (never "booked" before confirm).
    var state: SyncState { request?.syncState ?? .availableOffline }

    func submit() async {
        isSubmitting = true
        defer { isSubmitting = false }
        manualSMSText = nil
        guard let normalized = AuthService.normalizedPhone(phone) else {
            errorMessage = L("auth.phone.invalid")
            return
        }
        phone = normalized
        do {
            let created = try await api.createOfflineRequest(
                phone: normalized, pickup: pickup, dropoff: dropoff,
                vehicleType: vehicleType, proposedFare: proposedFare)
            request = created
            errorMessage = nil
            // Keep the pending request locally so it survives a relaunch
            // while the passenger waits for the confirmation SMS.
            if let data = try? JSONEncoder().encode(created) {
                UserDefaults.standard.set(data, forKey: queuedKey)
            }
        } catch {
            // The intake could not be reached at all: the SMS text is still
            // shown so the passenger can send it manually from Messages.
            // Status stays unconfirmed — nothing is claimed as booked, and
            // NO request object is fabricated (no invented UUID/id).
            errorMessage = error.localizedDescription
            request = nil
            manualSMSText = smsText
        }
    }

    /// Polls the server for the request status (a driver accepted → the
    /// confirmation SMS was sent → the ride is confirmed).
    func refreshStatus() async {
        guard let id = request?.id else { return }
        guard NetworkMonitor.shared.isOnline, !simulateOffline else { return }
        request = try? await api.offlineRequest(id: id)
    }

    func restoreQueued() {
        guard let data = UserDefaults.standard.data(forKey: queuedKey),
              let saved = try? JSONDecoder().decode(OfflineRequest.self, from: data) else { return }
        request = saved
    }

    func clear() {
        request = nil
        UserDefaults.standard.removeObject(forKey: queuedKey)
    }
}
