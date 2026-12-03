package dz.kherja.app.ui.screens.passenger.glass

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavController
import dz.kherja.app.R
import dz.kherja.app.data.model.Language
import dz.kherja.app.data.model.UserRole
import dz.kherja.app.ui.glass.BubuTheme
import dz.kherja.app.ui.glass.BubuValidation
import dz.kherja.app.ui.navigation.AppState
import dz.kherja.app.ui.navigation.Routes
import dz.kherja.app.ui.viewmodel.AuthViewModel
import dz.kherja.app.ui.viewmodel.SettingsViewModel
import kotlinx.coroutines.delay

/** Pre-login stages: P01 splash → (first launch) P02 welcome → P03 intro → P04-P06 pages → P07 language → done. */
private const val ST_SPLASH = 0
private const val ST_WELCOME = 1
private const val ST_INTRO = 2
private const val ST_PAGES = 3
private const val ST_LANGUAGE = 4

/**
 * The glass pre-login flow. [firstLaunch] = onboarding not seen yet. Returns through [onFinished]
 * (the caller persists "onboarding seen"). Returning users only see the splash.
 */
@Composable
fun GlassIntroFlow(settingsVm: SettingsViewModel, firstLaunch: Boolean, onFinished: () -> Unit) {
    var stage by rememberSaveable { mutableIntStateOf(ST_SPLASH) }
    var page by rememberSaveable { mutableIntStateOf(0) }
    val language by settingsVm.language.collectAsState()
    LaunchedEffect(stage) {
        when (stage) {
            ST_SPLASH -> { delay(1400); if (firstLaunch) stage = ST_WELCOME else onFinished() }
            ST_WELCOME -> { delay(1800); stage = ST_INTRO }
        }
    }
    BubuTheme {
        when (stage) {
            ST_SPLASH -> SplashContent()
            ST_WELCOME -> WelcomeAnimationContent()
            ST_INTRO -> IntroContent(IntroActions(onGetStarted = { stage = ST_PAGES }, onSignIn = { stage = ST_LANGUAGE }))
            ST_PAGES -> OnboardingContent(
                OnboardingUiState(page),
                OnboardingActions(onNext = { if (page >= ONBOARDING_PAGES - 1) stage = ST_LANGUAGE else page++ }, onSkip = { stage = ST_LANGUAGE }, onPage = { page = it })
            )
            else -> {
                val ltr = stringResource(R.string.gs_lang_ltr); val rtl = stringResource(R.string.gs_lang_rtl)
                OnbLanguageContent(
                    OnbLangState(
                        listOf(OnbLangOption("en", "EN", "English", ltr), OnbLangOption("fr", "FR", "Français", ltr), OnbLangOption("ar", "AR", "العربية", rtl)),
                        language.code
                    ),
                    OnbLangActions(
                        onSelect = { code -> Language.values().firstOrNull { it.code == code }?.let(settingsVm::setLanguage) },
                        onContinue = onFinished
                    )
                )
            }
        }
    }
}

