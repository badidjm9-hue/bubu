@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package dz.kherja.app.ui.screens.passenger.ai

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dz.kherja.app.R
import dz.kherja.app.data.ai.AiConversation
import dz.kherja.app.data.ai.AiFailure
import dz.kherja.app.data.ai.Routine
import dz.kherja.app.data.ai.RoutineDraft
import dz.kherja.app.data.ai.ScheduledRide
import dz.kherja.app.data.ai.driverBrief
import dz.kherja.app.ui.glass.*
import dz.kherja.app.ui.glass.Text

@Composable private fun Failure(f: AiFailure?, prefix: Int? = null) {
    if (f != null) BubuNoticeBanner(aiFailureText(f), BubuStatus.Danger, icon = "error_circle")
}

// ============================================================================ conversations list
@Composable
fun AiHistoryContent(state: AiChatState, offline: Boolean, onBack: () -> Unit, onOpen: (String) -> Unit, onDelete: (String) -> Unit, onDeleteAll: () -> Unit, onNew: () -> Unit, onRetry: () -> Unit) {
    var del by remember { mutableStateOf<String?>(null) }; var all by remember { mutableStateOf(false) }
    BubuPage(stringResource(R.string.ai_hist_title), onBack = onBack, backDescription = stringResource(R.string.ai_back),
        footer = { BubuButton(stringResource(R.string.ai_new_chat), onNew, leadingIcon = "add") }) {
        if (offline) BubuNoticeBanner(stringResource(R.string.ai_err_offline), BubuStatus.Warning, icon = "offline")
        when {
            state.historyLoading && state.history.isEmpty() -> { SkeletonCard(); SkeletonCard() }
            state.historyError != null && state.history.isEmpty() -> ErrorState(stringResource(R.string.ai_loading_failed), retryText = stringResource(R.string.ai_try_again), onRetry = onRetry)
            state.history.isEmpty() -> EmptyState(stringResource(R.string.ai_hist_empty), body = stringResource(R.string.ai_hist_empty_body))
            else -> {
                state.history.forEach { c: AiConversation ->
                    GlassListRow(c.title?.takeIf { it.isNotBlank() } ?: stringResource(R.string.ai_untitled), subtitle = c.updatedAt.take(16).replace('T', ' '), icon = "chat", onClick = { onOpen(c.id) },
                        trailing = { GlassIconButton("delete", { del = c.id }, contentDescription = stringResource(R.string.ai_delete)) })
                }
                BubuButton(stringResource(R.string.ai_delete_all), { all = true }, style = BubuButtonStyle.Ghost, height = 48.dp)
            }
        }
    }
    del?.let { id -> BubuDialog(stringResource(R.string.ai_delete_title), { del = null }, message = stringResource(R.string.ai_delete_body), icon = "delete", destructive = true, confirmText = stringResource(R.string.ai_delete), onConfirm = { onDelete(id); del = null }, dismissText = stringResource(R.string.ai_cancel)) }
    if (all) BubuDialog(stringResource(R.string.ai_delete_all_title), { all = false }, message = stringResource(R.string.ai_delete_body), icon = "delete", destructive = true, confirmText = stringResource(R.string.ai_delete_all), onConfirm = { onDeleteAll(); all = false }, dismissText = stringResource(R.string.ai_cancel))
}

// ============================================================================ scheduled rides
@Composable
private fun stageLabel(s: RideStage) = stringResource(when (s) {
    RideStage.SEARCHING, RideStage.PROPOSED -> R.string.sr_stage_searching; RideStage.ASSIGNED -> R.string.sr_stage_assigned; RideStage.ACTIVE -> R.string.sr_stage_active
    RideStage.COMPLETED -> R.string.sr_stage_completed; RideStage.CANCELLED -> R.string.sr_stage_cancelled; RideStage.NO_DRIVER -> R.string.sr_stage_nodriver
})

