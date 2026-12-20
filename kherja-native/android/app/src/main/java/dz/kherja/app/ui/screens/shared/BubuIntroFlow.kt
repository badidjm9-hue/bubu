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
import dz.kherja.app.ui.glass.BubuMark
import dz.kherja.app.ui.glass.NBDarkBrush
import dz.kherja.app.ui.glass.NBHeroSheetPage
import dz.kherja.app.ui.glass.NBIntroArt
import dz.kherja.app.ui.glass.NBPanel
import dz.kherja.app.ui.glass.NBPanelLine
import dz.kherja.app.ui.glass.NBSwoosh
import dz.kherja.app.ui.glass.nbStatic
import dz.kherja.app.ui.glass.rememberNBHeroAnim
import androidx.compose.foundation.layout.statusBarsPadding
import dz.kherja.app.ui.glass.BubuType
import dz.kherja.app.ui.glass.GlassCard
import dz.kherja.app.ui.glass.Text
import dz.kherja.app.ui.glass.bubuShadow
import dz.kherja.app.ui.glass.drawBubuCar
import dz.kherja.app.ui.glass.drawBubuParcel
import dz.kherja.app.ui.glass.drawBubuScooter
import dz.kherja.app.ui.glass.motion.LocalReduceMotion
import dz.kherja.app.ui.glass.pressScale
import dz.kherja.app.ui.screens.passenger.glass.LegalActions
import dz.kherja.app.ui.screens.passenger.glass.LegalContent
import dz.kherja.app.ui.screens.passenger.glass.LegalUiState
import dz.kherja.app.ui.screens.passenger.glass.StitchPage
import dz.kherja.app.ui.screens.safety.AppMark
import dz.kherja.app.ui.viewmodel.SettingsViewModel
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

/** Pre-login stages: splash → (first launch, or a new policy) one welcome screen → done. */
private const val ST_SPLASH = 0
private const val ST_WELCOME = 1

/**
 * BUBU pre-login flow. Returning users see only the short splash settle. A first launch — or a policy that changed —
 * adds ONE screen: language, what BUBU does, and Continue. There is no separate consent step and no carousel: continuing
 * is the acceptance, recorded with the policy version, exactly as the line above the button says.
 * [onFinished] is called once (the caller persists "onboarding seen"). State is saveable: choosing a language re-creates
 * the Activity and the flow resumes on the same step.
 */
@OptIn(ExperimentalAnimationApi::class)
@Composable
fun BubuIntroFlow(settingsVm: SettingsViewModel, firstLaunch: Boolean, legalVm: dz.kherja.app.ui.viewmodel.LegalViewModel? = null, consent: dz.kherja.app.data.local.ConsentStore? = null, onFinished: () -> Unit) {
    var stage by rememberSaveable { mutableIntStateOf(ST_SPLASH) }
    val language by settingsVm.language.collectAsState()
    val reduced = LocalReduceMotion.current
    val needsConsent = remember { consent?.needsConsent ?: false }
    BubuTheme {
        // fade-through between steps (surface tokens); the splash's own water wash lands on the same background
        AnimatedContent(
            stage,
            transitionSpec = {
                if (reduced || initialState == ST_SPLASH) (fadeIn(tween(0)) togetherWith fadeOut(tween(0)))
                else fadeIn(tween(280, delayMillis = 90)) togetherWith fadeOut(tween(180))
            },
            label = "intro"
        ) { s ->
            when (s) {
                ST_SPLASH -> {
                    val after = { if (firstLaunch || needsConsent) stage = ST_WELCOME else onFinished() }
                    BubuSplash(onFinished = after, fast = !firstLaunch)
                }
                else -> {
                    val doc by (legalVm?.document ?: kotlinx.coroutines.flow.MutableStateFlow<dz.kherja.app.data.model.LegalDocument?>(null)).collectAsState()
                    val loading by (legalVm?.isLoading ?: kotlinx.coroutines.flow.MutableStateFlow(false)).collectAsState()
                    val cached by (legalVm?.isCachedCopy ?: kotlinx.coroutines.flow.MutableStateFlow(false)).collectAsState()
                    BubuWelcome(
                        selected = language, onSelect = settingsVm::setLanguage,
                        onContinue = { consent?.accept(); onFinished() },
                        policy = ConsentPolicyState(doc?.body, doc?.updatedAt, loading, cached),
                        onLoadPolicy = { legalVm?.load("privacy", language) },
                    )
                }
            }
        }
    }
}

// ============================================================================ welcome (the only pre-login screen)
/**
 * The one screen before sign-in: pick a language, read in one line what BUBU is, continue. One tap selects AND applies the
 * language (the screen re-renders in it, RTL for Arabic); the device language is pre-selected, so zero taps also works.
 * The line above the button says that continuing accepts the policy, and [onContinue] is what records it — there is no
 * separate consent screen and no carousel to swipe through before a first ride.
 */
