package dz.kherja.app.ui.screens.shared

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.fillMaxSize
import dz.kherja.app.ui.glass.motion.BubuEnterItem
import dz.kherja.app.ui.glass.BubuBackground
import dz.kherja.app.ui.glass.AquaHeader
import dz.kherja.app.ui.glass.AquaCurveHeader
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dz.kherja.app.R
import dz.kherja.app.data.model.Language
import dz.kherja.app.i18n.AppLocale
import dz.kherja.app.ui.glass.BubuArabicFamily
import dz.kherja.app.ui.glass.BubuButton
import dz.kherja.app.ui.glass.BubuButtonStyle
import dz.kherja.app.ui.glass.BubuColor
import dz.kherja.app.ui.glass.BubuIcon
import dz.kherja.app.ui.glass.BubuLatinFamily
import dz.kherja.app.ui.glass.BubuPageDots
import dz.kherja.app.ui.glass.BubuRadius
import dz.kherja.app.ui.glass.BubuTheme
import dz.kherja.app.ui.glass.BubuType
import dz.kherja.app.ui.glass.GlassCard
import dz.kherja.app.ui.glass.Text
import dz.kherja.app.ui.glass.bubuShadow
import dz.kherja.app.ui.glass.drawBubuCar
import dz.kherja.app.ui.glass.drawBubuParcel
import dz.kherja.app.ui.glass.drawBubuScooter
import dz.kherja.app.ui.glass.motion.LocalReduceMotion
import dz.kherja.app.ui.glass.pressScale
import dz.kherja.app.ui.screens.passenger.glass.StitchPage
import dz.kherja.app.ui.screens.safety.AppMark
import dz.kherja.app.ui.viewmodel.SettingsViewModel
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

/** Pre-login stages: splash → (first launch) language → (passenger app) 3 intro pages → done. */
private const val ST_SPLASH = 0
private const val ST_LANGUAGE = 1
private const val ST_PAGES = 2
private const val ST_CONSENT = 3

/**
 * BUBU pre-login flow (both apps). Returning users see only the short splash settle. First launch: the full Aqua splash,
 * then the language chooser (applies immediately, app-wide), then — passenger app only — three intro pages.
 * [onFinished] is called once (the caller persists "onboarding seen"). State is saveable: choosing a language re-creates
 * the Activity and the flow resumes on the same step.
 */
