package dz.kherja.app.ui.screens.passenger.ai

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import dz.kherja.app.R
import dz.kherja.app.data.ai.AiRepository
import dz.kherja.app.data.ai.RoutineDraft
import dz.kherja.app.data.api.Capabilities
import dz.kherja.app.ui.glass.BubuTheme
import dz.kherja.app.ui.navigation.Routes
import dz.kherja.app.ui.screens.passenger.glass.rememberContainer
import dz.kherja.app.ui.screens.passenger.glass.rememberOnline
import dz.kherja.app.ui.shared.BubuCompanion
import dz.kherja.app.ui.viewmodel.SettingsViewModel
import dz.kherja.app.viewModelFactory
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonPrimitive
import java.time.LocalDate

object AiRoutes {
    const val HISTORY = "ai_history"
    const val SCHEDULED = "scheduled_rides?focus={focus}"
    const val ROUTINES = "routines"
    const val ROUTINE_FORM = "routine_form?id={id}"
    const val MEMORY = "ai_memory"
    fun scheduled(focus: String? = null) = "scheduled_rides" + (focus?.let { "?focus=$it" } ?: "")
    fun routineForm(id: String? = null) = "routine_form" + (id?.let { "?id=$it" } ?: "")
}

/** Where a tapped notification goes (server `data` ids when the live list is loaded; the list screens otherwise). */
fun aiNotificationRoute(type: String, data: kotlinx.serialization.json.JsonObject?): String? = when (val t = notifTarget(type, data)) {
    is NotifTarget.Ride -> AiRoutes.scheduled(t.id)
    is NotifTarget.RoutineT -> AiRoutes.ROUTINES
    NotifTarget.None -> null
}

@Composable
fun rememberAiRepository(): AiRepository { val c = rememberContainer(); return remember { AiRepository(c.api) } }

/** The one place that creates the chat view model (shared by the chat and history screens). */
@Composable
fun rememberAiChatViewModel(settingsVm: SettingsViewModel): AiChatViewModel {
    val c = rememberContainer(); val ctx = LocalContext.current; val repo = rememberAiRepository()
    return viewModel(key = "ai_chat", factory = viewModelFactory {
        AiChatViewModel(repo, { c.capabilities.capabilities.value.isEnabled(Capabilities.BUBU_AI) }, { c.networkMonitor.isOnline.value }, { settingsVm.language.value.code }, AndroidVoiceEngine(ctx.applicationContext))
    })
}

@Composable
fun AiChatRoute(vm: AiChatViewModel, nav: NavController) {
    val st by vm.state.collectAsState(); val online by rememberOnline(); val ctx = LocalContext.current
    LaunchedEffect(Unit) { vm.open() }
    LaunchedEffect(Unit) { while (true) { delay(15_000); vm.tick() } }
    DisposableEffect(Unit) { onDispose { vm.stopVoice() } } // the microphone never keeps running after the chat is left
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) vm.micTapped() else vm.voiceProblem(VoiceProblem.NO_PERMISSION) }
    fun mic() {
        vm.setVoiceMode(true)
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) vm.micTapped() else perm.launch(Manifest.permission.RECORD_AUDIO)
    }
    val actions = AiChatActions(
        onBack = { nav.popBackStack() }, onHistory = { nav.navigate(AiRoutes.HISTORY) }, onNew = vm::newConversation,
        onInput = vm::setInput, onSend = vm::sendInput, onChip = { t -> vm.setInput(t); vm.sendInput() }, onRetry = vm::retry,
        onConfirm = vm::confirm, onChange = { id -> vm.cancelAction(id); vm.setInput(ctx.getString(R.string.ai_change_prefix)) }, onCancelAction = vm::cancelAction,
        onSpeak = vm::speak, onStopSpeaking = vm::stopSpeaking, onMic = ::mic, onVoiceMode = vm::setVoiceMode, onLive = vm::setLive,
        onReviewEdit = vm::editReview, onReviewSend = vm::sendReview, onReviewDiscard = vm::discardReview, onDismissError = vm::dismissError,
        onRetryGate = vm::open, onAcceptConsent = vm::acceptConsent, onPrivacy = { nav.navigate(Routes.PRIVACY) },
        onOpenSettings = { ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", ctx.packageName, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) },
    )
    BubuTheme { AiChatContent(st, !online && st.gate == Gate.READY, actions) }
}

