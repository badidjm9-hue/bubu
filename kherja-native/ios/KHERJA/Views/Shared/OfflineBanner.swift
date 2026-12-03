import SwiftUI

// X10 Offline banner · X03 Pending sync list — glass redesign. NOT VERIFIED (needs macOS).

/// Global offline / pending-sync strip. Honest: never presents a pending item as confirmed.
struct OfflineBanner: View {
    @ObservedObject var monitor = NetworkMonitor.shared
    @ObservedObject var sync = OfflineSyncService.shared

    var body: some View {
        VStack(spacing: 0) {
            if !monitor.isOnline {
                BubuNoticeBanner(text: L("offline.banner"), status: .warning, icon: "offline")
            } else if !sync.pending.isEmpty {
                BubuNoticeBanner(text: String(format: L("sync.pending.format"), sync.pending.count),
                                 status: .info, icon: "clock")
            }
        }
    }
}

/// Sync-state chip (available offline / pending / confirmed / failed).
struct SyncStateBadge: View {
    var state: SyncState

    private var status: BubuStatus {
        switch state {
        case .availableOffline: return .neutral
        case .pendingSync: return .warning
        case .confirmedOnline: return .success
        case .syncFailed: return .burgundy
        }
    }

    var body: some View {
        StatusBadge(L(state.labelKey), status: status)
    }
}

/// X03 — queue of operations that have not reached the server yet.
struct PendingSyncListView: View {
    @ObservedObject var sync = OfflineSyncService.shared
    @ObservedObject var monitor = NetworkMonitor.shared
    @Environment(\.modelContext) private var context

    var body: some View {
        BubuScreen(title: L("sync.title")) {
            OfflineBanner()
            if sync.pending.isEmpty {
                EmptyState(title: L("sync.none_pending"), illustration: "success_burst")
            } else {
                ForEach(sync.pending) { record in
                    GlassCard(padding: 14) {
                        VStack(alignment: .leading, spacing: 8) {
                            HStack {
                                Text(record.operation.rawValue).bubuText(.label)
                                Spacer()
                                SyncStateBadge(state: record.state)
                            }
                            Text(String(format: L("sync.attempts.format"), record.attempts)).bubuText(.caption)
                            if let error = record.lastError {
                                Text(error).bubuText(.caption, color: BubuColor.burgundy)
                            }
                        }
                    }
                }
            }
        }
        .bubuFooter {
            BubuButton(L("sync.retry_now"), enabled: monitor.isOnline && !sync.isSyncing, loading: sync.isSyncing) {
                Task { await sync.syncAll(context: context) }
            }
        }
    }
}
