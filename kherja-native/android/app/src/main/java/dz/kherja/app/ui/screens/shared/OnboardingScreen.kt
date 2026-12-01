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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.unit.sp
import dz.kherja.app.R
import dz.kherja.app.ui.theme.Burgundy
import dz.kherja.app.ui.theme.CardBorderGray
import dz.kherja.app.ui.theme.KherjaPrimaryButton
import dz.kherja.app.ui.theme.RoyalBlue
import dz.kherja.app.ui.theme.screenBackground
import kotlinx.coroutines.launch

/** One W-02 page (prototype copy, English — the native strings are English). */
private data class OnboardingPage(
    val title: String,
    val body: String,
    val visualEmoji: String,
    val visualText: String,
    val visualColor: Color
)

// Board Row 1 (W-02): Welcome → Move freely → Delicious food → Send anything.
private val onboardingPages = listOf(
    OnboardingPage(
        title = "Welcome to BuBu",
        body = "Ride, order and deliver with ease — your smart companion in every journey.",
        visualEmoji = "👋",
        visualText = "BuBu",
        visualColor = RoyalBlue
    ),
    OnboardingPage(
        title = "Move freely with BuBu",
        body = "Cars & Motorcycles — from Hydra to anywhere in the capital, the price shows before you confirm.",
        visualEmoji = "🚗",
        visualText = "Cars & Motorcycles",
        visualColor = RoyalBlue
    ),
    OnboardingPage(
        title = "Delicious food delivered",
        body = "From your favorite restaurants — Pizza House, Burger King and more, delivered to your door.",
        visualEmoji = "🍔",
        visualText = "Food delivered",
        visualColor = RoyalBlue
    ),
    OnboardingPage(
        title = "Send anything with BuBu",
        body = "Parcels & more — 7-stage tracking, and delivery confirmed by PIN, never by a scan.",
        visualEmoji = "📦",
        visualText = "Parcels & more",
        visualColor = Burgundy
    )
)

/**
 * W-02 Onboarding (new real screen, prototype page 03): 3 swipeable
 * pages — BU logo + Skip top-right, gradient mascot card (BUBU image +
 * per-page visual line: 🚗 850 DA / 📍 ETA 4 min / 📦 PIN 7391),
 * headline + paragraph, page dots, Next / "Start — sign in with phone →"
 * on the last page, language note at the bottom.
 *
 * It sits between the splash video and phone entry: [onFinished] fires
 * on the last page's button (goes to phone entry), [onSkip] fires on
 * Skip. The coordinator wires it into MainActivity — this file does not
 * touch navigation itself.
 *
 * Copy note (see report): the prototype's PIN visual is 7391 (the P-11
 * parcel PIN); the brief's "PIN 4821" is the P-06 trip code, not the
 * parcel PIN.
 */
@Composable
fun OnboardingScreen(onFinished: () -> Unit, onSkip: () -> Unit) {
    val pages = onboardingPages
    val pagerState = rememberPagerState(pageCount = { pages.size })
    val scope = rememberCoroutineScope()
    val page = pagerState.currentPage
    val isLast = page == pages.size - 1
    Column(modifier = Modifier.fillMaxSize().screenBackground().padding(16.dp)) {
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
                // Mascot card: gradient, BUBU image, per-page visual line.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    RoyalBlue.copy(alpha = 0.10f),
                                    Burgundy.copy(alpha = 0.10f)
                                )
                            ),
                            RoundedCornerShape(22.dp)
                        )
                        .clip(RoundedCornerShape(22.dp))
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Image(
                            painter = painterResource(R.drawable.bubu),
                            contentDescription = "BUBU",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(180.dp).clip(CircleShape)
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(top = 12.dp)
                        ) {
                            Text(item.visualEmoji, fontSize = 30.sp)
                            Text(
                                item.visualText,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = item.visualColor,
                                modifier = Modifier.padding(start = 8.dp)
                            )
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
                    color = Color.Gray,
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
        KherjaPrimaryButton(
            text = if (isLast) "Start — sign in with phone →" else "Next →",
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
            color = Color.Gray,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
        )
    }
}