@Composable
fun ScheduledRidesContent(state: ScheduledState, offline: Boolean, focusId: String?, onBack: () -> Unit, onRetry: () -> Unit, onAskAi: () -> Unit, onCancel: (String) -> Unit, onReschedule: (String, String, String) -> Unit) {
    var cancelId by remember { mutableStateOf<String?>(null) }; var editId by remember { mutableStateOf<String?>(null) }
    BubuPage(stringResource(R.string.sr_title), onBack = onBack, backDescription = stringResource(R.string.ai_back), subtitle = stringResource(R.string.sr_tz),
        footer = { BubuButton(stringResource(R.string.sr_ask_ai), onAskAi, style = BubuButtonStyle.Glass, height = 50.dp, leadingIcon = "auto_awesome") }) {
        if (offline) BubuNoticeBanner(stringResource(R.string.ai_err_offline), BubuStatus.Warning, icon = "offline")
        Failure(state.actionError)
        if (state.doneNotice) BubuNoticeBanner(stringResource(R.string.sr_saved_ok), BubuStatus.Success, icon = "check_circle")
        when {
            state.loading -> { SkeletonCard(); SkeletonCard() }
            state.error != null -> ErrorState(stringResource(R.string.ai_loading_failed), retryText = stringResource(R.string.ai_try_again), onRetry = onRetry)
            state.rides.isEmpty() -> EmptyState(stringResource(R.string.sr_empty), body = stringResource(R.string.sr_empty_body))
            else -> state.rides.forEach { r -> RideCard(r, r.id == focusId, state.busyId == r.id, { cancelId = r.id }, { editId = r.id }) }
        }
    }
    cancelId?.let { id -> BubuDialog(stringResource(R.string.sr_cancel_title), { cancelId = null }, message = stringResource(R.string.sr_cancel_body), icon = "cancel", destructive = true,
        confirmText = stringResource(R.string.sr_cancel), onConfirm = { onCancel(id); cancelId = null }, dismissText = stringResource(R.string.sr_keep)) }
    editId?.let { id ->
        val ride = state.rides.firstOrNull { it.id == id }; val init = ride?.let { splitWhenLocal(it.whenLocal) }
        var d by remember(id) { mutableStateOf(init?.first.orEmpty()) }; var t by remember(id) { mutableStateOf(init?.second.orEmpty()) }
        BubuDialog(stringResource(R.string.sr_change_time), { editId = null }, confirmText = stringResource(R.string.sr_save), onConfirm = { if (d.length == 10 && t.length == 5) { onReschedule(id, d, t); editId = null } }, dismissText = stringResource(R.string.ai_cancel)) {
            BubuTextField(d, { d = it.take(10) }, label = stringResource(R.string.sr_date), keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Number))
            BubuTextField(t, { t = it.take(5) }, label = stringResource(R.string.sr_time), keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Number))
        }
    }
}

@Composable
private fun RideCard(r: ScheduledRide, focus: Boolean, busy: Boolean, onCancel: () -> Unit, onEdit: () -> Unit) {
    val stage = rideStage(r.status, r.assignment)
    val badge = when (stage) { RideStage.ASSIGNED -> BubuStatus.Success; RideStage.NO_DRIVER -> BubuStatus.Danger; RideStage.CANCELLED, RideStage.COMPLETED -> BubuStatus.Neutral; RideStage.ACTIVE -> BubuStatus.Info; else -> BubuStatus.Warning }
    GlassCard(Modifier.fillMaxWidth(), strong = focus) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(r.whenLocal, style = BubuType.section, modifier = Modifier.weight(1f))
                StatusBadge(stageLabel(stage), badge)
            }
            BubuRouteCard(r.pickup.addressText, r.dropoff.addressText)
            r.fareEstimateDzd?.let { Text(stringResource(R.string.sr_fare, money(it)), style = BubuType.bodySm) }
            if (r.routineId != null) Text(stringResource(R.string.sr_from_routine), style = BubuType.caption)
            r.driverBrief()?.takeIf { stage == RideStage.ASSIGNED || stage == RideStage.ACTIVE }?.let { d -> Column { Text(d.name, style = BubuType.label); Text(listOfNotNull(d.rating?.let { "★ $it" }, d.vehicle).joinToString("  "), style = BubuType.bodySm) } }
            if (stage == RideStage.SEARCHING) Text(stringResource(R.string.sr_searching_note), style = BubuType.caption)
            if (stage == RideStage.NO_DRIVER) Text(stringResource(R.string.sr_nodriver_note), style = BubuType.caption)
            if (rideEditable(stage)) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BubuButton(stringResource(R.string.sr_change_time), onEdit, Modifier.weight(1f), style = BubuButtonStyle.Glass, height = 48.dp, enabled = !busy)
                BubuButton(stringResource(R.string.sr_cancel), onCancel, Modifier.weight(1f), style = BubuButtonStyle.Ghost, height = 48.dp, enabled = !busy, loading = busy)
            }
        }
    }
}