@OptIn(ExperimentalAnimationApi::class)
@Composable
fun BubuIntroFlow(settingsVm: SettingsViewModel, firstLaunch: Boolean, legalVm: dz.kherja.app.ui.viewmodel.LegalViewModel? = null, consent: dz.kherja.app.data.local.ConsentStore? = null, onFinished: () -> Unit) {
    var stage by rememberSaveable { mutableIntStateOf(ST_SPLASH) }
    var page by rememberSaveable { mutableIntStateOf(0) }
    val language by settingsVm.language.collectAsState()
    val reduced = LocalReduceMotion.current
    val needsConsent = remember { consent?.needsConsent ?: false }
    BubuTheme {
        // fade-through between steps (surface tokens); the splash's own water wash lands on the same background
        AnimatedContent(
            stage,
            transitionSpec = {
                if (reduced || (dz.kherja.app.ui.glass.BubuThemeMode.pop && initialState == ST_SPLASH)) (fadeIn(tween(0)) togetherWith fadeOut(tween(0)))
                else fadeIn(tween(280, delayMillis = 90)) togetherWith fadeOut(tween(180))
            },
            label = "intro"
        ) { s ->
            when (s) {
                ST_SPLASH -> {
                    val after = { if (firstLaunch) stage = ST_LANGUAGE else if (needsConsent) stage = ST_CONSENT else onFinished() }
                    val ctx = androidx.compose.ui.platform.LocalContext.current
                    val style by settingsVm.splashStyle.collectAsState(); val soundPref by settingsVm.splashSound.collectAsState()
                    // Decided once per intro: Classic video only when chosen AND playable; any failure falls back to the Aqua splash.
                    var classicFailed by rememberSaveable { mutableStateOf(false) }
                    val plan = remember(style, classicFailed) {
                        SplashChoice.plan(if (classicFailed) SplashStyle.AQUA else style, reduced || settingsVm.systemReduceMotionOn,
                            ctx.resources.getIdentifier("bubu_splash_scare_final", "raw", ctx.packageName) != 0, soundPref, deviceIsSilent(ctx))
                    }
                    when (val p = plan) {
                        is SplashPlan.Classic -> ClassicBubuSplash(p.withSound, onFinished = after, onFallback = { classicFailed = true })
                        SplashPlan.Aqua -> if (dz.kherja.app.ui.glass.BubuThemeMode.pop) BubuPopSplash(onFinished = after, fast = !firstLaunch) else BubuAquaSplash(firstLaunch = firstLaunch, onFinished = after)
                    }
                }
                ST_LANGUAGE -> BubuLanguageChooser(
                    selected = language,
                    onSelect = settingsVm::setLanguage,
                    onContinue = { stage = ST_CONSENT }
                )
                ST_CONSENT -> {
                    val doc by (legalVm?.document ?: kotlinx.coroutines.flow.MutableStateFlow<dz.kherja.app.data.model.LegalDocument?>(null)).collectAsState()
                    val loading by (legalVm?.isLoading ?: kotlinx.coroutines.flow.MutableStateFlow(false)).collectAsState()
                    val cached by (legalVm?.isCachedCopy ?: kotlinx.coroutines.flow.MutableStateFlow(false)).collectAsState()
                    BubuConsentScreen(
                        onAccept = { consent?.accept(); if (firstLaunch && !dz.kherja.app.AppFlavor.IS_DRIVER_APP) stage = ST_PAGES else onFinished() },
                        policy = ConsentPolicyState(doc?.body, doc?.updatedAt, loading, cached), onLoadPolicy = { legalVm?.load("privacy", language) }
                    )
                }
                else -> BubuIntroPages(
                    page = page, onPage = { page = it.coerceIn(0, INTRO_PAGES - 1) },
                    onSkip = onFinished, onNext = { if (page >= INTRO_PAGES - 1) onFinished() else page++ }
                )
            }
        }
    }
}

// ============================================================================ language chooser
/**
 * First-run language chooser (design-reference p07, enlarged for readability): three big cards with the NATIVE names
 * (العربية · Français · English), a title shown in all three languages, one tap selects AND applies the language
 * (the screen re-renders in it, RTL for Arabic), then Continue. The device language is pre-selected, so zero taps also works.
 */
@Composable
fun BubuLanguageChooser(selected: Language, onSelect: (Language) -> Unit, onContinue: () -> Unit, frame: Long? = null) {
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val headerH = top + AquaHeader.HeightDp.dp
    BubuBackground {
        // the splash's curved aqua shape, now the screen header; the logo sits where the splash left it (shared-element hand-off)
        AquaCurveHeader()
        Box(Modifier.align(Alignment.TopCenter).offset(y = top + AquaHeader.LogoCenterDp.dp - 75.dp).size(150.dp).graphicsLayer { scaleX = AquaHeader.LogoScale; scaleY = AquaHeader.LogoScale }, contentAlignment = Alignment.Center) {
            Box(Modifier.size(150.dp).bubuShadow(y = 16.dp, blur = 40.dp, shape = RoundedCornerShape(42.dp), color = BubuColor.Blue, alpha = 0.18f).clip(RoundedCornerShape(42.dp)).background(BubuColor.Card.copy(alpha = 0.94f)))
            AppMark(driver = dz.kherja.app.AppFlavor.IS_DRIVER_APP, size = 120.dp)
        }
        Column(Modifier.fillMaxSize().navigationBarsPadding().padding(top = headerH)) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                BubuEnterItem(0, frameMs = frame) {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(stringResource(R.string.lang_prompt_ar), style = BubuType.display.copy(fontFamily = BubuArabicFamily, color = BubuColor.Navy, fontSize = 30.sp), textAlign = TextAlign.Center)
                        Text(stringResource(R.string.lang_prompt_fr), style = BubuType.title.copy(fontFamily = BubuLatinFamily, color = BubuColor.NavyMid), textAlign = TextAlign.Center)
                        Text(stringResource(R.string.lang_prompt_en), style = BubuType.title.copy(fontFamily = BubuLatinFamily, color = BubuColor.NavyMid), textAlign = TextAlign.Center)
                    }
                }
                val groupLabel = stringResource(R.string.lang_chooser_a11y_group)
                Column(Modifier.fillMaxWidth().selectableGroup().semantics { contentDescription = groupLabel }, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    AppLocale.supported.forEachIndexed { i, lang -> BubuEnterItem(i + 1, frameMs = frame) { LanguageCard(lang, lang == selected) { onSelect(lang) } } }
                }
            }
            // CTA last in the cascade
            BubuEnterItem(AppLocale.supported.size + 1, frameMs = frame) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.lang_chooser_hint), style = BubuType.bodySm, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    BubuButton(stringResource(R.string.gs_continue), onContinue, trailingIcon = "arrow_forward")
                }
            }
        }
    }
}

