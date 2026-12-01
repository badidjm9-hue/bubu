package dz.kherja.app.ui.shared

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dz.kherja.app.KherjaApp
import dz.kherja.app.R
import dz.kherja.app.data.local.SyncRecord
import dz.kherja.app.data.model.SyncState
import dz.kherja.app.ui.theme.KherjaCard
import dz.kherja.app.ui.theme.KherjaPrimaryButton
import dz.kherja.app.ui.theme.RoyalBlue
import dz.kherja.app.ui.theme.softCardShadow

/**
 * Offline banner + pending-sync list (mirrors iOS OfflineBanner /
 * PendingSyncListView). Shown whenever the device is offline or items are
 * waiting to sync. Wording is honest: nothing here claims a booking,
 * match, payment or delivery happened while offline.
 *
 * Layout follows prototype P-12 (Offline Mode — Passenger): the offline
 * state is an amber card with a title row and the honest body text
 * underneath; the pending state is a white card carrying the
 * "Pending Synchronization" badge. All four sync states keep their
 * exact strings (Available Offline / Pending Synchronization /
 * Confirmed Online / Synchronization Failed) via SyncStateBadge.
 */
@Composable
fun OfflineBanner() {
    val context = LocalContext.current
    // Safe cast: in the real app the Application is always KherjaApp and
    // this behaves exactly as before. In Paparazzi screenshot tests the
    // host Application is not KherjaApp (no AppContainer exists there),
    // so the banner renders nothing instead of crashing every screen
    // that includes it (OfflineBanner sits on nearly all screens).
    val container = (context.applicationContext as? KherjaApp)?.container ?: return
    val isOnline by container.networkMonitor.isOnline.collectAsState()
    val pending by container.syncService.pending.collectAsState()
    val isSyncing by container.syncService.isSyncing.collectAsState()

    Column {
        if (!isOnline) {
            // P-12 amber warning card: title row, then the body text.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFFFFE8CC), RoundedCornerShape(12.dp))
                    .softCardShadow()
                    .padding(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.WifiOff,
                        contentDescription = null,
                        tint = Color(0xFF92400E),
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = stringResource(R.string.offline_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF92400E),
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
                Text(
                    text = stringResource(R.string.offline_banner),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFF92400E),
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        } else if (pending.isNotEmpty()) {
            // P-12 "Prepared request" card: the pending count plus the
            // Pending Synchronization badge, so the state is visible at
            // a glance without opening the sync list.
            KherjaCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Sync,
                        contentDescription = null,
                        tint = RoyalBlue,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = stringResource(R.string.sync_pending_format, pending.size),
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.weight(1f).padding(start = 8.dp)
                    )
                    SyncStateBadge(SyncState.PENDING_SYNC)
                }
            }
        }
        if (isSyncing) {
            Text(
                text = stringResource(R.string.common_loading),
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(8.dp)
            )
        }
    }
}

@Composable
fun PendingSyncList(records: List<SyncRecord>, onRetry: () -> Unit, canRetry: Boolean) {
    Column(modifier = Modifier.padding(16.dp)) {
        if (records.isEmpty()) {
            Text(stringResource(R.string.sync_none_pending), color = Color.Gray)
        }
        for (record in records) {
            KherjaCard(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                Text(record.operation.raw, style = MaterialTheme.typography.titleSmall)
                Spacer(modifier = Modifier.height(4.dp))
                SyncStateBadge(record.syncState)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    stringResource(R.string.sync_attempts_format, record.attempts),
                    style = MaterialTheme.typography.labelSmall, color = Color.Gray
                )
                record.lastError?.let {
                    Text(it, style = MaterialTheme.typography.labelSmall, color = Color(0xFF85003F))
                }
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        KherjaPrimaryButton(
            text = stringResource(R.string.sync_retry_now),
            onClick = onRetry,
            enabled = canRetry
        )
    }
}