@Composable
fun BubuWelcome(
    selected: Language, onSelect: (Language) -> Unit, onContinue: () -> Unit,
    policy: ConsentPolicyState = ConsentPolicyState(), onLoadPolicy: () -> Unit = {},
    showPolicy: Boolean = false, frame: Long? = null,
) {
    var reading by rememberSaveable { mutableStateOf(showPolicy) }
    if (reading) {
        androidx.compose.runtime.LaunchedEffect(Unit) { onLoadPolicy() }
        val bundled = stringResource(R.string.privacy_bundled_body).replace("\\n", "\n")
        LegalContent(
            LegalUiState(true, policy.loading && policy.body == null, false, policy.body ?: bundled, policy.updated, policy.cached, false),
            LegalActions(onBack = { reading = false }, onRetry = onLoadPolicy)
        )
        return
    }
    NBHeroSheetPage(
        onBack = null, backDescription = null, compact = true, frame = frame,
        footer = {
            // The acceptance IS the Continue tap, so the sentence that says so sits right above the button.
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.welcome_legal), style = BubuType.bodySm, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                Box(Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(BubuRadius.Pill)).pressScale(onClick = { reading = true }).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.consent_read), style = BubuType.labelMd.copy(color = BubuColor.Ink, textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline))
                }
            }
            BubuButton(stringResource(R.string.gs_continue), onContinue, trailingIcon = "arrow_forward", height = 60.dp)
        },
    ) {
        BubuEnterItem(0, frameMs = frame) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.lang_prompt_ar), style = BubuType.title.copy(fontFamily = BubuArabicFamily, color = BubuColor.Navy, fontSize = 20.sp, fontWeight = FontWeight.W700), textAlign = TextAlign.Center)
                Text(stringResource(R.string.lang_prompt_fr), style = BubuType.bodySm.copy(fontFamily = BubuLatinFamily, color = BubuColor.TextSecondary), textAlign = TextAlign.Center)
                Text(stringResource(R.string.lang_prompt_en), style = BubuType.bodySm.copy(fontFamily = BubuLatinFamily, color = BubuColor.TextSecondary), textAlign = TextAlign.Center)
            }
        }
        val groupLabel = stringResource(R.string.lang_chooser_a11y_group)
        Column(Modifier.fillMaxWidth().selectableGroup().semantics { contentDescription = groupLabel }, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            AppLocale.supported.forEachIndexed { i, lang -> BubuEnterItem(i + 1, frameMs = frame) { LanguageCard(lang, lang == selected) { onSelect(lang) } } }
        }
        // what the app is, in one line — the three carousel pages collapsed into the sentence that matters
        BubuEnterItem(AppLocale.supported.size + 1, frameMs = frame) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.welcome_value_title), style = BubuType.title.copy(color = BubuColor.Navy, fontWeight = FontWeight.W700), modifier = Modifier.fillMaxWidth())
                Text(stringResource(R.string.welcome_value_body), style = BubuType.bodySm.copy(color = BubuColor.TextSecondary), modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun LanguageCard(lang: Language, isSelected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    val name = stringResource(when (lang) { Language.ARABIC -> R.string.lang_native_ar; Language.FRENCH -> R.string.lang_native_fr; else -> R.string.lang_native_en })
    val code = stringResource(when (lang) { Language.ARABIC -> R.string.lang_code_ar; Language.FRENCH -> R.string.lang_code_fr; else -> R.string.lang_code_en })
    val dir = stringResource(if (lang.isRtl) R.string.gs_lang_rtl else R.string.gs_lang_ltr)
    val nameFont: FontFamily = if (lang == Language.ARABIC) BubuArabicFamily else BubuLatinFamily
    val selectedLabel = stringResource(R.string.lang_chooser_selected)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 76.dp).clip(shape)
            .background(if (isSelected) Color.White else BubuColor.Background)
            .border(if (isSelected) 2.dp else 1.5.dp, if (isSelected) BubuColor.Blue else BubuColor.OutlineVariant, shape)
            .selectable(selected = isSelected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = if (isSelected) "$name, $selectedLabel" else name }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            Modifier.size(52.dp).clip(RoundedCornerShape(16.dp)).background(if (isSelected) BubuColor.Navy else BubuColor.LightBlue),
            contentAlignment = Alignment.Center
        ) { Text(code, style = BubuType.label.copy(color = if (isSelected) Color.White else BubuColor.OnLightBlue, fontFamily = BubuLatinFamily, fontWeight = FontWeight.W800)) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(name, style = BubuType.title.copy(fontFamily = nameFont, fontSize = 22.sp, color = BubuColor.Navy, fontWeight = FontWeight.W700))
            Text(dir, style = BubuType.bodySm)
        }
        // never colour-only: a filled check vs an empty ring
        if (isSelected) {
            Box(Modifier.size(30.dp).clip(CircleShape).background(BubuColor.Blue), contentAlignment = Alignment.Center) { BubuIcon("check", size = 18.dp, tint = Color.White) }
        } else {
            Box(Modifier.size(30.dp).border(2.dp, BubuColor.OutlineVariant, CircleShape))
        }
    }
}

/** Policy text state for the in-screen reader (body null = not loaded -> the bundled offline summary is shown). */
data class ConsentPolicyState(val body: String? = null, val updated: String? = null, val loading: Boolean = false, val cached: Boolean = false)
