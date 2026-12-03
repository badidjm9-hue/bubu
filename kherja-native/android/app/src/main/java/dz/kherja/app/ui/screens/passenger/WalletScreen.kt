package dz.kherja.app.ui.screens.passenger

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Inventory
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.TwoWheeler
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import dz.kherja.app.R
import dz.kherja.app.data.model.ParcelStage
import dz.kherja.app.data.model.RideStatus
import dz.kherja.app.data.model.VehicleType
import dz.kherja.app.ui.shared.BubuCard
import dz.kherja.app.ui.shared.OfflineBanner
import dz.kherja.app.ui.shared.formatDzd
import dz.kherja.app.ui.theme.Burgundy
import dz.kherja.app.ui.theme.CardBorderGray
import dz.kherja.app.ui.theme.KherjaSectionHeader
import dz.kherja.app.ui.theme.LightGray
import dz.kherja.app.ui.theme.RoyalBlue
import dz.kherja.app.ui.theme.ScreenPadding
import dz.kherja.app.ui.theme.SecondaryGray
import dz.kherja.app.ui.theme.SoftBlue
import dz.kherja.app.ui.theme.premiumPageBackground
import dz.kherja.app.ui.viewmodel.GoodsViewModel
import dz.kherja.app.ui.viewmodel.ParcelViewModel
import dz.kherja.app.ui.viewmodel.PassengerViewModel

/**
 * Stitch P55 — My Wallet, honest version.
 *
 * There is NO wallet-balance API and NO top-up backend, so this screen
 * shows NO balance and has NO Top Up button (the Stitch "3,250 DZD"
 * balance and "+2,000 DZD Wallet Top Up" row are sample data with no
 * backend behind them, and the old profile card's fake "1,240 DA"
 * balance is removed with them). What it does show:
 *
 * - "Rides are paid in cash by default" + the plain explanation that
 *   there is no balance to top up yet.
 * - Transaction history built ONLY from real completed work: completed
 *   rides (Room history), delivered parcels (Room parcels) and
 *   delivered goods deliveries (server list) — each a cash payment of
 *   its real fare/price. Nothing is invented: an empty history shows
 *   an empty state, not a sample row.
 */
@Composable
fun WalletScreen(
    passengerVm: PassengerViewModel,
    parcelVm: ParcelViewModel,
    goodsVm: GoodsViewModel,
    nav: NavController
) {
    val history by passengerVm.history.collectAsState(initial = emptyList())
    val parcels by parcelVm.parcels.collectAsState(initial = emptyList())
    val deliveries by goodsVm.deliveries.collectAsState()

    val ridePayments = history
        .filter { it.status == RideStatus.COMPLETED }
        .map {
            WalletTransaction(
                titleRes = R.string.wallet_ride_payment,
                subtitle = "${it.pickupName} → ${it.destinationName}",
                createdAtMillis = it.createdAtMillis,
                amountDzd = -it.fareDzd,
                icon = if (it.vehicleType == VehicleType.MOTORCYCLE.name) Icons.Filled.TwoWheeler else Icons.Filled.DirectionsCar,
                iconTint = RoyalBlue
            )
        }
    val parcelPayments = parcels
        .filter { it.stage == ParcelStage.DELIVERED }
        .map {
            WalletTransaction(
                titleRes = R.string.wallet_parcel_payment,
                subtitle = "${it.recipientName} · ${it.destinationName}",
                createdAtMillis = it.createdAtMillis,
                amountDzd = -it.priceDzd,
                icon = Icons.Filled.Inventory,
                iconTint = Burgundy
            )
        }
    val goodsPayments = deliveries
        .filter { it.status == "delivered" }
        .map {
            WalletTransaction(
                titleRes = R.string.wallet_goods_payment,
                subtitle = it.dropoffAddress,
                createdAtMillis = parseIsoToMillis(it.createdAt),
                amountDzd = -it.priceDzd,
                icon = Icons.Filled.LocalShipping,
                iconTint = RoyalBlue
            )
        }
    val transactions = (ridePayments + parcelPayments + goodsPayments)
        .sortedByDescending { it.createdAtMillis }

    LazyColumn(modifier = Modifier.fillMaxSize().premiumPageBackground().padding(ScreenPadding)) {
        item {
            OfflineBanner()
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(Color.White, CircleShape)
                        .clickable { nav.popBackStack() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = null,
                        tint = Color.Black,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Text(
                    stringResource(R.string.wallet_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                )
                Spacer(modifier = Modifier.size(40.dp))
            }
            Spacer(modifier = Modifier.height(12.dp))
            // Cash-by-default card (Stitch P55 layout, honest copy).
            BubuCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .background(SoftBlue, RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Payments,
                            contentDescription = null,
                            tint = RoyalBlue,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Column(modifier = Modifier.padding(start = 12.dp)) {
                        Text(
                            stringResource(R.string.wallet_cash_default),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            stringResource(R.string.wallet_cash_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = SecondaryGray,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
            }
            KherjaSectionHeader(stringResource(R.string.wallet_history))
            if (transactions.isEmpty()) {
                Text(
                    stringResource(R.string.wallet_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = SecondaryGray
                )
            }
        }
        if (transactions.isNotEmpty()) {
            item {
                BubuCard {
                    transactions.forEachIndexed { index, tx ->
                        if (index > 0) {
                            HorizontalDivider(
                                color = CardBorderGray,
                                modifier = Modifier.padding(vertical = 4.dp)
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .background(LightGray, RoundedCornerShape(10.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = tx.icon,
                                    contentDescription = null,
                                    tint = tx.iconTint,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(start = 12.dp)
                            ) {
                                Text(
                                    stringResource(tx.titleRes),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    tx.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SecondaryGray,
                                    modifier = Modifier.padding(top = 2.dp)
                                )
                                Text(
                                    formatWalletMillis(tx.createdAtMillis),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SecondaryGray
                                )
                            }
                            Text(
                                formatDzd(tx.amountDzd),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.End
                            )
                        }
                    }
                }
            }
        }
    }
}

private data class WalletTransaction(
    val titleRes: Int,
    val subtitle: String,
    val createdAtMillis: Long,
    val amountDzd: Double,
    val icon: ImageVector,
    val iconTint: androidx.compose.ui.graphics.Color
)

/** "Dec 1, 14:30" for a wallet row; "—" when the date is unknown. */
private fun formatWalletMillis(millis: Long): String {
    if (millis <= 0L) return "—"
    return java.text.SimpleDateFormat("MMM d, HH:mm", java.util.Locale.US)
        .format(java.util.Date(millis))
}

/** ISO "2026-12-02T15:24:00" → epoch millis; 0 on parse failure. */
private fun parseIsoToMillis(iso: String?): Long {
    if (iso.isNullOrBlank()) return 0L
    return try {
        java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", java.util.Locale.US)
            .parse(iso)?.time ?: 0L
    } catch (e: Exception) {
        0L
    }
}