/** Registers every BUBU AI / scheduling destination on the passenger NavHost. One call site in PassengerGlassFlow. */
fun NavGraphBuilder.aiRoutes(nav: NavController, chatVm: AiChatViewModel, settingsVm: SettingsViewModel) {
    composable(Routes.BUBU_CHAT) { AiChatRoute(chatVm, nav) }
    composable(AiRoutes.HISTORY) {
        val st by chatVm.state.collectAsState(); val online by rememberOnline()
        LaunchedEffect(Unit) { chatVm.loadHistory() }
        BubuTheme { AiHistoryContent(st, !online, { nav.popBackStack() }, { id -> chatVm.openConversation(id); nav.popBackStack() }, { chatVm.deleteConversation(it) }, { chatVm.deleteAll() }, { chatVm.newConversation(); nav.popBackStack() }, chatVm::loadHistory) }
    }
    composable(AiRoutes.SCHEDULED, listOf(navArgument("focus") { type = NavType.StringType; nullable = true; defaultValue = null })) { e ->
        val c = rememberContainer(); val repo = rememberAiRepository(); val online by rememberOnline()
        val vm: ScheduledRidesViewModel = viewModel(factory = viewModelFactory { ScheduledRidesViewModel(repo, { c.networkMonitor.isOnline.value }) })
        val st by vm.state.collectAsState()
        LaunchedEffect(Unit) { vm.load() }
        BubuTheme { ScheduledRidesContent(st, !online, e.arguments?.getString("focus"), { nav.popBackStack() }, vm::load, { nav.navigate(Routes.BUBU_CHAT) }, vm::cancel, vm::reschedule) }
    }
    composable(AiRoutes.ROUTINES) {
        val c = rememberContainer(); val repo = rememberAiRepository(); val online by rememberOnline()
        val vm: RoutinesViewModel = viewModel(factory = viewModelFactory { RoutinesViewModel(repo, { c.networkMonitor.isOnline.value }) })
        val st by vm.state.collectAsState()
        LaunchedEffect(Unit) { vm.load() }
        BubuTheme { RoutinesContent(st, !online, { nav.popBackStack() }, vm::load, { nav.navigate(Routes.BUBU_CHAT) }, { nav.navigate(AiRoutes.routineForm()) }, vm::pause, vm::resume, vm::skipDay, { nav.navigate(AiRoutes.routineForm(it)) }, vm::delete) }
    }
    composable(AiRoutes.ROUTINE_FORM, listOf(navArgument("id") { type = NavType.StringType; nullable = true; defaultValue = null })) { e ->
        val c = rememberContainer(); val repo = rememberAiRepository(); val online by rememberOnline()
        val id = e.arguments?.getString("id")
        val vm: RoutinesViewModel = viewModel(factory = viewModelFactory { RoutinesViewModel(repo, { c.networkMonitor.isOnline.value }) })
        val st by vm.state.collectAsState()
        var draft by remember { mutableStateOf(RoutineDraft("", "", "", startDate = LocalDate.now().toString(), weekdays = setOf(1, 2, 3, 4, 5))) }
        LaunchedEffect(id) { if (id != null) (repo.routine(id) as? dz.kherja.app.data.ai.AiResult.Ok)?.let { draft = it.value.toDraft() } }
        LaunchedEffect(st.saved) { if (st.saved) { vm.clearNotice(); nav.popBackStack() } }
        BubuTheme { RoutineFormContent(id != null, draft, st.saving, st.actionError, !online, { draft = it }, { nav.popBackStack() }, { vm.save(id, draft) }) }
    }
    composable(AiRoutes.MEMORY) {
        val c = rememberContainer(); val repo = rememberAiRepository(); val online by rememberOnline()
        val vm: MemoryViewModel = viewModel(factory = viewModelFactory { MemoryViewModel(repo, { c.networkMonitor.isOnline.value }) })
        val st by vm.state.collectAsState()
        LaunchedEffect(Unit) { vm.load() }
        LaunchedEffect(st.consentWithdrawn) { if (st.consentWithdrawn) nav.popBackStack() }
        BubuTheme { MemoryContent(st, !online, { nav.popBackStack() }, vm::load, vm::setMemory, vm::setProactive,
            { k, v -> vm.setPref(k, if (k == "home" || k == "work") PrefsView.placeValue(v) else JsonPrimitive(v)) }, vm::forget, vm::forgetAll, vm::withdrawConsent) }
    }
}

/** Small, non-obstructive floating entry on the main passenger tabs, above the bottom bar. Renders nothing unless the server reports bubu_ai. */
@Composable
fun AiFab(visible: Boolean, settingsVm: SettingsViewModel, onOpen: () -> Unit, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    if (!visible) return
    Box(modifier.padding(bottom = 92.dp, end = 12.dp, start = 12.dp)) { BubuCompanion(settingsVm = settingsVm, onDismiss = onDismiss, onChatClick = onOpen) }
}
