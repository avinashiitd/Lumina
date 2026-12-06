package app.lumina.tv.ui.theme

import androidx.compose.ui.unit.dp

/** Spacing on a 4 dp grid. */
object Space {
    val Xxs = 4.dp
    val Xs = 8.dp
    val Sm = 12.dp
    val Md = 16.dp
    val Lg = 24.dp
    val Xl = 32.dp
    val Xxl = 48.dp
}

/** Title-safe area. Content that matters stays inside it, backdrops bleed past it. */
object Overscan {
    val Horizontal = 48.dp
    val Vertical = 27.dp

    /** Gap between the nav rail and content. The rail itself is chrome and sits closer to the edge. */
    val Start = 32.dp
}

/** Corner radii. */
object Radius {
    val Image = 8.dp
    val Card = 12.dp
    val Panel = 16.dp
    val Button = 12.dp
    val Pill = 50.dp
}

/** Control sizes. */
object Dims {
    val Button = 44.dp
    val Chip = 40.dp
    val IconButton = 48.dp
    val PlayerButton = 56.dp
    val ListRow = 56.dp
    val PosterWidth = 140.dp
    val PosterWidthLarge = 174.dp
    val ContinueWidth = 296.dp
    val EpisodeThumb = 196.dp
}

/** Focus treatment shared by every focusable surface. */
object FocusStyle {
    val RingWidth = 3.dp
    val HaloWidth = 6.dp
    val GlowElevation = 0.dp
    const val CardScale = 1.07f
    const val ButtonScale = 1.05f
    const val RowScale = 1.015f
}

/** Animation durations in milliseconds, tuned for crisp Android TV D-pad response. */
object Motion {
    const val Focus = 120
    const val Fast = 120
    const val Normal = 170
    const val Slow = 240
}