/** Auth step router (P08 login · P09 registration · P10 OTP · P11 profile · P12 permissions) on the EXISTING AuthViewModel. */
@Composable
fun AuthFlowGlass(appState: AppState, authVm: AuthViewModel, navController: NavController) {
    val step by authVm.step.collectAsState()
    val online by rememberOnline()
    var pendingUser by remember { mutableStateOf<dz.kherja.app.data.model.User?>(null) }
    val signInAndGo: (dz.kherja.app.data.model.User) -> Unit = { user ->
        appState.signIn(user)
        navController.navigate(if (user.role == UserRole.DRIVER) Routes.DRIVER_ROLE else Routes.PASSENGER_HOME) { popUpTo(Routes.AUTH_PHONE) { inclusive = true } }
    }
    val otpSignedIn: (dz.kherja.app.data.model.User) -> Unit = { user ->
        if (authVm.authMode == AuthViewModel.AuthMode.REGISTER) { pendingUser = user; authVm.goToLocationStep() } else signInAndGo(user)
    }
    val phone by authVm.phone.collectAsState()
    val name by authVm.fullName.collectAsState()
    val email by authVm.email.collectAsState()
    val error by authVm.errorMessage.collectAsState()
    val loading by authVm.isLoading.collectAsState()
    val otp by authVm.otpCode.collectAsState()
    var role by remember { mutableStateOf(UserRole.RIDER) }
    var showErr by remember { mutableStateOf(false) }
    val otpInvalid = stringResource(R.string.auth_otp_invalid); val otpExpired = stringResource(R.string.auth_otp_expired)
    fun errText(e: String?) = when (e) { null -> null; "auth.otp.invalid" -> otpInvalid; "auth.otp.expired" -> otpExpired; else -> e }
    val toTerms = { navController.navigate(Routes.TERMS) }
    val toPrivacy = { navController.navigate(Routes.PRIVACY) }
    BubuTheme {
        when (step) {
            AuthViewModel.Step.PHONE -> LoginContent(
                LoginUiState(phone, showErr && !BubuValidation.phone(phone), loading, errText(error), !online),
                LoginActions(
                    onPhone = { authVm.setPhone(it); showErr = false },
                    onContinue = { if (BubuValidation.phone(phone)) authVm.requestOtp(purpose = "login") {} else showErr = true },
                    onCreateAccount = { showErr = false; authVm.goToCreateAccount() }, onTerms = { toTerms() }, onPrivacy = { toPrivacy() },
                )
            )
            AuthViewModel.Step.CREATE_ACCOUNT -> RegisterContent(
                RegisterUiState(name, phone, email, role == UserRole.DRIVER, showErr && !BubuValidation.name(name), showErr && !BubuValidation.phone(phone), showErr && !BubuValidation.email(email), loading, errText(error), !online),
                RegisterActions(
                    onName = { authVm.setFullName(it); showErr = false }, onPhone = { authVm.setPhone(it); showErr = false }, onEmail = { authVm.setEmail(it); showErr = false },
                    onDriver = { d -> role = if (d) UserRole.DRIVER else UserRole.RIDER; authVm.setRole(role) },
                    onContinue = { if (BubuValidation.name(name) && BubuValidation.phone(phone) && BubuValidation.email(email)) authVm.requestOtp(purpose = "register") {} else showErr = true },
                    onLogin = { showErr = false; authVm.goToPhoneLogin() }, onTerms = { toTerms() }, onPrivacy = { toPrivacy() },
                )
            )
            AuthViewModel.Step.OTP -> {
                var resendSeconds by remember { mutableIntStateOf(30) }
                var cycle by remember { mutableIntStateOf(0) }
                LaunchedEffect(cycle) { resendSeconds = 30; while (resendSeconds > 0) { delay(1000); resendSeconds-- } }
                OtpContent(
                    OtpUiState(phone, otp, loading, resendSeconds, errText(error), false),
                    OtpActions(onCode = authVm::setOtpCode, onVerify = { authVm.verifyOtp(otpSignedIn) }, onResend = { authVm.requestOtp { cycle++ } }, onWrongNumber = { authVm.backToPhone() })
                )
            }
            AuthViewModel.Step.PROFILE_SETUP -> ProfileSetupContent(
                ProfileSetupUiState(name, email, showErr && !BubuValidation.name(name), showErr && !BubuValidation.email(email), loading, errText(error)),
                ProfileSetupActions(
                    onName = { authVm.setFullName(it); showErr = false }, onEmail = { authVm.setEmail(it); showErr = false },
                    onContinue = { if (BubuValidation.name(name) && BubuValidation.email(email)) authVm.completeProfile { u -> pendingUser = u; authVm.goToLocationStep() } else showErr = true }
                )
            )
            AuthViewModel.Step.LOCATION_ACCESS -> {
                var locGranted by remember { mutableStateOf(false) }
                var notifGranted by remember { mutableStateOf(false) }
                val locLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r -> locGranted = r.values.any { it } }
                val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { notifGranted = it }
                PermissionsContent(
                    PermissionsUiState(locGranted, notifGranted),
                    PermissionsActions(
                        onLocation = { locLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) },
                        onNotifications = { if (Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) else notifGranted = true },
                        onContinue = { pendingUser?.let(signInAndGo) }
                    )
                )
            }
        }
    }
}
