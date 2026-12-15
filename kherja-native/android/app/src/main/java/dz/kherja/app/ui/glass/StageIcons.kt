package dz.kherja.app.ui.glass

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * The stage line icons (board `#i-*` symbols): 24 x 24, 1.8 stroke, round caps and joins, drawn in the caller's tint.
 * [BubuIcon] uses them first for the names below, so every screen that asks for "home", "search", "arrow_forward", "call"…
 * shows the stage glyph; names without a stage glyph fall back to the Material Symbols set.
 */
object StageIcons {
    private fun circle(cx: Float, cy: Float, r: Float) = "M${cx - r} ${cy}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0z"

    private val strokes: Map<String, List<String>> = mapOf(
        "home" to listOf("M3 11l9-8 9 8v9a1 1 0 0 1-1 1h-5v-6H9v6H4a1 1 0 0 1-1-1z"),
        "s_trips" to listOf(circle(6f, 18f, 2f), circle(18f, 6f, 2f), "M8 18h6a3 3 0 0 0 0-6h-4a3 3 0 0 1 0-6h6"),
        "account_balance_wallet" to listOf("M6 6h12a3 3 0 0 1 3 3v7a3 3 0 0 1-3 3H6a3 3 0 0 1-3-3V9a3 3 0 0 1 3-3z", "M3 10h18", circle(16.5f, 14.5f, 1f)),
        "person" to listOf(circle(12f, 8f, 4f), "M4 21a8 8 0 0 1 16 0"),
        "work" to listOf("M6 7h12a3 3 0 0 1 3 3v7a3 3 0 0 1-3 3H6a3 3 0 0 1-3-3v-7a3 3 0 0 1 3-3z", "M9 7V5a2 2 0 0 1 2-2h2a2 2 0 0 1 2 2v2M3 13h18"),
        "directions_car" to listOf("M4 15h16v-4l-2-5H6l-2 5z", circle(7.5f, 17.5f, 1.6f), circle(16.5f, 17.5f, 1.6f)),
        "location_on" to listOf("M12 21s-7-6.2-7-11a7 7 0 0 1 14 0c0 4.8-7 11-7 11z", circle(12f, 10f, 2.5f)),
        "search" to listOf(circle(11f, 11f, 7f), "M20 20l-4-4"),
        "arrow_forward" to listOf("M5 12h14M13 6l6 6-6 6"),
        "arrow_back" to listOf("M19 12H5M11 6l-6 6 6 6"),
        "close" to listOf("M6 6l12 12M18 6L6 18"),
        "add" to listOf("M12 5v14M5 12h14"),
        "check" to listOf("M5 12.5l4.5 4.5L19 7.5"),
        "call" to listOf("M5 4h4l2 5-2.5 1.5a11 11 0 0 0 5 5L15 13l5 2v4a2 2 0 0 1-2 2A16 16 0 0 1 3 6a2 2 0 0 1 2-2z"),
        "chat" to listOf("M4 5h16v11H9l-5 4z"),
        "auto_awesome" to listOf("M12 3l1.8 5.2L19 10l-5.2 1.8L12 17l-1.8-5.2L5 10l5.2-1.8z"),
        "notifications" to listOf("M6 17v-6a6 6 0 0 1 12 0v6l2 2H4zM10 21h4"),
        "send" to listOf("M4 12l16-8-5 16-3-6z"),
        "bar_chart" to listOf("M4 20V10M10 20V4M16 20v-7M22 20H2"),
        "s_list" to listOf("M8 6h12M8 12h12M8 18h12M4 6h.01M4 12h.01M4 18h.01"),
        "share" to listOf(circle(6f, 12f, 2.5f), circle(18f, 6f, 2.5f), circle(18f, 18f, 2.5f), "M8.2 10.8l7.6-3.6M8.2 13.2l7.6 3.6"),
    )
    private val fills: Map<String, String> = mapOf(
        "star" to "M12 3l2.7 5.6 6.1.9-4.4 4.3 1 6.1L12 17l-5.4 2.9 1-6.1L3.2 9.5l6.1-.9z",
    )
    private val aliases = mapOf("assistant" to "auto_awesome", "analytics" to "bar_chart", "trips" to "s_trips", "list" to "s_list", "phone" to "call")

    private val cache = HashMap<String, ImageVector>()

    /** The stage glyph for [name] (a Material / legacy name), or null when the stage set has none. */
    fun vector(name: String): ImageVector? {
        val key = aliases[name] ?: name
        cache[key]?.let { return it }
        val builder = ImageVector.Builder(name = "stage_$key", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        val stroke = strokes[key]
        val fill = fills[key]
        when {
            stroke != null -> stroke.forEach { d ->
                builder.addPath(
                    pathData = PathParser().parsePathString(d).toNodes(), fill = null, stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f,
                    strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
                )
            }
            fill != null -> builder.addPath(pathData = PathParser().parsePathString(fill).toNodes(), fill = SolidColor(Color.Black))
            else -> return null
        }
        return builder.build().also { cache[key] = it }
    }
}
