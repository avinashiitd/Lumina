package app.lumina.tv.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Typography
import androidx.tv.material3.darkColorScheme

// Obsidian cinema surfaces — crisp layered depth for 10-foot TV panels.
val Ink = Color(0xFF07090E)
val InkRaised = Color(0xFF111520)
val InkCard = Color(0xFF181E2C)
val InkCardFocused = Color(0xFF232B3E)
val GlassPanel = Color(0xEB0E121B)

// Signature warm cinema gold accent.
val Amber = Color(0xFFF0B857)
val AmberBright = Color(0xFFFFD27D)
val AmberSoft = Color(0x26F0B857)
val OnAmber = Color(0xFF181104)

// High-contrast 10-foot typography ink.
val Mist = Color(0xFFF4F5F7)
val MistDim = Color(0xFF9EA5B5)

// Status & badges.
val Danger = Color(0xFFEF8B8B)
val OnDanger = Color(0xFF2B0B0B)
val Success = Color(0xFF6DD5A0)
val ImdbGold = Color(0xFFF5C518)

// Focus treatment: bright white ring + subtle warm cinema halo (zero shadow mesh cost).
val FocusRing = Color.White
val FocusHalo = Color(0x36F0B857)
val FocusFill = Color(0xFFF5F6F8)
val OnFocusFill = Color(0xFF0B0E14)

// Resting control & glass pill chrome.
val ControlFill = Color.White.copy(alpha = 0.09f)
val ChipGlass = Color.White.copy(alpha = 0.11f)
val Hairline = Color.White.copy(alpha = 0.12f)
val CardBorder = Color.White.copy(alpha = 0.09f)

fun String.asColor(): Color = Color(android.graphics.Color.parseColor(this))

@Composable
fun LuminaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Amber,
            onPrimary = OnAmber,
            background = Ink,
            onBackground = Mist,
            surface = InkRaised,
            onSurface = Mist,
            surfaceVariant = InkCard,
            onSurfaceVariant = MistDim,
            border = FocusRing,
            inverseOnSurface = OnAmber,
        ),
        typography = Typography(
            displayMedium = LuminaType.Display,
            headlineMedium = LuminaType.Headline,
            titleLarge = LuminaType.Title,
            titleMedium = LuminaType.Subtitle,
            bodyLarge = LuminaType.Body,
            bodyMedium = LuminaType.BodySmall,
            labelLarge = LuminaType.Label,
            labelMedium = LuminaType.Caption,
        ),
        content = content,
    )
}
