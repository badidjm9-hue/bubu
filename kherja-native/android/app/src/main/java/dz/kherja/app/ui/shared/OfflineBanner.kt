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
import dz.kherja.app.ui.theme.KherjaCard
import dz.kherja.app.ui.theme.KherjaPrimaryButton
import dz.kherja.app.ui.theme.LightGray
import dz.kherja.app.ui.theme.RoyalBlue

/**
 * Offline banner + pending-sync list (mirrors iOS OfflineBanner /
 * PendingSyncListView). Shown whenever the device is offline or items are
 * waiting to sync. Wording is honest: nothing here claims a booking,
 * match, payment or delivery happened while offline.
 */
@Composable
fun OfflineBanner() {
    val context = LocalContext.current
    val container = (context.applicationContext as KherjaApp).container
    val isOnline by container.networkMonitor.isOnline.collectAsState()
    val pending by container.syncService.pending.collectAsState()
    val isSyncing by container.syncService.isSyncing.collectAsState()

    Column {
        if (!isOnline) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFFFFE8CC), RoundedCornerShape(12.dp))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.WifiOff,
                    contentDescription = null,
                    tint = Color(0xFF92400E),
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = stringResource(R.string.offline_banner),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 8.dp)
                )
            }
        } else if (pending.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(LightGray, RoundedCornerShape(12.dp))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.Sync,
                    contentDescription = null,
                    tint = RoyalBlue,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = stringResource(R.string.sync_pending_format, pending.size),
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(start = 8.dp)
                )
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
