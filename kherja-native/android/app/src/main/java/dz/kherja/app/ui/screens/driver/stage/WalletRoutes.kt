package dz.kherja.app.ui.screens.driver.stage

import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavController
import dz.kherja.app.data.model.WalletTopup
import dz.kherja.app.data.repository.ProofPrep
import dz.kherja.app.data.repository.ProofResult
import dz.kherja.app.ui.screens.driver.glass.rememberProofPickers
import dz.kherja.app.ui.viewmodel.WalletViewModel

// Wiring of the wallet screens to WalletViewModel (every value shown is the server's).

private const val WALLET_ROUTE = "gd_wallet"

@Composable
fun WalletHomeRoute(vm: WalletViewModel, nav: NavController, online: Boolean) {
    val summary by vm.summary.collectAsState(); val ledger by vm.ledger.collectAsState()
    LaunchedEffect(Unit) { vm.loadAll() }
    WalletHomeContent(
        WalletHomeUi(phaseOf(summary), summary.value, ledger.value.orEmpty(), phaseOf(ledger), !online),
        WalletHomeActions(
            onBack = { nav.popBackStack() }, onTopUp = { nav.navigate("gd_topup") }, onMethods = { nav.navigate("gd_topup") }, onTopups = { nav.navigate("gd_topups") },
            onTransactions = { nav.navigate("gd_txns") }, onRetry = { vm.loadAll() },
        )
    )
}

@Composable
fun TransactionsRoute(vm: WalletViewModel, nav: NavController, online: Boolean) {
    val ledger by vm.ledger.collectAsState(); val next by vm.nextCursor.collectAsState()
    LaunchedEffect(Unit) { vm.loadLedger() }
    TransactionsContent(TransactionsUi(phaseOf(ledger), ledger.value.orEmpty(), next != null, !online), onBack = { nav.popBackStack() }, onRetry = { vm.loadLedger() }, onMore = { vm.loadMore() })
}

@Composable
fun TopUpHistoryRoute(vm: WalletViewModel, nav: NavController, online: Boolean) {
    val topups by vm.topups.collectAsState()
    LaunchedEffect(Unit) { vm.loadTopups() }
    TopUpHistoryContent(TopUpHistoryUi(phaseOf(topups), topups.value.orEmpty(), !online), onBack = { nav.popBackStack() }, onTopUp = { nav.navigate("gd_topup") }, onRetry = { vm.loadTopups() })
}

@Composable
fun TopUpRoute(vm: WalletViewModel, nav: NavController, online: Boolean, onSupport: () -> Unit) {
    val context = LocalContext.current
    val packages by vm.packages.collectAsState(); val instr by vm.instructions.collectAsState(); val form by vm.form.collectAsState()
    var proofError by remember { mutableStateOf<ProofResult?>(null) }
    LaunchedEffect(Unit) { vm.resetForm(); vm.loadTopupForm() }
    val (openCamera, openGallery) = rememberProofPickers { uri ->
        when (val r = ProofPrep.fromUri(context, uri)) { is ProofResult.Ok -> { proofError = null; vm.setProof(r.file) }; else -> proofError = r }
    }
    val sent = form.sent
    if (sent != null) {
        TopUpStatusContent(TopUpStatusUi(sent), onHistory = { nav.navigate("gd_topups") { popUpTo(WALLET_ROUTE) } }, onWallet = { nav.popBackStack(WALLET_ROUTE, false) })
        return
    }
    val phase = when {
        packages.value == null && instr.value == null -> if (packages.loading || instr.loading) LoadPhase.LOADING else if (packages.error is dz.kherja.app.data.model.DriverApiError.Offline) LoadPhase.OFFLINE else LoadPhase.ERROR
        else -> LoadPhase.CONTENT
    }
    val proofText = when (proofError) { ProofResult.TooLarge -> walletErrorText(dz.kherja.app.data.model.DriverApiError.Http(413, null, null)); ProofResult.WrongType, ProofResult.Unreadable -> walletErrorText(dz.kherja.app.data.model.DriverApiError.Http(0, null, null)); else -> null }
    TopUpContent(
        TopUpUi(
            phase, packages.value.orEmpty(), instr.value?.usable.orEmpty(), instr.value?.steps.orEmpty(), form.packageId, form.custom, form.method, form.reference, form.proof?.name,
            form.submitting, walletErrorText(form.error) ?: proofText, form.showErrors, !online,
        ),
        TopUpActions(
            onBack = { nav.popBackStack() }, onPackage = { vm.pickPackage(it) }, onCustom = { vm.setCustom(it) }, onMethod = { vm.setMethod(it) }, onReference = { vm.setReference(it) },
            onCamera = openCamera, onGallery = openGallery, onRemoveProof = { vm.setProof(null) }, onSubmit = { vm.submit() }, onRetry = { vm.loadTopupForm() }, onHelp = onSupport,
        )
    )
}
