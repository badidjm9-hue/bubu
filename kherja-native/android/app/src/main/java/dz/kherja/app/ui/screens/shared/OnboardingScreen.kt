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
import androidx.compose.ui.unit.sp
import dz.kherja.app.R
import dz.kherja.app.ui.theme.BubuCarHero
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
        body = "Ride, order and deliver with ease",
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
 * W-02 Onboarding (board Row 1): 4 swipeable pages — BU logo + Skip
 * top-right, the blue car on the soft sky (bubu_car_hero) filling the
 * visual card, headline + paragraph, page dots, and "Get Started" on
 * the first page / "Next" on the middle pages / "Start — sign in with
 * phone →" on the last page, language note at the bottom.
 *
 * It sits between the splash video and the create-account screen:
 * [onFinished] fires on the last page's button (goes to create
 * account), [onSkip] fires on Skip. The coordinator wires it into
 * MainActivity — this file does not touch navigation itself.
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
                // Board visual: the blue car on the soft sky, filling
                // the card (fixed height so there is no empty white gap
                // between the art and the headline).
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp)
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    Color(0xFFEAF5FF),
                                    Color(0xFFD9EDFD)
                                )
                            ),
                            RoundedCornerShape(22.dp)
                        )
                        .clip(RoundedCornerShape(22.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    BubuCarHero(modifier = Modifier.fillMaxSize())
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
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
        // Board Row 1: "Get Started" on the welcome page, "Next" on the
        // middle pages, "Start — sign in with phone →" on the last page.
        KherjaPrimaryButton(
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
            color = Color.Gray,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
        )
    }
}
