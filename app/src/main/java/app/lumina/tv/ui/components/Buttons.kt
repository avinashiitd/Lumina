package app.lumina.tv.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import app.lumina.tv.ui.theme.Amber
import app.lumina.tv.ui.theme.AmberBright
import app.lumina.tv.ui.theme.AmberSoft
import app.lumina.tv.ui.theme.ControlFill
import app.lumina.tv.ui.theme.Danger
import app.lumina.tv.ui.theme.Dims
import app.lumina.tv.ui.theme.FocusFill
import app.lumina.tv.ui.theme.FocusStyle
import app.lumina.tv.ui.theme.Hairline
import app.lumina.tv.ui.theme.LuminaType
import app.lumina.tv.ui.theme.Mist
import app.lumina.tv.ui.theme.Motion
import app.lumina.tv.ui.theme.OnAmber
import app.lumina.tv.ui.theme.OnDanger
import app.lumina.tv.ui.theme.OnFocusFill
import app.lumina.tv.ui.theme.Radius
import app.lumina.tv.ui.theme.Space
import app.lumina.tv.ui.theme.luminaFocus
import kotlinx.coroutines.delay

/**
 * Refined 10-foot TV pill/action button with crisp hairline chrome at rest,
 * amber accent when active, and bright white focus illumination.
 */
@Composable
fun LuminaButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Boolean = false,
    primary: Boolean = false,
    danger: Boolean = false,
    enabled: Boolean = true,
    compact: Boolean = false,
    small: Boolean = false,
    icon: String? = null,
    onFocused: (Boolean) -> Unit = {},
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    LaunchedEffect(focused) { onFocused(focused) }
    val hot = enabled && focused
    val container by animateColorAsState(
        when {
            !enabled -> ControlFill.copy(alpha = 0.04f)
            hot && danger -> Danger
            hot && primary -> AmberBright
            hot -> FocusFill
            primary -> Amber
            danger -> Danger.copy(alpha = 0.16f)
            accent -> AmberSoft
            else -> ControlFill
        },
        tween(Motion.Fast),
        label = "button-container",
    )
    val content = when {
        !enabled -> Mist.copy(alpha = 0.38f)
        hot && danger -> OnDanger
        hot && primary -> OnAmber
        hot -> OnFocusFill
        primary -> OnAmber
        danger -> Danger
        accent -> Amber
        else -> Mist
    }
    val radius = if (compact || small) Radius.Pill else Radius.Button
    val shape = remember(radius) { RoundedCornerShape(radius) }
    val borderMod = when {
        hot -> Modifier
        accent -> Modifier.border(1.25.dp, Amber.copy(alpha = 0.65f), shape)
        !primary && !danger && enabled -> Modifier.border(1.dp, Hairline, shape)
        else -> Modifier
    }
    val btnHeight = when {
        small -> 32.dp
        compact -> Dims.Chip
        else -> Dims.Button
    }
    val hPad = when {
        small -> 12.dp
        compact -> Space.Md
        else -> Space.Lg
    }
    Row(
        modifier
            .height(btnHeight)
            .widthIn(min = if (compact || small) 0.dp else 88.dp, max = 360.dp)
            .luminaFocus(hot, radius, FocusStyle.ButtonScale, ring = primary || danger, glow = false)
            .clip(shape)
            .background(container)
            .then(borderMod)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = hPad),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            TransportGlyph(icon, content, if (small) 15.dp else if (compact) 18.dp else 20.dp)
            Spacer(Modifier.width(if (small) 6.dp else Space.Xs))
        }
        Text(
            label,
            color = content,
            style = if (small) LuminaType.Caption else LuminaType.Label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            softWrap = false,
        )
    }
}

/** A pill for choices that live side by side: genres, seasons, option values. [selected] is the current choice. */
@Composable
fun LuminaChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    small: Boolean = false,
    onFocused: (Boolean) -> Unit = {},
) {
    LuminaButton(label, onClick, modifier, accent = selected, compact = true, small = small, onFocused = onFocused)
}

/** Full-width row with a trailing value, for settings-style lists. */
@Composable
fun WideButton(
    label: String,
    value: String? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val container by animateColorAsState(if (focused) FocusFill else ControlFill, tween(Motion.Fast), label = "wide-container")
    val content = if (focused) OnFocusFill else Mist
    val shape = remember { RoundedCornerShape(Radius.Button) }
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = Dims.ListRow)
            .luminaFocus(focused, Radius.Button, FocusStyle.RowScale, ring = false, glow = false)
            .clip(shape)
            .background(container)
            .then(if (!focused) Modifier.border(1.dp, Hairline, shape) else Modifier)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = Space.Lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            color = content,
            style = LuminaType.Subtitle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            softWrap = false,
            modifier = Modifier.weight(1f),
        )
        if (value != null) {
            Text(value, color = content, style = LuminaType.Label, maxLines = 1, softWrap = false)
        }
    }
}

/** A destructive action that asks twice: the first press arms it, the second within four seconds runs it. */
@Composable
fun ConfirmButton(
    label: String,
    confirmLabel: String,
    modifier: Modifier = Modifier,
    compact: Boolean = true,
    onConfirm: () -> Unit,
) {
    var armed by remember { mutableStateOf(false) }
    LaunchedEffect(armed) {
        if (armed) {
            delay(4_000)
            armed = false
        }
    }
    LuminaButton(
        if (armed) confirmLabel else label,
        modifier = modifier,
        danger = true,
        compact = compact,
        onFocused = { if (!it) armed = false },
        onClick = {
            if (armed) {
                armed = false
                onConfirm()
            } else {
                armed = true
            }
        },
    )
}