@Composable
private fun LanguageCard(lang: Language, isSelected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(BubuRadius.Card)
    val name = stringResource(when (lang) { Language.ARABIC -> R.string.lang_native_ar; Language.FRENCH -> R.string.lang_native_fr; else -> R.string.lang_native_en })
    val code = stringResource(when (lang) { Language.ARABIC -> R.string.lang_code_ar; Language.FRENCH -> R.string.lang_code_fr; else -> R.string.lang_code_en })
    val dir = stringResource(if (lang.isRtl) R.string.gs_lang_rtl else R.string.gs_lang_ltr)
    val nameFont: FontFamily = if (lang == Language.ARABIC) BubuArabicFamily else BubuLatinFamily
    val selectedLabel = stringResource(R.string.lang_chooser_selected)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 84.dp)
            .bubuShadow(y = 10.dp, blur = 26.dp, shape = shape, color = BubuColor.Blue, alpha = if (isSelected) 0.22f else 0.10f)
            .clip(shape).background(BubuColor.Card.copy(alpha = if (isSelected) 1f else 0.92f))
            .border(if (isSelected) 2.5.dp else 1.dp, if (isSelected) BubuColor.Blue else Color.White, shape)
            .selectable(selected = isSelected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = if (isSelected) "$name, $selectedLabel" else name }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            Modifier.size(56.dp).clip(RoundedCornerShape(BubuRadius.Md)).background(if (lang == Language.ARABIC) BubuColor.LightBurgundy else BubuColor.LightBlue),
            contentAlignment = Alignment.Center
        ) { Text(code, style = BubuType.heading.copy(color = if (lang == Language.ARABIC) BubuColor.OnLightBurgundy else BubuColor.OnLightBlue, fontFamily = BubuLatinFamily, fontWeight = FontWeight.W700)) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(name, style = BubuType.title.copy(fontFamily = nameFont, fontSize = 26.sp, color = BubuColor.Navy, fontWeight = FontWeight.W700))
            Text(dir, style = BubuType.bodySm)
        }
        // never colour-only: a filled check vs an empty ring
        if (isSelected) {
            Box(Modifier.size(32.dp).clip(CircleShape).background(BubuColor.Blue), contentAlignment = Alignment.Center) { BubuIcon("check", size = 20.dp, tint = Color.White) }
        } else {
            Box(Modifier.size(32.dp).border(2.dp, BubuColor.OutlineVariant, CircleShape))
        }
    }
}

// ============================================================================ intro pages (passenger app)
const val INTRO_PAGES = 3

private class IntroPage(val kind: Int, val chip1Icon: String, val chip1: Int, val chip2Icon: String, val chip2: Int, val title: Int, val body: Int)
private val introPages = listOf(
    IntroPage(0, "sell", R.string.gs_onb1_chip1, "group", R.string.gs_onb1_chip2, R.string.gs_onb1_title, R.string.gs_onb1_body),
    IntroPage(1, "restaurant", R.string.gs_onb2_chip1, "local_shipping", R.string.gs_onb2_chip2, R.string.gs_onb2_title, R.string.gs_onb2_body),
    IntroPage(2, "pin", R.string.gs_onb3_chip1, "verified_user", R.string.gs_onb3_chip2, R.string.gs_onb3_title, R.string.gs_onb3_body),
)