// ============================================================================ routines
@Composable
private fun scheduleText(r: Routine): String {
    val at = stringResource(R.string.rt_at, r.time)
    val what = when (r.frequency) {
        "daily" -> stringResource(R.string.rt_daily)
        "monthly" -> stringResource(R.string.rt_dom, r.dayOfMonth ?: 1)
        else -> (r.weekdays ?: emptyList()).map { stringResource(wdRes(it)) }.joinToString(" · ")
    }
    return "$what  $at"
}
private fun wdRes(i: Int) = when (i) { 1 -> R.string.rt_wd_1; 2 -> R.string.rt_wd_2; 3 -> R.string.rt_wd_3; 4 -> R.string.rt_wd_4; 5 -> R.string.rt_wd_5; 6 -> R.string.rt_wd_6; else -> R.string.rt_wd_7 }

@Composable
fun RoutinesContent(state: RoutinesState, offline: Boolean, onBack: () -> Unit, onRetry: () -> Unit, onByChat: () -> Unit, onByForm: () -> Unit, onPause: (String) -> Unit, onResume: (String) -> Unit,
                    onSkip: (String, String, Boolean) -> Unit, onEdit: (String) -> Unit, onDelete: (String) -> Unit) {
    var delId by remember { mutableStateOf<String?>(null) }; var skipId by remember { mutableStateOf<String?>(null) }
    BubuPage(stringResource(R.string.rt_title), onBack = onBack, backDescription = stringResource(R.string.ai_back),
        footer = { BubuButton(stringResource(R.string.rt_by_chat), onByChat, leadingIcon = "auto_awesome"); BubuButton(stringResource(R.string.rt_by_form), onByForm, style = BubuButtonStyle.Glass, height = 48.dp, leadingIcon = "edit") }) {
        if (offline) BubuNoticeBanner(stringResource(R.string.ai_err_offline), BubuStatus.Warning, icon = "offline")
        Failure(state.actionError)
        when {
            state.loading -> { SkeletonCard(); SkeletonCard() }
            state.error != null -> ErrorState(stringResource(R.string.ai_loading_failed), retryText = stringResource(R.string.ai_try_again), onRetry = onRetry)
            state.routines.isEmpty() -> EmptyState(stringResource(R.string.rt_empty), body = stringResource(R.string.rt_empty_body))
            else -> state.routines.forEach { r ->
                val paused = r.status == "paused"; val busy = state.busyId == r.id
                GlassCard(Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(r.name?.takeIf { it.isNotBlank() } ?: scheduleText(r), style = BubuType.section, modifier = Modifier.weight(1f), maxLines = 2)
                            StatusBadge(stringResource(if (paused) R.string.rt_paused else R.string.rt_active), if (paused) BubuStatus.Warning else BubuStatus.Success)
                        }
                        if (!r.name.isNullOrBlank()) Text(scheduleText(r), style = BubuType.bodySm)
                        BubuRouteCard(r.pickup.addressText, r.dropoff.addressText)
                        Text(if (r.endDate != null) stringResource(R.string.rt_window, r.startDate, r.endDate) else stringResource(R.string.rt_window_open, r.startDate), style = BubuType.caption)
                        val occ = r.upcoming.take(5)
                        if (occ.isNotEmpty()) {
                            Text(stringResource(R.string.rt_next), style = BubuType.label)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                occ.forEach { o -> StatusBadge("${o.date.takeLast(5)} · ${occLabel(o.status)}", when (o.status) { "generated" -> BubuStatus.Info; "skipped", "cancelled" -> BubuStatus.Neutral; else -> BubuStatus.Warning }) }
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            BubuChoiceChip(stringResource(if (paused) R.string.rt_resume else R.string.rt_pause), false, { if (!busy) (if (paused) onResume(r.id) else onPause(r.id)) }, icon = if (paused) "sync" else "hourglass_top")
                            BubuChoiceChip(stringResource(R.string.rt_skip), false, { skipId = r.id }, icon = "cancel")
                            BubuChoiceChip(stringResource(R.string.rt_edit), false, { onEdit(r.id) }, icon = "edit")
                            BubuChoiceChip(stringResource(R.string.rt_delete), false, { delId = r.id }, icon = "delete")
                        }
                    }
                }
            }
        }
    }
    delId?.let { id -> BubuDialog(stringResource(R.string.rt_delete_title), { delId = null }, message = stringResource(R.string.rt_delete_body), icon = "delete", destructive = true, confirmText = stringResource(R.string.rt_delete), onConfirm = { onDelete(id); delId = null }, dismissText = stringResource(R.string.ai_cancel)) }
    skipId?.let { id ->
        val r = state.routines.firstOrNull { it.id == id }
        BubuDialog(stringResource(R.string.rt_skip_title), { skipId = null }, confirmText = stringResource(R.string.ai_back), onConfirm = { skipId = null }) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                r?.upcoming?.filter { it.status in setOf("generated", "skipped", "paused") }?.take(10)?.forEach { o ->
                    val skipped = o.status == "skipped"
                    BubuChoiceChip(if (skipped) "${o.date.takeLast(5)} · ${stringResource(R.string.rt_unskip)}" else o.date.takeLast(5), skipped, { onSkip(id, o.date, !skipped); skipId = null })
                }
            }
        }
    }
}
@Composable private fun occLabel(s: String) = stringResource(when (s) { "generated" -> R.string.rt_occ_generated; "skipped" -> R.string.rt_occ_skipped; "cancelled" -> R.string.rt_occ_cancelled; else -> R.string.rt_occ_paused })

