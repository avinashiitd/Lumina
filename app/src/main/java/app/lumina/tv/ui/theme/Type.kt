package app.lumina.tv.ui.theme

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Type scale tuned for 10-foot Android TV viewing (960 x 540 dp logical grid).
 */
object LuminaType {
    /** Hero and detail titles when there is no logo artwork. */
    val Display = TextStyle(fontSize = 40.sp, lineHeight = 46.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.8).sp)

    /** Screen titles. */
    val Headline = TextStyle(fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp)

    /** Shelf titles and section headings. */
    val Title = TextStyle(fontSize = 21.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.1).sp)

    /** Card titles, list item titles, setting names. */
    val Subtitle = TextStyle(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium)

    /** Descriptions and synopses. */
    val Body = TextStyle(fontSize = 17.sp, lineHeight = 25.sp)

    /** Secondary copy, helper text, status lines. */
    val BodySmall = TextStyle(fontSize = 15.sp, lineHeight = 21.sp)

    /** Buttons, chips, tabs. */
    val Label = TextStyle(fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.15.sp)

    /** Meta chips, badges, captions under cards. */
    val Caption = TextStyle(fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Medium)

    /** Uppercase tracked kickers for cinema sections and player status. */
    val Overline = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp)

    /** Tabular-friendly timestamps for media playback. */
    val Clock = TextStyle(fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum")
}