/** Three intro pages (ride · delivery · parcel) with Compose-drawn, animated art. Swipe OR the Next / Skip buttons. */
@Composable
fun BubuIntroPages(page: Int, onPage: (Int) -> Unit, onSkip: () -> Unit, onNext: () -> Unit, frame: Long? = null) {
    val pg = introPages[page.coerceIn(0, INTRO_PAGES - 1)]
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    StitchPage(
        modifier = Modifier.pointerInput(page, rtl) {
            var dx = 0f
            detectHorizontalDragGestures(onDragStart = { dx = 0f }, onDragEnd = {
                val forward = if (rtl) dx > 80 else dx < -80
                val back = if (rtl) dx < -80 else dx > 80
                if (forward) onPage(page + 1) else if (back) onPage(page - 1)
            }) { _, d -> dx += d }
        },
        topPad = 16.dp, bottomPad = 24.dp, gap = 24.dp,
        header = {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppMark(driver = false, size = 36.dp)
                    Text(stringResource(R.string.app_name), style = BubuType.labelMd.copy(color = BubuColor.Blue))
                }
                val skip = stringResource(R.string.gs_skip)
                Box(
                    Modifier.heightIn(min = 48.dp).widthIn(min = 48.dp).clip(RoundedCornerShape(BubuRadius.Pill)).background(BubuColor.Card.copy(alpha = 0.9f))
                        .border(1.dp, BubuColor.Hairline, RoundedCornerShape(BubuRadius.Pill)).pressScale(onSkip).padding(horizontal = 18.dp),
                    contentAlignment = Alignment.Center
                ) { Text(skip, style = BubuType.labelMd.copy(color = BubuColor.TextSecondary)) }
            }
        },
        footer = { BubuButton(stringResource(if (page >= INTRO_PAGES - 1) R.string.gs_get_started else R.string.gs_next), onNext, trailingIcon = "arrow_forward") },
    ) {
        GlassCard(Modifier.fillMaxWidth(), contentPadding = 12.dp) {
            BubuIntroScene(pg.kind, Modifier.fillMaxWidth().aspectRatio(1.28f).clip(RoundedCornerShape(BubuRadius.Lg)), frame)
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                IntroChip(pg.chip1Icon, pg.chip1, Modifier.weight(1f)); IntroChip(pg.chip2Icon, pg.chip2, Modifier.weight(1f))
            }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(pg.title), style = BubuType.display, textAlign = TextAlign.Center)
            Text(stringResource(pg.body), style = BubuType.body.copy(color = BubuColor.TextSecondary), textAlign = TextAlign.Center)
            Spacer(Modifier.height(2.dp))
            BubuPageDots(INTRO_PAGES, page)
        }
    }
}

@Composable
private fun IntroChip(icon: String, label: Int, modifier: Modifier) {
    Row(
        modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(BubuRadius.Md)).background(BubuColor.LightBlue.copy(alpha = 0.7f)).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        BubuIcon(icon, size = 20.dp, tint = BubuColor.OnLightBlue)
        Text(stringResource(label), style = BubuType.labelMd.copy(color = BubuColor.OnLightBlue), maxLines = 2)
    }
}

/**
 * Intro art, all drawn in Compose (vector, sharp at any size): an aqua scene with a glass road and the BUBU vehicle of the
 * page — sedan (ride), delivery scooter, parcel with its PIN card. Wheels turn, the road scrolls, the parcel bobs.
 * Reduce Motion / [frame] pin the animation.
 */
