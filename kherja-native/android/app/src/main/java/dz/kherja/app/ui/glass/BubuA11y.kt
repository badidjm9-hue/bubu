package dz.kherja.app.ui.glass

import androidx.compose.ui.graphics.Color

/**
 * Accessibility colour overrides that are NOT in the generated BubuTokens.kt (regenerating it would also rewrite the iOS and
 * admin token files, which this change must not touch).
 *
 * `BubuColor.TextTertiary` (#6D797E) is 4.48:1 on white and only 3.95:1 on the light-aqua page — just under WCAG AA 4.5:1 for
 * small text. It stays fine for icons / dividers / disabled shapes, but WORDS (placeholders, step captions, hints) must use
 * [TextHint]. ContrastTokensTest enforces both. TODO(design): raise `textTertiary` in design/tokens.json to ≈ #56626A and
 * regenerate once iOS/admin are in scope; then this file can go.
 */
object BubuA11y {
    /** Hint / placeholder / caption text: >= 4.5:1 on white, page, light-aqua and sky. */
    val TextHint = Color(0xFF56626A)
}
