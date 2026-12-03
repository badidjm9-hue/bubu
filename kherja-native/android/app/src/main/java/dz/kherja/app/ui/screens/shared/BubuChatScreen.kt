package dz.kherja.app.ui.screens.shared

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dz.kherja.app.R
import dz.kherja.app.ui.shared.OfflineBanner
import dz.kherja.app.ui.theme.Burgundy
import dz.kherja.app.ui.theme.BubuPaperPlaneIconButton
import dz.kherja.app.ui.theme.CardBorderGray
import dz.kherja.app.ui.theme.KherjaChip
import dz.kherja.app.ui.theme.RoyalBlue
import dz.kherja.app.ui.theme.softCardShadow
import dz.kherja.app.ui.viewmodel.BubuChatItem
import dz.kherja.app.ui.viewmodel.BubuChatViewModel
import dz.kherja.app.ui.viewmodel.SettingsViewModel
import dz.kherja.app.ui.shared.BubuCard
import dz.kherja.app.ui.theme.PremiumAmber
import dz.kherja.app.ui.theme.PremiumInk
import dz.kherja.app.ui.theme.PremiumSuccessGreen
import dz.kherja.app.ui.theme.SecondaryGray
import dz.kherja.app.ui.theme.premiumPageBackground

/**
 * BUBU AI chat screen (mirrors iOS BubuChatView).
 *
 * Small, non-intrusive: a 48dp BUBU avatar in the header and a 36dp one
 * beside BUBU's bubbles, short lines, quick-action chips. User bubbles
 * are right/blue, BUBU bubbles left/light gray with the BUBU image; each
 * bubble is rounded on three corners and square on the side it comes
 * from, the way chat bubbles read. The typing indicator is three dots
 * that animate only when animations are allowed (user setting + system
 * reduce-motion); otherwise the dots stay still. Opened from the BUBU
 * companion; closed with the × button or back.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BubuChatScreen(
    vm: BubuChatViewModel,
    settingsVm: SettingsViewModel,
    onClose: () -> Unit,
    /**
     * AI02 "Ready to Request?" card: shown when BUBU's latest reply
     * carries a book/negotiate action (the real rule-based backend).
     * Confirming opens the real fare-proposal flow via this callback
     * (MainActivity routes it to the passenger home for riders, the
     * driver home for drivers) — nothing is booked from the chat
     * itself. Null = no prep card (e.g. in contexts without booking).
     */
    onBookRide: (() -> Unit)? = null,
    /** AI01 entry: opens the BUBU AI home screen. Null hides the button. */
    onAiHomeClick: (() -> Unit)? = null
) {
    val messages by vm.messages.collectAsState()
    val inputText by vm.inputText.collectAsState()
    val isTyping by vm.isTyping.collectAsState()
    val error by vm.error.collectAsState()
    val rateLimitSeconds by vm.rateLimitSecondsRemaining.collectAsState()
    val isRateLimited = rateLimitSeconds != null
    val hasPending = messages.any { it.isPending }

    LaunchedEffect(Unit) { vm.loadHistory() }

    val listState = rememberLazyListState()
    LaunchedEffect(messages.size, isTyping) {
        if (messages.isNotEmpty()) {
            listState.scrollToItem(messages.size - 1)
        }
    }

    Column(modifier = Modifier.fillMaxSize().premiumPageBackground()) {
        OfflineBanner()
        BubuCard(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Image(
                    painter = painterResource(R.drawable.bubu),
                    contentDescription = "BUBU",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(48.dp).clip(CircleShape)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.bubu_chat_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .background(PremiumSuccessGreen, CircleShape)
                        .border(1.dp, Color.White, CircleShape)
                )
                Spacer(modifier = Modifier.width(8.dp))
                // AI01 entry (Stitch): BUBU AI home, next to the close button.
                if (onAiHomeClick != null) {
                    OutlinedButton(onClick = onAiHomeClick) {
                        Text(stringResource(R.string.stitch_ai_title))
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                }
                // The close button is icon-only ("×"): without a label TalkBack
                // announces nothing useful.
                val closeLabel = stringResource(R.string.bubu_chat_close)
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.semantics { contentDescription = closeLabel }
                ) {
                    Text("×", style = MaterialTheme.typography.titleLarge)
                }
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(messages, key = { it.id }) { item ->
                MessageRow(item = item, onActionClick = { vm.sendAction(it) })
            }
            if (isTyping) {
                item(key = "typing") {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Image(
                            painter = painterResource(R.drawable.bubu),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(36.dp).clip(CircleShape)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        TypingDots(settingsVm = settingsVm)
                    }
                }
            }
            if (hasPending) {
                item(key = "retry") {
                    OutlinedButton(onClick = { vm.retryPending() }) {
                        Text(stringResource(R.string.bubu_chat_retry))
                    }
                }
            }
        }

        // "bubu_rate_limited" is a sentinel from the ViewModel (it holds no
        // Context): resolve it here so the countdown text is localised and
        // ticks down once a second. Any other error is shown verbatim.
        val errorText = when {
            error == "bubu_rate_limited" ->
                stringResource(R.string.bubu_chat_rate_limited, rateLimitSeconds ?: 0)
            else -> error
        }
        if (errorText != null) {
            Text(
                text = errorText,
                color = Burgundy,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }

        // AI02 "Ready to Request?" card (Stitch): BUBU's latest reply
        // carried a book/negotiate action, so the ride can be prepared —
        // but nothing is booked until the user confirms in the real
        // fare-proposal flow (onBookRide). The server fare and driver
        // dispatch are validated on submission, never here.
        val hasBookAction = onBookRide != null && messages.any { item ->
            !item.isUser && item.actions.any { it.type == "book_ride" || it.type == "negotiate" }
        }
        if (hasBookAction) {
            BubuCard(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text(
                    text = stringResource(R.string.stitch_ai_ready),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = stringResource(R.string.stitch_ai_not_booked),
                    style = MaterialTheme.typography.bodySmall,
                    color = SecondaryGray,
                    modifier = Modifier.padding(top = 4.dp, bottom = 8.dp)
                )
                Text(
                    text = stringResource(R.string.stitch_ai_prepared),
                    style = MaterialTheme.typography.bodySmall,
                    color = SecondaryGray,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                OutlinedButton(onClick = { onBookRide?.invoke() }) {
                    Text(stringResource(R.string.stitch_ai_confirm_request))
                }
            }
        }

        // Quick actions WRAP (FlowRow) instead of scrolling: in the
        // build #15 screenshot the row was a LazyRow and "Track my parcel"
        // was clipped at the right screen edge. All five chips are now
        // fully visible; a chip label never wraps mid-word (KherjaChip).
        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            vm.quickChips.forEach { chipRes ->
                // The chip label is resolved here, in composition, and the
                // resolved text is what is sent as the user message.
                val label = stringResource(chipRes)
                KherjaChip(
                    selected = false,
                    onClick = { if (!isTyping && !isRateLimited) vm.sendChipText(label) },
                    label = label
                )
            }
        }

        BubuCard(
            modifier = Modifier.fillMaxWidth().padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextField(
                    value = inputText,
                    onValueChange = { vm.setInputText(it) },
                    placeholder = { Text(stringResource(R.string.bubu_chat_placeholder)) },
                    modifier = Modifier.weight(1f),
                    singleLine = false,
                    maxLines = 4
                )
                Spacer(modifier = Modifier.width(8.dp))
                // Paper Plane Send moment (UI Moments): the plane pulls
                // back, flies off and returns — the message is sent at
                // once, the flight is feedback only.
                Box(
                    modifier = Modifier.size(48.dp).background(RoyalBlue, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    BubuPaperPlaneIconButton(
                        onSend = { vm.sendInput() },
                        enabled = inputText.trim().isNotEmpty() && !isTyping && !isRateLimited,
                        contentDescription = stringResource(R.string.bubu_chat_send),
                        tint = Color.White
                    )
                }
            }
        }
    }
}

@Composable
private fun MessageRow(
    item: BubuChatItem,
    onActionClick: (dz.kherja.app.data.model.BubuChatAction) -> Unit
) {
    val text = when {
        item.isGreeting -> stringResource(R.string.bubu_chat_greeting)
        item.isOfflineCached -> stringResource(R.string.bubu_chat_offline_reply)
        else -> item.text ?: ""
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (item.isUser) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Bottom
    ) {
        if (!item.isUser) {
            Image(
                painter = painterResource(R.drawable.bubu),
                contentDescription = "BUBU",
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(36.dp).clip(CircleShape)
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Column(
            horizontalAlignment = if (item.isUser) Alignment.End else Alignment.Start,
            modifier = Modifier.fillMaxWidth(0.8f)
        ) {
            // Chat-bubble corners: rounded everywhere except the corner
            // on the side the bubble comes from (bottom-end for the
            // user's blue bubble, bottom-start for BUBU's white one).
            val bubbleShape = if (item.isUser) {
                RoundedCornerShape(16.dp, 16.dp, 4.dp, 16.dp)
            } else {
                RoundedCornerShape(16.dp, 16.dp, 16.dp, 4.dp)
            }
            val bubbleModifier = if (item.isUser) {
                Modifier.softCardShadow(elevation = 2.dp).clip(bubbleShape).background(RoyalBlue)
            } else {
                Modifier
                    .softCardShadow(elevation = 2.dp)
                    .clip(bubbleShape)
                    .background(Color.White)
                    .border(1.dp, CardBorderGray, bubbleShape)
            }
            Box(
                modifier = bubbleModifier.padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(
                    text = text,
                    color = if (item.isUser) Color.White else PremiumInk
                )
            }
            if (item.isOfflineCached) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.bubu_chat_offline_cached),
                    style = MaterialTheme.typography.labelSmall,
                    color = SecondaryGray
                )
            }
            if (item.isPending) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.sync_pending),
                    style = MaterialTheme.typography.labelSmall,
                    color = PremiumAmber
                )
            }
            item.ticketId?.let { ticketId ->
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.bubu_chat_ticket, ticketId),
                    style = MaterialTheme.typography.labelSmall,
                    color = SecondaryGray
                )
            }
            // Action cards from the server: tapping one sends its label as
            // the next message. BUBU only acts after the user taps — it
            // never acts on its own.
            for (action in item.actions) {
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedButton(onClick = { onActionClick(action) }) {
                    Text(action.label)
                }
            }
        }
    }
}

/**
 * Three dots; they pulse in turn only when animations are allowed,
 * otherwise they sit still (reduced motion / animations disabled).
 * Public so other screens (e.g. the negotiation searching state) can
 * reuse the same pattern.
 */
@Composable
fun TypingDots(settingsVm: SettingsViewModel) {
    val animationsAllowed = settingsVm.animationsAllowed
    val transition = rememberInfiniteTransition(label = "bubu-typing")
    val alphas = (0..2).map { index ->
        transition.animateFloat(
            initialValue = 0.35f,
            targetValue = if (animationsAllowed) 1f else 0.35f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 450, delayMillis = index * 150),
                repeatMode = RepeatMode.Reverse
            ),
            label = "bubu-typing-dot-$index"
        )
    }
    val typingLabel = stringResource(R.string.bubu_chat_typing)
    Row(
        modifier = Modifier
            .softCardShadow(elevation = 2.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White)
            .border(1.dp, CardBorderGray, RoundedCornerShape(16.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .semantics { contentDescription = typingLabel },
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (alpha in alphas) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(SecondaryGray.copy(alpha = alpha.value))
            )
        }
    }
}
