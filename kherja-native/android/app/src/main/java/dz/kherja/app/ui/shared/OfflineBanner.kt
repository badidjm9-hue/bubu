package dz.kherja.app.ui.shared

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import dz.kherja.app.KherjaApp
import dz.kherja.app.R
import dz.kherja.app.ui.glass.BubuNoticeBanner
import dz.kherja.app.ui.glass.BubuStatus

/**
 * Offline banner (Aqua glass notice). Shown whenever the device is offline or items are waiting to sync. Wording is
 * honest: nothing here claims a booking, match, payment or delivery happened while offline. (Previously an amber
 * Material card; now the shared glass notice used by the rest of the app.)
 */
@Composable
fun OfflineBanner() {
    val context = LocalContext.current
    // Paparazzi / previews have no AppContainer: render nothing instead of crashing.
    val container = (context.applicationContext as? KherjaApp)?.container ?: return
    val isOnline by container.networkMonitor.isOnline.collectAsState()
    val pending by container.syncService.pending.collectAsState()
    Column(Modifier.fillMaxWidth()) {
        if (!isOnline) {
            BubuNoticeBanner(stringResource(R.string.offline_banner), BubuStatus.Warning, icon = "cloud_off")
        } else if (pending.isNotEmpty()) {
            BubuNoticeBanner(stringResource(R.string.sync_pending_format, pending.size), BubuStatus.Info, icon = "sync")
        }
    }
}
