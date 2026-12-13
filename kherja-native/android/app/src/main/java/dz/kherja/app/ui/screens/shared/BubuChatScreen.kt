@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package dz.kherja.app.ui.screens.shared

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dz.kherja.app.R
import dz.kherja.app.ui.glass.BubuBackground
import dz.kherja.app.ui.glass.BubuButton
import dz.kherja.app.ui.glass.BubuButtonStyle
import dz.kherja.app.ui.glass.BubuColor
import dz.kherja.app.ui.glass.BubuIcon
import dz.kherja.app.ui.glass.BubuNoticeBanner
import dz.kherja.app.ui.glass.BubuStatus
import dz.kherja.app.ui.glass.BubuTheme
import dz.kherja.app.ui.glass.NBChatBackdrop
import dz.kherja.app.ui.glass.NBChatBubble
import dz.kherja.app.ui.glass.NBChatChip
import dz.kherja.app.ui.glass.NBChatHeader
import dz.kherja.app.ui.glass.NBChatInput
import dz.kherja.app.ui.glass.NBTypingBubble
import dz.kherja.app.ui.glass.BubuType
import dz.kherja.app.ui.glass.GlassIconButton
import dz.kherja.app.ui.glass.Text
import dz.kherja.app.ui.glass.bubuShadow
import dz.kherja.app.ui.glass.pressScale
import dz.kherja.app.ui.screens.passenger.glass.rememberOnline
import dz.kherja.app.ui.viewmodel.BubuChatItem
import dz.kherja.app.ui.viewmodel.BubuChatViewModel
import dz.kherja.app.ui.viewmodel.SettingsViewModel

/** The BUBU assistant mark: aqua gradient disc + sparkle. Vector (sharp), replaces the old pastel mascot bitmap. */
@Composable
fun BubuAiMark(size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier.size(size).bubuShadow(y = 6.dp, blur = 16.dp, shape = CircleShape, color = BubuColor.Blue, alpha = 0.28f).clip(CircleShape)
            .background(Brush.linearGradient(listOf(BubuColor.BlueSoft, BubuColor.Blue))),
        contentAlignment = Alignment.Center
    ) { BubuIcon("auto_awesome", size = size * 0.5f, tint = Color.White, filled = true) }
}

/**
 * BUBU assistant chat — Aqua glass (header with glass back button, white/aqua bubbles, wrapping quick chips, pill input).
 * Behaviour is unchanged from the previous version: offline honesty (pending + canned local reply clearly marked), 429
 * countdown, action buttons only act after a tap.
 */
@Composable
fun BubuChatScreen(vm: BubuChatViewModel, settingsVm: SettingsViewModel, onClose: () -> Unit) {
    val messages by vm.messages.collectAsState()
    val inputText by vm.inputText.collectAsState()
    val isTyping by vm.isTyping.collectAsState()
    val error by vm.error.collectAsState()
    val rateLimitSeconds by vm.rateLimitSecondsRemaining.collectAsState()
    val isRateLimited = rateLimitSeconds != null
    val hasPending = messages.any { it.isPending }
    val online by rememberOnline()

    LaunchedEffect(Unit) { vm.loadHistory() }
    val listState = rememberLazyListState()
    LaunchedEffect(messages.size, isTyping) { if (messages.isNotEmpty()) listState.scrollToItem(messages.size - 1) }

    BubuTheme {
        NBChatBackdrop {
            Column(Modifier.fillMaxSize().navigationBarsPadding().imePadding()) {
                NBChatHeader(
                    stringResource(R.string.bubu_chat_title), stringResource(if (online) R.string.nbr_online else R.string.bubu_chat_offline_cached), online,
                    stringResource(R.string.bubu_chat_close), onClose,
                )
                if (!online) BubuNoticeBanner(stringResource(R.string.bubu_chat_offline_cached), BubuStatus.Warning, Modifier.padding(horizontal = 16.dp).padding(top = 10.dp), icon = "cloud_off")

                LazyColumn(
                    state = listState, modifier = Modifier.weight(1f).padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 18.dp, bottom = 12.dp),
                ) {
                    items(messages, key = { it.id }) { item -> MessageRow(item) { vm.sendAction(it) } }
                    if (isTyping) item(key = "typing") { NBTypingBubble(stringResource(R.string.bubu_chat_typing), animate = settingsVm.animationsAllowed) }
                    if (hasPending) item(key = "retry") { NBChatChip(stringResource(R.string.bubu_chat_retry), { vm.retryPending() }, accent = false) }
                }

                val errorText = when (error) { "bubu_rate_limited" -> stringResource(R.string.bubu_chat_rate_limited, rateLimitSeconds ?: 0); else -> error }
                if (errorText != null) BubuNoticeBanner(errorText, BubuStatus.Danger, Modifier.padding(horizontal = 16.dp, vertical = 4.dp), icon = "error_circle")

                FlowRow(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    vm.quickChips.forEach { chipRes ->
                        val label = stringResource(chipRes)
                        NBChatChip(label, { if (!isTyping && !isRateLimited) vm.sendChipText(label) })
                    }
                }

                // input bar
                val canSend = inputText.trim().isNotEmpty() && !isTyping && !isRateLimited
                NBChatInput(
                    inputText, { vm.setInputText(it) }, stringResource(R.string.bubu_chat_placeholder), stringResource(R.string.bubu_chat_send), { vm.sendInput() },
                    Modifier.padding(horizontal = 14.dp, vertical = 10.dp), canSend = canSend,
                )
            }
        }
    }
}