@Composable
fun RoutineFormContent(editing: Boolean, draft: RoutineDraft, saving: Boolean, error: AiFailure?, offline: Boolean, onChange: (RoutineDraft) -> Unit, onBack: () -> Unit, onSave: () -> Unit) {
    BubuPage(stringResource(if (editing) R.string.rt_form_edit else R.string.rt_form_new), onBack = onBack, backDescription = stringResource(R.string.ai_back), subtitle = stringResource(R.string.sr_tz),
        footer = { BubuButton(stringResource(R.string.rt_save), onSave, enabled = draft.isValid && !offline, loading = saving) }) {
        if (offline) BubuNoticeBanner(stringResource(R.string.ai_err_offline), BubuStatus.Warning, icon = "offline")
        Failure(error)
        BubuTextField(draft.name, { onChange(draft.copy(name = it.take(80))) }, label = stringResource(R.string.rt_name))
        BubuTextField(draft.pickup, { onChange(draft.copy(pickup = it)) }, label = stringResource(R.string.ai_from), leadingIcon = "pickup_location")
        BubuTextField(draft.dropoff, { onChange(draft.copy(dropoff = it)) }, label = stringResource(R.string.ai_to), leadingIcon = "destination")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            BubuChoiceChip(stringResource(R.string.ai_car), draft.vehicleType == "car", { onChange(draft.copy(vehicleType = "car")) })
            BubuChoiceChip(stringResource(R.string.ai_moto), draft.vehicleType == "motorcycle", { onChange(draft.copy(vehicleType = "motorcycle")) })
            BubuChoiceChip(stringResource(R.string.ai_cash), draft.paymentMethod == "cash", { onChange(draft.copy(paymentMethod = "cash")) })
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("daily" to R.string.rt_daily, "weekly" to R.string.rt_weekly, "monthly" to R.string.rt_monthly).forEach { (f, r) -> BubuChoiceChip(stringResource(r), draft.frequency == f, { onChange(draft.copy(frequency = f)) }) }
        }
        if (draft.frequency == "weekly") FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            (1..7).forEach { d -> BubuChoiceChip(stringResource(wdRes(d)), d in draft.weekdays, { onChange(draft.copy(weekdays = if (d in draft.weekdays) draft.weekdays - d else draft.weekdays + d)) }) }
        }
        if (draft.frequency == "monthly") BubuTextField(draft.dayOfMonth?.toString().orEmpty(), { onChange(draft.copy(dayOfMonth = it.filter(Char::isDigit).take(2).toIntOrNull())) }, label = stringResource(R.string.rt_dom_label), keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Number))
        BubuTextField(draft.time, { onChange(draft.copy(time = it.take(5))) }, label = stringResource(R.string.rt_time), keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Number))
        if (!editing) BubuTextField(draft.startDate, { onChange(draft.copy(startDate = it.take(10))) }, label = stringResource(R.string.rt_start), keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Number))
        BubuTextField(draft.endDate.orEmpty(), { onChange(draft.copy(endDate = it.take(10).ifBlank { null })) }, label = stringResource(R.string.rt_end), keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Number))
    }
}

