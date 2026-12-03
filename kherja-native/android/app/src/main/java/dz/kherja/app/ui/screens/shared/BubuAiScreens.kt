package dz.kherja.app.ui.screens.shared

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import dz.kherja.app.R
import dz.kherja.app.ui.navigation.AppState
import dz.kherja.app.ui.navigation.Routes
import dz.kherja.app.ui.shared.BubuCard
import dz.kherja.app.ui.shared.BubuFeedbackBanner
import dz.kherja.app.ui.shared.BubuFeedbackKind
import dz.kherja.app.ui.shared.BubuPrimaryButton
import dz.kherja.app.ui.shared.BubuSecondaryButton
import dz.kherja.app.ui.shared.GlassCard
import dz.kherja.app.ui.shared.KherjaMap
import dz.kherja.app.ui.shared.OfflineBanner
import dz.kherja.app.ui.theme.Burgundy
import dz.kherja.app.ui.theme.DarkNavy
import dz.kherja.app.ui.theme.KherjaStatusPill
import dz.kherja.app.ui.theme.PremiumAmber
import dz.kherja.app.ui.theme.PremiumSuccessGreen
import dz.kherja.app.ui.theme.RoyalBlue
import dz.kherja.app.ui.theme.SecondaryGray
import dz.kherja.app.ui.theme.ScreenPadding
import dz.kherja.app.ui.theme.CardGap
import dz.kherja.app.ui.theme.premiumPageBackground
import dz.kherja.app.ui.viewmodel.BubuChatViewModel

/**
 * Stitch BUBU AI screens (AI01/AI03/AI04). AI02 is the real chat
 * itself — see BubuChatScreen's "Ready to Request?" card, which appears
 * when BUBU's last reply carries a book/negotiate action.
 *
 * Honesty rules: AI03 has NO live-demand endpoint, so it shows
 * Stitch's own "Live Demand Data Unavailable" state and never invents
 * zone counts, ETAs or surge figures. AI04 has NO voice backend, so
 * the mic never pretends to listen or transcribe — it shows the
 * honest fallback, and the other states (checking / empty /
 * unavailable) are driven by the real BubuChatViewModel state.
 */

// ---------------------------------------------------------------------------
// AI01 — BUBU AI Home
// ---------------------------------------------------------------------------