@Composable
fun BubuIntroScene(kind: Int, modifier: Modifier = Modifier, frame: Long? = null) {
    val reduced = LocalReduceMotion.current
    val clock = produceState(initialValue = frame ?: 0L, frame, reduced) {
        if (frame != null || reduced) return@produceState
        val t0 = withFrameMillis { it }
        while (true) withFrameMillis { value = it - t0 }
    }
    val t = clock.value
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    androidx.compose.foundation.Canvas(modifier.background(Brush.verticalGradient(listOf(Color(0xFFB3EBFF), Color(0xFFDBF5FF), Color(0xFFF5FAFD))))) {
        val w = size.width; val h = size.height; val d = density
        // soft sun + clouds of light
        drawCircle(Color.White.copy(alpha = 0.55f), h * 0.20f, Offset(w * 0.80f, h * 0.24f))
        drawCircle(Color.White.copy(alpha = 0.35f), h * 0.30f, Offset(w * 0.80f, h * 0.24f))
        drawCircle(BubuColor.Aqua.copy(alpha = 0.12f), h * 0.34f, Offset(w * 0.12f, h * 0.55f))
        // road
        val roadTop = h * 0.66f
        drawRoundRect(BubuColor.BlueDeep.copy(alpha = 0.92f), Offset(-20f, roadTop), Size(w + 40f, h - roadTop + 20f), CornerRadius(24f * d))
        drawRect(Color.White.copy(alpha = 0.18f), Offset(0f, roadTop + 2f), Size(w, 3f * d))
        val dash = 34f * d; val gap = 26f * d
        val shift = if (kind == 2) 0f else ((t * 0.18f * d) % (dash + gap)) * (if (rtl) 1f else -1f)
        var x = shift - (dash + gap)
        while (x < w + dash) { drawLine(Color.White.copy(alpha = 0.8f), Offset(x, roadTop + (h - roadTop) * 0.55f), Offset(x + dash, roadTop + (h - roadTop) * 0.55f), strokeWidth = 4f * d, cap = StrokeCap.Round); x += dash + gap }
        val bob = if (reduced || frame != null && frame == 0L) 0f else kotlin.math.sin(t / 380f) * 1.6f * d
        val spin = t * 0.5f
        val flip = if (rtl) -1f else 1f
        when (kind) {
            0 -> translate(w * 0.5f, roadTop - 6f * d + bob) {
                scale(flip, 1f, pivot = Offset.Zero) { drawBubuCar(w * 0.52f, spin * flip) }
                // destination pin
            }
            1 -> translate(w * 0.5f, roadTop - 6f * d + bob) {
                scale(flip, 1f, pivot = Offset.Zero) { drawBubuScooter(w * 0.50f, spin * flip) }
                // speed lines behind the scooter
                for (i in 0 until 3) drawLine(Color.White.copy(alpha = 0.75f - i * 0.2f), Offset(-w * 0.34f * flip - i * 10f * d, -22f * d + i * 12f * d), Offset(-w * 0.46f * flip - i * 10f * d, -22f * d + i * 12f * d), strokeWidth = 3.5f * d, cap = StrokeCap.Round)
            }
            else -> {
                translate(w * 0.5f, roadTop - 4f * d + bob) { drawBubuParcel(w * 0.34f) }
                // PIN card floating above-left: four dots, three filled
                val cw = w * 0.34f; val ch = h * 0.20f
                val cx = w * (if (rtl) 0.66f else 0.08f); val cy = h * 0.16f + bob * 1.6f
                drawRoundRect(Color.White, Offset(cx, cy), Size(cw, ch), CornerRadius(14f * d))
                drawRoundRect(BubuColor.Blue.copy(alpha = 0.25f), Offset(cx, cy), Size(cw, ch), CornerRadius(14f * d), style = Stroke(1.5f * d))
                for (i in 0 until 4) {
                    val px = cx + cw * (0.2f + i * 0.2f)
                    if (i < 3) drawCircle(BubuColor.Blue, 5f * d, Offset(px, cy + ch / 2f)) else drawCircle(BubuColor.OutlineVariant, 5f * d, Offset(px, cy + ch / 2f), style = Stroke(2f * d))
                }
            }
        }
    }
}
