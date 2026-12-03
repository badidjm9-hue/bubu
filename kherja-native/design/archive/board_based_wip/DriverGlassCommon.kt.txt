package dz.kherja.app.ui.screens.driver.glass

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dz.kherja.app.R
import dz.kherja.app.data.model.DriverApiError
import dz.kherja.app.ui.glass.BubuNoticeBanner
import dz.kherja.app.ui.glass.BubuStatus

/** Date part of an ISO timestamp ("2026-12-02T10:00:00Z" -> "2026-12-02"). */
fun isoDate(iso: String?): String = iso?.take(10) ?: ""
fun isoTime(iso: String?): String = if (iso != null && iso.length >= 16) iso.substring(11, 16) else ""

@Composable
fun DriverOfflineStrip(offline: Boolean, modifier: Modifier = Modifier) {
    if (offline) BubuNoticeBanner(stringResource(R.string.gd_offline_banner), BubuStatus.Warning, modifier, icon = "offline")
}

@Composable
fun apiErrorText(e: DriverApiError?): String = when (e) {
    null -> ""
    DriverApiError.Offline -> stringResource(R.string.gd_err_offline)
    DriverApiError.Network -> stringResource(R.string.gd_err_network)
    is DriverApiError.CommissionOverdue -> stringResource(R.string.gd_err_commission_overdue)
    is DriverApiError.Http -> when (e.status) {
        409 -> stringResource(R.string.gd_err_conflict)
        403 -> stringResource(R.string.gd_err_forbidden)
        else -> stringResource(R.string.gd_err_generic)
    }
}
