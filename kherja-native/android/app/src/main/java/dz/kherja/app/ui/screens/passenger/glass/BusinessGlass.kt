package dz.kherja.app.ui.screens.passenger.glass

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import dz.kherja.app.R
import dz.kherja.app.ui.glass.BubuColor
import dz.kherja.app.ui.glass.BubuIllustration
import dz.kherja.app.ui.glass.BubuRadius
import dz.kherja.app.ui.glass.BubuStatus
import dz.kherja.app.ui.glass.BubuTheme
import dz.kherja.app.ui.glass.BubuType
import dz.kherja.app.ui.glass.GlassCard
import dz.kherja.app.ui.glass.StatusBadge
import dz.kherja.app.ui.glass.Text

/**
 * Business hub (Stitch p52 "BUBU Business" layout). There is NO business backend, so everything Stitch shows as data
 * (company name, staff, monthly usage) is omitted; the tiles are disabled and the page says "coming soon" honestly.
 */
@Composable
fun BusinessHubContent(onBack: () -> Unit) {
    StitchPage(
        centered = false, gap = 16.dp, topPad = 24.dp,
        header = { StitchHeader(onBack, stringResource(R.string.gs_back), title = stringResource(R.string.gs_business_title), endIcon = null) },
    ) {
        GlassCard(Modifier.fillMaxWidth(), contentPadding = 16.dp) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { BubuIllustration("photo_tile_bag", Modifier.size(120.dp).clip(RoundedCornerShape(BubuRadius.Lg)), ContentScale.Crop) }
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.gs_business_soon_title), style = BubuType.heading)
                    Text(stringResource(R.string.gs_business_soon_body), style = BubuType.body.copy(color = BubuColor.TextSecondary))
                }
            }
            StatusBadge(stringResource(R.string.gs_coming_soon), BubuStatus.Warning, Modifier.padding(top = 10.dp))
        }
        Row(Modifier.fillMaxWidth().alpha(0.55f), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BizTile("confirmation_number", stringResource(R.string.gs_biz_vouchers), stringResource(R.string.gs_biz_vouchers_sub), false, Modifier.weight(1f))
            BizTile("local_shipping", stringResource(R.string.gs_biz_courier), stringResource(R.string.gs_biz_courier_sub), true, Modifier.weight(1f))
        }
    }
}

@Composable
private fun BizTile(icon: String, title: String, sub: String, burgundy: Boolean, modifier: Modifier) {
    GlassCard(modifier, contentPadding = 16.dp) {
        StitchIconBox(icon, size = 40.dp, bg = if (burgundy) BubuColor.LightBurgundy else BubuColor.LightBlue, fg = if (burgundy) BubuColor.OnLightBurgundy else BubuColor.OnLightBlue)
        Text(title, style = BubuType.section, modifier = Modifier.padding(top = 12.dp))
        Text(sub, style = BubuType.bodySm.copy(color = BubuColor.TextSecondary))
    }
}

@Composable
fun BusinessHubScreenGlass(nav: NavController) { BubuTheme { BusinessHubContent { nav.popBackStack() } } }
