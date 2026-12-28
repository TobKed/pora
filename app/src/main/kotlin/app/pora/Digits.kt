package app.pora

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import kotlin.math.max
import kotlin.math.min

/**
 * The place of every part of the screen, in dp. It depends on the screen size only,
 * never on the time or the controls. Thus the digits cannot move when the controls show or hide.
 * The numbers come from the design: 390 x 844 in portrait, 844 x 390 in landscape.
 */
class Frame(val width: Float, val height: Float) {
    val wide = width > height

    /** The size of the digits. In portrait, the label and the controls must also fit. */
    val size =
        if (wide) 280 * min(width / 844, height / 390)
        else 300 * max(0.3f, min(width / 390, (height / 2 - 188) / 234))
    private val scale = size / if (wide) 280 else 300

    val cap = 0.709f * size
    val cell = 0.565f * size
    val colon = 0.3f * size
    private val rowGap = 42 * scale

    val baseTop = height / 2 - rowGap / 2
    val baseBottom = height / 2 + rowGap / 2 + cap
    val baseWide = height / 2 + cap / 2

    val lineWidth = (if (wide) 4 * cell + colon else 2 * cell) - 0.05f * size
    val lineTop = if (wide) baseWide + 17 * scale else height / 2 - 1.5f
    val edge = (width - lineWidth) / 2

    val labelTop = if (wide) (baseWide - cap) / 2 - 14 else baseTop - cap - 74
    val controlsTop = baseBottom + 24

    /**
     * How much smaller the names of the modes must be, so they fit next to the buttons or below them. 1 is the normal size.
     * 0 means that there is no place for them, for example in a small split screen. A swipe still changes the mode.
     * [text] is the width of all names, and [gaps] is the space around them.
     */
    fun tabScale(text: Float, gaps: Float): Float {
        // In landscape, the three buttons are on the same line: 168 dp, and a space of 8 dp.
        val place = if (wide) lineWidth + 22 - 176 else width - 16
        val free = if (wide) lineTop + 3 <= height - 54 else controlsTop + 72 <= height - 76
        val scale = (place - gaps) / text
        return if (!free || scale < 0.75f) 0f else min(1f, scale)
    }
}

/** Draws the four digits. Each digit has a fixed cell, and its visible shape is in the center of the cell. */
fun DrawScope.drawDigits(f: Frame, hours: String, minutes: String, shift: Float, hourColor: Color, minuteColor: Color) {
    val k = f.size / 1000
    val dp = density

    fun digit(ch: Char, center: Float, base: Float, color: Color) {
        val g = GLYPHS[ch - '0']
        withTransform({
            scale(dp, dp, Offset.Zero)
            translate(center + shift - k * (g.left + g.right) / 2, base)
            scale(k, -k, Offset.Zero)
        }) { drawPath(g.path, color) }
    }

    val mid = f.width / 2
    if (f.wide) {
        val a = f.colon / 2 + f.cell / 2
        digit(hours[0], mid - a - f.cell, f.baseWide, hourColor)
        digit(hours[1], mid - a, f.baseWide, hourColor)
        digit(minutes[0], mid + a, f.baseWide, minuteColor)
        digit(minutes[1], mid + a + f.cell, f.baseWide, minuteColor)
        val q = 0.145f * f.size
        for (dy in listOf(-0.22f, 0.22f)) {
            val topLeft = Offset(mid + shift - q / 2, f.height / 2 + dy * f.cap - q / 2)
            drawRect(hourColor, topLeft * dp, Size(q, q) * dp)
        }
    } else {
        val a = f.cell / 2
        digit(hours[0], mid - a, f.baseTop, hourColor)
        digit(hours[1], mid + a, f.baseTop, hourColor)
        digit(minutes[0], mid - a, f.baseBottom, minuteColor)
        digit(minutes[1], mid + a, f.baseBottom, minuteColor)
    }
}

/**
 * A 1 is narrower than its cell. This is half of the difference between the empty space on the left and on the right,
 * so the visible shapes are in the center of the screen. It depends on the time only.
 */
fun opticalShift(f: Frame, hours: String, minutes: String): Float {
    fun ink(ch: Char) = GLYPHS[ch - '0'].let { f.size / 1000 * (it.right - it.left) / 2 }
    val left = if (f.wide) ink(hours[0]) else max(ink(hours[0]), ink(minutes[0]))
    val right = if (f.wide) ink(minutes[1]) else max(ink(hours[1]), ink(minutes[1]))
    return (left - right) / 2
}