@Composable
fun BubuAiHomeScreen(appState: AppState, bubuChatVm: BubuChatViewModel, navController: NavController) {
    val userName = appState.currentUser?.fullName
    Column(
        modifier = Modifier.fillMaxSize().premiumPageBackground().padding(ScreenPadding)
            .verticalScroll(rememberScrollState())
    ) {
        OfflineBanner()
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(
                painter = painterResource(R.drawable.bubu),
                contentDescription = "BUBU",
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(56.dp).clip(CircleShape)
            )
            Column(modifier = Modifier.padding(start = 12.dp)) {
                Text(
                    stringResource(R.string.stitch_ai_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = DarkNavy
                )
                Text(
                    stringResource(R.string.bubu_chat_title),
                    style = MaterialTheme.typography.bodySmall,
                    color = SecondaryGray
                )
            }
        }
        Spacer(modifier = Modifier.height(CardGap))
        Text(
            if (!userName.isNullOrBlank()) stringResource(R.string.stitch_ai_home_greeting, userName)
            else stringResource(R.string.stitch_ai_home_greeting_plain),
            style = MaterialTheme.typography.titleMedium
        )
        Text(
            stringResource(R.string.stitch_ai_home_sub),
            style = MaterialTheme.typography.bodyMedium,
            color = SecondaryGray,
            modifier = Modifier.padding(top = 4.dp)
        )
        Spacer(modifier = Modifier.height(CardGap))
        GlassCard(onClick = { navController.navigate(Routes.BUBU_CHAT) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.stitch_ai_request_chat), style = MaterialTheme.typography.titleMedium, color = DarkNavy)
                    Text(stringResource(R.string.stitch_ai_request_chat_sub), style = MaterialTheme.typography.bodySmall, color = SecondaryGray)
                }
                KherjaStatusPill(text = stringResource(R.string.stitch_ai_tag_live), color = RoyalBlue)
            }
        }
        Spacer(modifier = Modifier.height(CardGap))
        GlassCard(onClick = { navController.navigate(Routes.BUBU_AI_DEMAND) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.stitch_ai_busy), style = MaterialTheme.typography.titleMedium, color = DarkNavy)
                    Text(stringResource(R.string.stitch_ai_busy_sub), style = MaterialTheme.typography.bodySmall, color = SecondaryGray)
                }
                KherjaStatusPill(text = stringResource(R.string.stitch_ai_tag_est), color = PremiumAmber)
            }
        }
        Spacer(modifier = Modifier.height(CardGap))
        Text(stringResource(R.string.stitch_ai_prompts), style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))
        listOf(
            R.string.stitch_ai_prompt_ride,
            R.string.stitch_ai_prompt_moto,
            R.string.stitch_ai_prompt_traffic
        ).forEach { promptRes ->
            val label = stringResource(promptRes)
            BubuCard(
                modifier = Modifier.padding(bottom = 8.dp),
                onClick = {
                    bubuChatVm.sendChipText(label)
                    navController.navigate(Routes.BUBU_CHAT)
                }
            ) {
                Text(label, style = MaterialTheme.typography.bodyMedium)
            }
        }
        Spacer(modifier = Modifier.height(CardGap))
        BubuCard {
            Text(
                stringResource(R.string.stitch_ai_labels),
                style = MaterialTheme.typography.bodySmall,
                color = SecondaryGray
            )
            Row(modifier = Modifier.padding(top = 8.dp)) {
                KherjaStatusPill(text = stringResource(R.string.stitch_ai_tag_live), color = PremiumSuccessGreen, modifier = Modifier.padding(end = 6.dp))
                KherjaStatusPill(text = stringResource(R.string.stitch_ai_tag_hist), color = RoyalBlue, modifier = Modifier.padding(end = 6.dp))
                KherjaStatusPill(text = stringResource(R.string.stitch_ai_tag_est), color = PremiumAmber)
            }
        }
        Spacer(modifier = Modifier.height(CardGap))
        BubuSecondaryButton(
            text = stringResource(R.string.stitch_ai_voice_states),
            onClick = { navController.navigate(Routes.BUBU_AI_VOICE) }
        )
    }
}

// ---------------------------------------------------------------------------
// AI03 — Live Demand & Busy-Area Map
// ---------------------------------------------------------------------------

/**
 * AI03: there is no live-demand endpoint (no driver-density or
 * traffic telemetry API), so the screen leads with the honest
 * unavailable state. "Retry" re-checks and still reports
 * unavailable — it never invents a feed. "Propose Fare" opens the
 * real fare-proposal flow.
 */
@Composable
fun BubuDemandScreen(navController: NavController, onBookRide: () -> Unit) {
    var checked by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier.fillMaxSize().premiumPageBackground().padding(ScreenPadding)
            .verticalScroll(rememberScrollState())
    ) {
        OfflineBanner()
        Text(stringResource(R.string.stitch_ai_demand_title), style = MaterialTheme.typography.headlineSmall)
        Text(
            stringResource(R.string.stitch_ai_tag_live),
            style = MaterialTheme.typography.bodySmall,
            color = SecondaryGray,
            modifier = Modifier.padding(top = 4.dp)
        )
        Spacer(modifier = Modifier.height(CardGap))
        KherjaMap()
        Spacer(modifier = Modifier.height(CardGap))
        BubuCard {
            Text(
                stringResource(R.string.stitch_ai_demand_unavailable),
                style = MaterialTheme.typography.titleMedium,
                color = Burgundy
            )
            Text(
                stringResource(R.string.stitch_ai_demand_unavailable_body),
                style = MaterialTheme.typography.bodyMedium,
                color = SecondaryGray,
                modifier = Modifier.padding(top = 6.dp)
            )
        }
        if (checked) {
            Spacer(modifier = Modifier.height(8.dp))
            BubuFeedbackBanner(
                kind = BubuFeedbackKind.Info,
                message = stringResource(R.string.stitch_ai_demand_checked)
            )
        }
        Spacer(modifier = Modifier.height(CardGap))
        BubuSecondaryButton(
            text = stringResource(R.string.stitch_ai_demand_retry),
            onClick = { checked = true }
        )
        Spacer(modifier = Modifier.height(8.dp))
        BubuPrimaryButton(
            text = stringResource(R.string.stitch_ai_demand_propose),
            onClick = onBookRide
        )
        Spacer(modifier = Modifier.height(CardGap))
        Text(
            stringResource(R.string.stitch_ai_demand_privacy),
            style = MaterialTheme.typography.bodySmall,
            color = SecondaryGray
        )
    }
}

