package dz.kherja.app.ui.shared

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import dz.kherja.app.data.model.Language
import dz.kherja.app.ui.glass.BubuTheme
import dz.kherja.app.ui.screens.passenger.glass.LegalActions
import dz.kherja.app.ui.screens.passenger.glass.LegalContent
import dz.kherja.app.ui.screens.passenger.glass.LegalUiState
import dz.kherja.app.ui.viewmodel.LegalViewModel

/**
 * Privacy policy / terms (GET /privacy, GET /terms) in the user's language, cached for offline. Legacy entry point kept for
 * older screenshot tests — it renders the Aqua glass [LegalContent] (the app's real routes use LegalScreenGlass).
 */
@Composable
fun LegalScreen(kind: String, language: Language, legalVm: LegalViewModel) {
    val document by legalVm.document.collectAsState()
    val isCached by legalVm.isCachedCopy.collectAsState()
    val isLoading by legalVm.isLoading.collectAsState()
    LaunchedEffect(kind, language) { legalVm.load(kind, language) }
    BubuTheme {
        LegalContent(LegalUiState(kind == "privacy", isLoading, !isLoading && document == null, document?.body, document?.updatedAt, isCached, false), LegalActions())
    }
}
