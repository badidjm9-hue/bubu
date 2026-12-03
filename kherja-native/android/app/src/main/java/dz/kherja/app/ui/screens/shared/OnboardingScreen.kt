package dz.kherja.app.ui.screens.shared

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dz.kherja.app.R
import dz.kherja.app.ui.shared.BubuPrimaryButton
import dz.kherja.app.ui.theme.Burgundy
import dz.kherja.app.ui.theme.CardBorderGray
import dz.kherja.app.ui.theme.RoyalBlue
import dz.kherja.app.ui.theme.SecondaryGray
import dz.kherja.app.ui.theme.SoftBlue
import dz.kherja.app.ui.theme.premiumPageBackground
import kotlinx.coroutines.launch

/**
 * One W-02 page (prototype copy, English — the native strings are English).
 *
 * Premium redesign (Phase 3): the emoji page visuals are gone — each
 * page now shows a glossy 3D illustration from the shared art set
 * (car hero / moto courier / delivery bag / parcel boxes) on the soft
 * sky card, with a short label under the art. No emoji anywhere.
 *
 * Stitch P05/P06 (Dec 2026): pages 2–3 are the Stitch delivery +
 * parcels pages — "Fast Moto & Courier Delivery" (Moto Food / Courier
 * chips, flat 150 DZD food fee, live tracking — no per-kilometre
 * pricing claim) and "Send Parcels with PIN Security" (4-Digit PIN /
 * Safe Handover chips). Page 1 stays the approved car welcome page.
 */
private data class OnboardingPage(
    val title: String,
    val body: String,
    val artRes: Int,
    val artLabel: String,
    val visualColor: Color,
    val chips: List<String> = emptyList()
)

// Board Row 1 (W-02): Welcome → Delivery (P05) → Parcels (P06) → Food.
// Resolved inside the composable so the copy comes from string resources.
@Composable
private fun onboardingPages(): List<OnboardingPage> = listOf(
    OnboardingPage(
        title = "Welcome to BuBu",
        body = "Ride, order and deliver with ease",
        artRes = R.drawable.bubu_car_hero,
        artLabel = "BuBu",
        visualColor = RoyalBlue
    ),
    OnboardingPage(
        title = stringResource(R.string.onboarding_delivery_title),
        body = stringResource(R.string.onboarding_delivery_body),
        artRes = R.drawable.bubu_moto_courier,
        artLabel = stringResource(R.string.onboarding_delivery_chip_food),
        visualColor = RoyalBlue,
        chips = listOf(
            stringResource(R.string.onboarding_delivery_chip_food),
            stringResource(R.string.onboarding_delivery_chip_courier)
        )
    ),
    OnboardingPage(
        title = stringResource(R.string.onboarding_parcel_title),
        body = stringResource(R.string.onboarding_parcel_body),
        artRes = R.drawable.bubu_parcel_boxes,
        artLabel = stringResource(R.string.onboarding_parcel_chip_safe),
        visualColor = Burgundy,
        chips = listOf(
            stringResource(R.string.onboarding_parcel_chip_pin),
            stringResource(R.string.onboarding_parcel_chip_safe)
        )
    ),
    OnboardingPage(
        title = "Delicious food delivered",
        body = "From your favorite restaurants — Pizza House, Burger King and more, delivered to your door.",
        artRes = R.drawable.bubu_delivery_bag,
        artLabel = "Food delivered",
        visualColor = RoyalBlue
    )
)

/**
 * W-02 Onboarding (board Row 1): 4 swipeable pages — Welcome (approved
 * car) → Delivery (Stitch P05) → Parcels (Stitch P06) → Food. BU logo
 * + Skip top-right, the illustration art on the soft sky (Soft Blue
 * wash) filling the visual card, headline + paragraph, page dots, and
 * "Get Started" on the first page / "Next" on the middle pages /
 * "Start — sign in with phone →" on the last page, language note at
 * the bottom.
 *
 * It sits between the splash video and the create-account screen:
 * [onFinished] fires on the last page's button (goes to create
 * account), [onSkip] fires on Skip. The coordinator wires it into
 * MainActivity — this file does not touch navigation itself.
 */
@Composable
fun OnboardingScreen(onFinished: () -> Unit, onSkip: () -> Unit) {
    val pages = onboardingPages()
    val pagerState = rememberPagerState(pageCount = { pages.size })
    val scope = rememberCoroutineScope()
    val page = pagerState.currentPage
    val isLast = page == pages.size - 1
    Column(modifier = Modifier.fillMaxSize().premiumPageBackground().padding(16.dp)) {
        // Top row: approved v1 BU logo + Skip.
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(
                painter = painterResource(R.drawable.bubu_logo_bu),
                contentDescription = "BUBU",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
            )
            Spacer(modifier = Modifier.weight(1f))
            TextButton(onClick = onSkip) {
                Text(
                    stringResource(R.string.common_skip),
                    color = RoyalBlue,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.weight(1f)
        ) { index ->
            val item = pages[index]
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Board visual: glossy 3D illustration on the soft sky,
                // filling the card (fixed height so there is no empty
                // white gap between the art and the headline).
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp)
                        .background(
                            Brush.verticalGradient(
                                listOf(SoftBlue, Color.White)
                            ),
                            RoundedCornerShape(22.dp)
                        )
                        .clip(RoundedCornerShape(22.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(item.artRes),
                        contentDescription = item.artLabel,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Text(
                    item.artLabel,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = item.visualColor,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
                )
                // Stitch P05/P06 feature chips (Moto Food / Courier,
                // 4-Digit PIN / Safe Handover) under the art label.
                if (item.chips.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        item.chips.forEach { chip ->
                            Box(
                                modifier = Modifier
                                    .padding(horizontal = 4.dp)
                                    .background(SoftBlue, RoundedCornerShape(99.dp))
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    chip,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = RoyalBlue
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(24.dp))
                Text(
                    item.title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Text(
                    item.body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = SecondaryGray,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }
        // Page dots: active = long royal-blue pill, rest = grey dots.
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
            horizontalArrangement = Arrangement.Center
        ) {
            pages.forEachIndexed { index, _ ->
                Box(
                    modifier = Modifier
                        .padding(horizontal = 3.dp)
                        .size(
                            width = if (index == page) 22.dp else 7.dp,
                            height = 7.dp
                        )
                        .background(
                            if (index == page) RoyalBlue else CardBorderGray,
                            RoundedCornerShape(99.dp)
                        )
                )
            }
        }
        // Board Row 1: "Get Started" on the welcome page, "Next" on the
        // middle pages, "Start — sign in with phone →" on the last page.
        BubuPrimaryButton(
            text = when {
                isLast -> "Start — sign in with phone →"
                page == 0 -> stringResource(R.string.common_get_started)
                else -> "Next →"
            },
            onClick = {
                if (isLast) {
                    onFinished()
                } else {
                    scope.launch { pagerState.animateScrollToPage(page + 1) }
                }
            }
        )
        Text(
            "AR · FR · EN — switch language anytime",
            style = MaterialTheme.typography.bodySmall,
            color = SecondaryGray,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
        )
    }
}