@Composable
private fun MessageRow(item: BubuChatItem, onActionClick: (dz.kherja.app.data.model.BubuChatAction) -> Unit) {
    val text = when {
        item.isGreeting -> stringResource(R.string.bubu_chat_greeting)
        item.isOfflineCached -> stringResource(R.string.bubu_chat_offline_reply)
        else -> item.text ?: ""
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (item.isUser) Arrangement.End else Arrangement.Start, verticalAlignment = Alignment.Bottom) {
        Column(horizontalAlignment = if (item.isUser) Alignment.End else Alignment.Start, verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth(0.88f)) {
            NBChatBubble(text, item.isUser)
            if (item.isOfflineCached) Text(stringResource(R.string.bubu_chat_offline_cached), style = BubuType.caption.copy(color = Color(0xFF5B6782)))
            if (item.isPending) Text(stringResource(R.string.sync_pending), style = BubuType.caption.copy(color = Color(0xFFFFC46B)))
            item.ticketId?.let { Text(stringResource(R.string.bubu_chat_ticket, it), style = BubuType.caption.copy(color = Color(0xFF5B6782))) }
            // Action cards from the server: BUBU only acts after the user taps one.
            for (action in item.actions) NBChatChip(action.label, { onActionClick(action) })
        }
    }
}

/**
 * Three dots; they pulse in turn only when animations are allowed, otherwise they sit still (reduced motion / animations
 * disabled). Public so other screens (e.g. the negotiation searching state) can reuse the same pattern.
 */
@Composable
fun TypingDots(settingsVm: SettingsViewModel) {
    val animationsAllowed = settingsVm.animationsAllowed
    val transition = rememberInfiniteTransition(label = "bubu-typing")
    val alphas = (0..2).map { index ->
        transition.animateFloat(
            initialValue = 0.35f, targetValue = if (animationsAllowed) 1f else 0.35f,
            animationSpec = infiniteRepeatable(tween(450, delayMillis = index * 150), RepeatMode.Reverse), label = "bubu-typing-dot-$index"
        )
    }
    val typingLabel = stringResource(R.string.bubu_chat_typing)
    val shape = RoundedCornerShape(20.dp)
    Row(
        Modifier.bubuShadow(y = 6.dp, blur = 16.dp, shape = shape, color = BubuColor.Blue, alpha = 0.10f).clip(shape).background(BubuColor.Card)
            .padding(horizontal = 14.dp, vertical = 14.dp).semantics { contentDescription = typingLabel },
        horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically
    ) { for (a in alphas) Box(Modifier.size(8.dp).clip(CircleShape).background(BubuColor.Blue.copy(alpha = a.value))) }
}