// ============================================================================ memory & preferences
@Composable
fun MemoryContent(state: MemoryState, offline: Boolean, onBack: () -> Unit, onRetry: () -> Unit, onMemory: (Boolean) -> Unit, onProactive: (Boolean) -> Unit, onSet: (String, String) -> Unit,
                  onForget: (String) -> Unit, onForgetAll: () -> Unit, onWithdraw: () -> Unit) {
    val p = state.prefs
    var edit by remember { mutableStateOf<String?>(null) }; var confirmAll by remember { mutableStateOf(false) }; var withdraw by remember { mutableStateOf(false) }
    BubuPage(stringResource(R.string.mem_title), onBack = onBack, backDescription = stringResource(R.string.ai_back)) {
        if (offline) BubuNoticeBanner(stringResource(R.string.ai_err_offline), BubuStatus.Warning, icon = "offline")
        Failure(state.actionError)
        Text(stringResource(R.string.mem_intro), style = BubuType.body)
        when {
            state.loading -> { SkeletonCard(); SkeletonCard() }
            state.error != null -> ErrorState(stringResource(R.string.ai_loading_failed), retryText = stringResource(R.string.ai_try_again), onRetry = onRetry)
            else -> {
                GlassToggleRow(stringResource(R.string.mem_toggle), p.memoryEnabled, { if (!state.busy) onMemory(it) }, subtitle = stringResource(R.string.mem_toggle_sub), icon = "auto_awesome")
                if (!p.memoryEnabled) Text(stringResource(R.string.mem_off), style = BubuType.caption)
                else {
                    val keys = PrefsView.memoryKeys(p)
                    if (keys.isEmpty()) Text(stringResource(R.string.mem_empty), style = BubuType.bodySm)
                    keys.forEach { k -> MemRow(k, p, { edit = k }, { onForget(k) }) }
                    if (keys.isNotEmpty()) BubuButton(stringResource(R.string.mem_forget_all), { confirmAll = true }, style = BubuButtonStyle.Ghost, height = 48.dp)
                }
                GlassToggleRow(stringResource(R.string.mem_proactive), PrefsView.bool(p, "proactive_notifications") ?: true, { if (!state.busy) onProactive(it) }, subtitle = stringResource(R.string.mem_proactive_sub), icon = "notifications")
                PrefsView.quiet(p).let { (s, e) -> Text(stringResource(R.string.mem_quiet, s, e), style = BubuType.caption) }
                BubuButton(stringResource(R.string.mem_withdraw), { withdraw = true }, style = BubuButtonStyle.Glass, height = 48.dp)
            }
        }
    }
    edit?.let { k -> MemEdit(k, p, { edit = null }) { v -> onSet(k, v); edit = null } }
    if (confirmAll) BubuDialog(stringResource(R.string.mem_forget_all_title), { confirmAll = false }, icon = "delete", destructive = true, confirmText = stringResource(R.string.mem_forget_all), onConfirm = { onForgetAll(); confirmAll = false }, dismissText = stringResource(R.string.ai_cancel))
    if (withdraw) BubuDialog(stringResource(R.string.mem_withdraw_title), { withdraw = false }, message = stringResource(R.string.mem_withdraw_body), confirmText = stringResource(R.string.mem_withdraw), onConfirm = { onWithdraw(); withdraw = false }, dismissText = stringResource(R.string.ai_cancel))
}

