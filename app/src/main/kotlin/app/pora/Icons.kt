package app.pora

import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.PathParser

/** The icons from the design, on a grid of 24 x 24. */
enum class Glyph(data: String, val filled: Boolean = false) {
    Cross("M6 6l12 12M18 6L6 18"),
    Reset("M4 4.5v5h5M4.6 9.5a8 8 0 1 1 -.4 4"),
    Minus("M5 12h14"),
    Plus("M5 12h14M12 5v14"),
    Skip("M6 5.5l9 6.5-9 6.5zM18.5 5.5v13"),
    Check("M5 12.5l4.5 4.5L19 7.5"),
    Play("M8 4.8v14.4a.6 .6 0 0 0 .92 .5l11.2 -7.2a.6 .6 0 0 0 0 -1L8.92 4.3A.6 .6 0 0 0 8 4.8z", true),
    Pause("M7 4.5h2.2a1 1 0 0 1 1 1v13a1 1 0 0 1 -1 1h-2.2a1 1 0 0 1 -1 -1v-13a1 1 0 0 1 1 -1z" +
        "M14.8 4.5h2.2a1 1 0 0 1 1 1v13a1 1 0 0 1 -1 1h-2.2a1 1 0 0 1 -1 -1v-13a1 1 0 0 1 1 -1z", true);

    val path: Path = PathParser().parsePathString(data).toPath()
}
