package dz.kherja.app.a11y

import androidx.compose.ui.graphics.Color
import dz.kherja.app.ui.glass.BubuColor as C
import kotlin.math.pow
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WCAG contrast for the text/background pairs the Aqua design actually uses (normal text needs 4.5:1, large/bold 3:1).
 * Strong contrast matters for older users; a failing pair here means a token (design/tokens.json) needs a darker value.
 */
class ContrastTokensTest {
    private fun lin(c: Float) = if (c <= 0.03928f) c / 12.92f else ((c + 0.055f) / 1.055f).toDouble().pow(2.4).toFloat()
    private fun lum(c: Color) = 0.2126f * lin(c.red) + 0.7152f * lin(c.green) + 0.0722f * lin(c.blue)
    private fun ratio(a: Color, b: Color): Float { val l1 = maxOf(lum(a), lum(b)); val l2 = minOf(lum(a), lum(b)); return (l1 + 0.05f) / (l2 + 0.05f) }
    private fun check(name: String, fg: Color, bg: Color, min: Float = 4.5f, bad: MutableList<String>) {
        val r = ratio(fg, bg); if (r < min) bad += "$name %.2f < $min".format(r)
    }

    @Test fun bodyTextPairsMeetAA() {
        val bad = mutableListOf<String>()
        for ((bn, bg) in listOf("white" to C.White, "page" to C.Background, "top" to C.BackgroundTop, "lightBlue" to C.LightBlue)) {
            check("TextPrimary on $bn", C.TextPrimary, bg, bad = bad)
            check("Navy on $bn", C.Navy, bg, bad = bad)
            check("TextSecondary on $bn", C.TextSecondary, bg, bad = bad)
            check("TextHint on $bn", dz.kherja.app.ui.glass.BubuA11y.TextHint, bg, bad = bad)
            check("Blue (links/text buttons) on $bn", C.Blue, bg, bad = bad)
        }
        check("White on Blue button", C.White, C.Blue, bad = bad)
        check("White on Burgundy button", C.White, C.Burgundy, bad = bad)
        check("White on Danger button", C.White, C.Danger, bad = bad)
        check("OnLightBlue on LightBlue chip", C.OnLightBlue, C.LightBlue, bad = bad)
        check("OnLightBurgundy on LightBurgundy chip", C.OnLightBurgundy, C.LightBurgundy, bad = bad)
        check("OnSuccessSoft on SuccessSoft", C.OnSuccessSoft, C.SuccessSoft, bad = bad)
        check("OnWarningSoft on WarningSoft", C.OnWarningSoft, C.WarningSoft, bad = bad)
        check("OnDangerSoft on DangerSoft", C.OnDangerSoft, C.DangerSoft, bad = bad)
        check("Danger text on white", C.Danger, C.White, bad = bad)
        check("Success text on white", C.Success, C.White, bad = bad)
        assertTrue("Contrast failures: $bad", bad.isEmpty())
    }

    @Test fun tertiaryGreyIsForIconsAndDividersOnly() {
        // #6D797E misses 4.5:1 on the aqua page (3.95) — it must not carry words (BubuA11y.TextHint does). Icons/graphics need 3:1.
        for (bg in listOf(C.White, C.Background, C.BackgroundTop, C.LightBlue)) assertTrue(ratio(C.TextTertiary, bg) >= 3f)
    }

    @Test fun aquaIsNeverUsedAsTextColour() {
        // Aqua #00B4D8 is a decoration colour (ripples, dots, accents): it fails 4.5:1 on white, so it must not carry words.
        assertTrue(ratio(C.Aqua, C.White) < 4.5f)
        assertTrue("OnAqua (navy) on Aqua is the only legal text-on-aqua pair", ratio(C.OnAqua, C.Aqua) >= 4.5f)
    }
}
