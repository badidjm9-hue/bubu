import SwiftUI

/// Offline banner + pending-sync list. Shown whenever the device is offline
/// or items are waiting to sync. Wording is honest: nothing here claims a
/// booking, match, payment or delivery happened while offline.
struct OfflineBanner: View {
    @ObservedObject var monitor = NetworkMonitor.shared
    @ObservedObject var sync = OfflineSyncService.shared

    var body: some View {
        VStack(spacing: 0) {
            if !monitor.isOnline {
                Label(L("offline.banner"), systemImage: "wifi.slash")
                    .font(.footnote).bold()
                    .frame(maxWidth: .infinity).padding(8)
                    .background(.orange.opacity(0.2))
            } else if !sync.pending.isEmpty {
                Label(String(format: L("sync.pending.format"), sync.pending.count), systemImage: "arrow.triangle.2.circlepath")
                    .font(.footnote)
                    .frame(maxWidth: .infinity).padding(8)
                    .background(KHERJAColor.lightGray)
            }
        }
    }
}

struct SyncStateBadge: View {
    var state: SyncState
    var body: some View {
        Text(L(state.labelKey))
            .font(.caption).bold().padding(.horizontal, 8).padding(.vertical, 4)
            .background(state.color.opacity(0.15), in: Capsule())
            .foregroundStyle(state.color)
    }
}

struct PendingSyncListView: View {
    @ObservedObject var sync = OfflineSyncService.shared
    @Environment(\.modelContext) private var context

    var body: some View {
        List {
            if sync.pending.isEmpty {
                Text(L("sync.none_pending")).foregroundStyle(.secondary)
            }
            ForEach(sync.pending) { record in
                VStack(alignment: .leading, spacing: 4) {
                    Text(record.operation.rawValue).font(.headline)
                    SyncStateBadge(state: record.state)
                    Text(String(format: L("sync.attempts.format"), record.attempts)).font(.caption).foregroundStyle(.secondary)
                    if let error = record.lastError {
                        Text(error).font(.caption).foregroundStyle(KHERJAColor.burgundy)
                    }
                }
            }
            Button(L("sync.retry_now")) {
                Task { await sync.syncAll(context: context) }
            }
            .disabled(!NetworkMonitor.shared.isOnline || sync.isSyncing)
        }
        .navigationTitle(L("sync.title"))
    }
}