// ---------------------------------------------------------------------------
// AI04 — BUBU AI Voice & Fallback States
// ---------------------------------------------------------------------------

/**
 * AI04: the mic button never records or transcribes — there is no
 * voice-recognition backend. Tapping it shows the honest fallback.
 * The other states come from the real chat ViewModel: typing =
 * checking, greeting-only history = empty, a real error =
 * unavailable (with Retry → retryPending, and Book Manually → the
 * real fare-proposal flow).
 */
@Composable
fun BubuVoiceScreen(
    bubuChatVm: BubuChatViewModel,
    settingsVm: dz.kherja.app.ui.viewmodel.SettingsViewModel,
    navController: NavController,
    onBookRide: () -> Unit
) {
    val messages by bubuChatVm.messages.collectAsState()
    val isTyping by bubuChatVm.isTyping.collectAsState()
    val error by bubuChatVm.error.collectAsState()
    var voiceTapped by remember { mutableStateOf(false) }
    val hasConversation = messages.any { it.isUser || (!it.isGreeting && it.text != null) }
    Column(
        modifier = Modifier.fillMaxSize().premiumPageBackground().padding(ScreenPadding)
            .verticalScroll(rememberScrollState())
    ) {
        OfflineBanner()
        Text(stringResource(R.string.stitch_ai_voice_title), style = MaterialTheme.typography.headlineSmall)
        Spacer(modifier = Modifier.height(CardGap))
        GlassCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.stitch_ai_voice_listening), style = MaterialTheme.typography.titleMedium, color = DarkNavy)
                    Text(
                        stringResource(R.string.stitch_ai_voice_example),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                    Text(
                        stringResource(R.string.stitch_ai_voice_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = SecondaryGray,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                IconButton(onClick = { voiceTapped = true }) {
                    Icon(
                        imageVector = Icons.Filled.Mic,
                        contentDescription = stringResource(R.string.stitch_ai_voice_listening),
                        tint = RoyalBlue,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }
        }
        if (voiceTapped) {
            Spacer(modifier = Modifier.height(8.dp))
            BubuFeedbackBanner(
                kind = BubuFeedbackKind.Info,
                message = stringResource(R.string.stitch_ai_voice_unavailable) + ". " +
                    stringResource(R.string.stitch_ai_voice_unavailable_body)
            )
            Spacer(modifier = Modifier.height(8.dp))
            BubuSecondaryButton(
                text = stringResource(R.string.bubu_chat_title),
                onClick = { navController.navigate(Routes.BUBU_CHAT) }
            )
        }
        Spacer(modifier = Modifier.height(CardGap))
        if (isTyping) {
            BubuCard {
                Text(stringResource(R.string.stitch_ai_voice_checking), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.stitch_ai_voice_checking_sub),
                    style = MaterialTheme.typography.bodySmall,
                    color = SecondaryGray,
                    modifier = Modifier.padding(top = 4.dp)
                )
                TypingDots(settingsVm = settingsVm)
            }
        } else if (!hasConversation) {
            BubuCard {
                Text(stringResource(R.string.stitch_ai_voice_empty), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.stitch_ai_voice_empty_sub),
                    style = MaterialTheme.typography.bodySmall,
                    color = SecondaryGray,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
        if (error != null) {
            Spacer(modifier = Modifier.height(CardGap))
            BubuCard {
                Text(
                    stringResource(R.string.stitch_ai_voice_down),
                    style = MaterialTheme.typography.titleMedium,
                    color = Burgundy
                )
                Text(
                    stringResource(R.string.stitch_ai_voice_down_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = SecondaryGray,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row {
                BubuSecondaryButton(
                    text = stringResource(R.string.common_retry),
                    onClick = { bubuChatVm.retryPending() },
                    modifier = Modifier.weight(1f).padding(end = 4.dp)
                )
                BubuPrimaryButton(
                    text = stringResource(R.string.stitch_ai_voice_book),
                    onClick = onBookRide,
                    modifier = Modifier.weight(1f).padding(start = 4.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(CardGap))
        BubuSecondaryButton(
            text = stringResource(R.string.common_cancel),
            onClick = { navController.popBackStack() }
        )
    }
}