@Composable
private fun memLabel(k: String) = stringResource(when (k) { "home" -> R.string.mem_home; "work" -> R.string.mem_work; "preferred_vehicle" -> R.string.mem_vehicle; "preferred_payment" -> R.string.mem_payment; "preferred_language" -> R.string.mem_language; else -> R.string.mem_destinations })

@Composable
private fun memValue(k: String, p: dz.kherja.app.data.ai.AiPrefs): String = when (k) {
    "home", "work" -> PrefsView.place(p, k).orEmpty()
    "preferred_vehicle" -> stringResource(if (PrefsView.text(p, k) == "motorcycle") R.string.ai_moto else R.string.ai_car)
    "preferred_payment" -> stringResource(if (PrefsView.text(p, k) == "digital") R.string.ai_digital else R.string.ai_cash)
    "preferred_language" -> when (PrefsView.text(p, k)) { "ar", "dz" -> stringResource(R.string.mem_lang_ar); "fr" -> stringResource(R.string.mem_lang_fr); else -> stringResource(R.string.mem_lang_en) }
    "usual_destinations" -> PrefsView.destinations(p).joinToString(", ")
    else -> ""
}

@Composable
private fun MemRow(k: String, p: dz.kherja.app.data.ai.AiPrefs, onEdit: () -> Unit, onForget: () -> Unit) {
    val editable = k != "usual_destinations"
    GlassListRow(memLabel(k), subtitle = memValue(k, p), icon = when (k) { "home" -> "home"; "work" -> "work"; else -> "tune" }, onClick = if (editable) onEdit else null,
        trailing = { GlassIconButton("delete", onForget, contentDescription = stringResource(R.string.mem_forget)) })
}

@Composable
private fun MemEdit(k: String, p: dz.kherja.app.data.ai.AiPrefs, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var v by remember(k) { mutableStateOf(if (k == "home" || k == "work") PrefsView.place(p, k).orEmpty() else PrefsView.text(p, k).orEmpty()) }
    BubuBottomSheet(onDismiss) {
        Text(memLabel(k), style = BubuType.heading)
        when (k) {
            "home", "work" -> { BubuTextField(v, { v = it.take(300) }, label = stringResource(R.string.mem_address)); BubuButton(stringResource(R.string.mem_save), { onSave(v) }, enabled = v.trim().length >= 2) }
            else -> {
                val opts = when (k) { "preferred_vehicle" -> listOf("car" to R.string.ai_car, "motorcycle" to R.string.ai_moto); "preferred_payment" -> listOf("cash" to R.string.ai_cash, "digital" to R.string.ai_digital)
                    else -> listOf("ar" to R.string.mem_lang_ar, "fr" to R.string.mem_lang_fr, "en" to R.string.mem_lang_en) }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { opts.forEach { (code, r) -> BubuChoiceChip(stringResource(r), v == code, { v = code }) } }
                BubuButton(stringResource(R.string.mem_save), { onSave(v) }, enabled = v.isNotBlank())
            }
        }
    }
}
