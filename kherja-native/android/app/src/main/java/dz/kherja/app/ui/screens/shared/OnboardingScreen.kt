package dz.kherja.app.ui.screens.shared

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dz.kherja.app.ui.glass.BubuTheme

/**
 * Legacy entry point kept for older call sites / screenshot tests. The pre-Aqua pager (blue car hero, "BU" letter logo,
 * hard-coded English copy) is gone; this shows the Aqua intro pages from [BubuIntroFlow] with localized copy.
 */
@Composable
fun OnboardingScreen(onFinished: () -> Unit, onSkip: () -> Unit) {
    var page by remember { mutableIntStateOf(0) }
    BubuTheme {
        BubuIntroPages(page = page, onPage = { page = it }, onSkip = onSkip, onNext = { if (page >= INTRO_PAGES - 1) onFinished() else page++ })
    }
}
