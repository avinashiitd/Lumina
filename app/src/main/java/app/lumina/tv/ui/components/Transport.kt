package app.lumina.tv.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import app.lumina.tv.ui.theme.Amber
import app.lumina.tv.ui.theme.AmberBright
import app.lumina.tv.ui.theme.AmberSoft
import app.lumina.tv.ui.theme.FocusFill
import app.lumina.tv.ui.theme.Hairline
import app.lumina.tv.ui.theme.LuminaType
import app.lumina.tv.ui.theme.Mist
import app.lumina.tv.ui.theme.Motion
import app.lumina.tv.ui.theme.OnAmber
import app.lumina.tv.ui.theme.OnFocusFill
import app.lumina.tv.ui.theme.Radius
import app.lumina.tv.ui.theme.Space
import app.lumina.tv.ui.theme.luminaFocus

/**
 * Circular media-player icon button: clean floating icon at rest, crisp illuminated circle on focus.
 */
@Composable
fun TransportButton(
    kind: String,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Boolean = false,
    primary: Boolean = false,
    size: Dp = 44.dp,
    onFocused: (Boolean) -> Unit = {},
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    LaunchedEffect(focused) { onFocused(focused) }
    val container by animateColorAsState(
        when {
            focused && primary -> AmberBright
            focused -> FocusFill
            primary -> Color.White.copy(alpha = 0.18f)
            accent -> AmberSoft
            else -> Color.Transparent
        },
        tween(Motion.Fast),
        label = "transport-container",
    )
    val tint = when {
        focused && primary -> OnAmber
        focused -> OnFocusFill
        accent -> Amber
        else -> Mist
    }
    Box(
        modifier
            .size(size)
            .luminaFocus(focused, Radius.Pill, scale = 1.08f, ring = false, glow = false)
            .semantics { contentDescription = label }
            .clip(CircleShape)
            .background(container)
            .then(
                when {
                    accent && !focused && !primary -> Modifier.border(1.25.dp, Amber.copy(alpha = 0.6f), CircleShape)
                    primary && !focused -> Modifier.border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                    else -> Modifier
                },
            )
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        TransportGlyph(kind, tint, size * 0.46f)
    }
}

private val ToolPillShape = RoundedCornerShape(50)

/**
 * Compact glass pill for right-side media player drawers (Audio, Subtitles, Options, Episodes).
 * Self-explanatory at 10 feet without cluttering the bar with mystery icons.
 */
@Composable
fun PlayerToolPill(
    kind: String,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Boolean = false,
    onFocused: (Boolean) -> Unit = {},
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    LaunchedEffect(focused) { onFocused(focused) }
    val container by animateColorAsState(
        when {
            focused -> FocusFill
            accent -> AmberSoft
            else -> Color.White.copy(alpha = 0.10f)
        },
        tween(Motion.Fast),
        label = "player-tool-container",
    )
    val tint = when {
        focused -> OnFocusFill
        accent -> Amber
        else -> Mist
    }
    Row(
        modifier
            .height(38.dp)
            .luminaFocus(focused, Radius.Pill, scale = 1.05f, ring = false, glow = false)
            .clip(ToolPillShape)
            .background(container)
            .then(
                when {
                    focused -> Modifier
                    accent -> Modifier.border(1.25.dp, Amber.copy(alpha = 0.65f), ToolPillShape)
                    else -> Modifier.border(1.dp, Hairline, ToolPillShape)
                },
            )
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        TransportGlyph(kind, tint, 17.dp)
        Spacer(Modifier.width(7.dp))
        Text(
            label,
            color = tint,
            style = LuminaType.Caption,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            softWrap = false,
        )
    }
}

/** Cohesive vector icon set shared by player transport controls, settings categories, and buttons. */
@Composable
internal fun TransportGlyph(kind: String, tint: Color, glyphSize: Dp = 20.dp) {
    Canvas(Modifier.size(glyphSize)) {
        val s = size.minDimension
        val stroke = Stroke(width = s * 0.085f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val thinStroke = Stroke(width = s * 0.075f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (kind) {
            "play" -> drawPath(
                Path().apply {
                    moveTo(s * 0.30f, s * 0.18f)
                    lineTo(s * 0.80f, s * 0.50f)
                    lineTo(s * 0.30f, s * 0.82f)
                    close()
                },
                tint,
            )
            "pause" -> {
                drawRoundRect(tint, Offset(s * 0.23f, s * 0.18f), Size(s * 0.18f, s * 0.64f), CornerRadius(s * 0.05f))
                drawRoundRect(tint, Offset(s * 0.59f, s * 0.18f), Size(s * 0.18f, s * 0.64f), CornerRadius(s * 0.05f))
            }
            "back" -> {
                drawPath(
                    Path().apply {
                        moveTo(s * 0.48f, s * 0.24f)
                        lineTo(s * 0.12f, s * 0.50f)
                        lineTo(s * 0.48f, s * 0.76f)
                        close()
                    },
                    tint,
                )
                drawPath(
                    Path().apply {
                        moveTo(s * 0.86f, s * 0.24f)
                        lineTo(s * 0.50f, s * 0.50f)
                        lineTo(s * 0.86f, s * 0.76f)
                        close()
                    },
                    tint,
                )
            }
            "forward" -> {
                drawPath(
                    Path().apply {
                        moveTo(s * 0.14f, s * 0.24f)
                        lineTo(s * 0.50f, s * 0.50f)
                        lineTo(s * 0.14f, s * 0.76f)
                        close()
                    },
                    tint,
                )
                drawPath(
                    Path().apply {
                        moveTo(s * 0.52f, s * 0.24f)
                        lineTo(s * 0.88f, s * 0.50f)
                        lineTo(s * 0.52f, s * 0.76f)
                        close()
                    },
                    tint,
                )
            }
            "audio" -> {
                drawPath(
                    Path().apply {
                        moveTo(s * 0.14f, s * 0.38f)
                        lineTo(s * 0.32f, s * 0.38f)
                        lineTo(s * 0.54f, s * 0.20f)
                        lineTo(s * 0.54f, s * 0.80f)
                        lineTo(s * 0.32f, s * 0.62f)
                        lineTo(s * 0.14f, s * 0.62f)
                        close()
                    },
                    tint,
                )
                drawArc(tint, -42f, 84f, false, Offset(s * 0.46f, s * 0.32f), Size(s * 0.26f, s * 0.36f), style = thinStroke)
                drawArc(tint, -48f, 96f, false, Offset(s * 0.54f, s * 0.20f), Size(s * 0.34f, s * 0.60f), style = thinStroke)
            }
            "subs" -> {
                drawRoundRect(
                    tint,
                    Offset(s * 0.10f, s * 0.20f),
                    Size(s * 0.80f, s * 0.60f),
                    CornerRadius(s * 0.10f),
                    style = thinStroke,
                )
                drawLine(tint, Offset(s * 0.24f, s * 0.50f), Offset(s * 0.52f, s * 0.50f), strokeWidth = s * 0.08f, cap = StrokeCap.Round)
                drawLine(tint, Offset(s * 0.62f, s * 0.50f), Offset(s * 0.76f, s * 0.50f), strokeWidth = s * 0.08f, cap = StrokeCap.Round)
                drawLine(tint, Offset(s * 0.24f, s * 0.65f), Offset(s * 0.38f, s * 0.65f), strokeWidth = s * 0.08f, cap = StrokeCap.Round)
                drawLine(tint, Offset(s * 0.48f, s * 0.65f), Offset(s * 0.76f, s * 0.65f), strokeWidth = s * 0.08f, cap = StrokeCap.Round)
            }
            "settings" -> {
                // Clean 3-track tuner sliders icon
                listOf(0.26f to 0.64f, 0.50f to 0.36f, 0.74f to 0.66f).forEach { (y, knob) ->
                    drawLine(tint, Offset(s * 0.14f, s * y), Offset(s * 0.86f, s * y), strokeWidth = s * 0.075f, cap = StrokeCap.Round)
                    drawCircle(tint, radius = s * 0.085f, center = Offset(s * knob, s * y))
                }
            }
            "display" -> {
                // TV screen / Appearance icon
                drawRoundRect(
                    tint,
                    Offset(s * 0.10f, s * 0.18f),
                    Size(s * 0.80f, s * 0.54f),
                    CornerRadius(s * 0.08f),
                    style = thinStroke,
                )
                drawLine(tint, Offset(s * 0.34f, s * 0.84f), Offset(s * 0.66f, s * 0.84f), strokeWidth = s * 0.08f, cap = StrokeCap.Round)
            }
            "caption" -> {
                drawLine(tint, Offset(s * 0.14f, s * 0.24f), Offset(s * 0.60f, s * 0.24f), strokeWidth = s * 0.09f, cap = StrokeCap.Round)
                drawLine(tint, Offset(s * 0.37f, s * 0.24f), Offset(s * 0.37f, s * 0.78f), strokeWidth = s * 0.09f, cap = StrokeCap.Round)
                drawLine(tint, Offset(s * 0.56f, s * 0.48f), Offset(s * 0.86f, s * 0.48f), strokeWidth = s * 0.08f, cap = StrokeCap.Round)
                drawLine(tint, Offset(s * 0.71f, s * 0.48f), Offset(s * 0.71f, s * 0.78f), strokeWidth = s * 0.08f, cap = StrokeCap.Round)
            }
            "speed" -> {
                drawArc(
                    tint,
                    startAngle = 150f,
                    sweepAngle = 240f,
                    useCenter = false,
                    topLeft = Offset(s * 0.14f, s * 0.18f),
                    size = Size(s * 0.72f, s * 0.72f),
                    style = thinStroke,
                )
                drawCircle(tint, radius = s * 0.07f, center = Offset(s * 0.50f, s * 0.56f))
                drawLine(
                    tint,
                    Offset(s * 0.50f, s * 0.56f),
                    Offset(s * 0.70f, s * 0.36f),
                    strokeWidth = s * 0.085f,
                    cap = StrokeCap.Round,
                )
            }
            "fit" -> {
                val pad = s * 0.14f
                val arm = s * 0.22f
                val end = s - pad
                drawPath(
                    Path().apply {
                        moveTo(pad, pad + arm); lineTo(pad, pad); lineTo(pad + arm, pad)
                        moveTo(end - arm, pad); lineTo(end, pad); lineTo(end, pad + arm)
                        moveTo(pad, end - arm); lineTo(pad, end); lineTo(pad + arm, end)
                        moveTo(end - arm, end); lineTo(end, end); lineTo(end, end - arm)
                    },
                    tint,
                    style = thinStroke,
                )
            }
            "next" -> {
                drawPath(
                    Path().apply {
                        moveTo(s * 0.18f, s * 0.20f)
                        lineTo(s * 0.62f, s * 0.50f)
                        lineTo(s * 0.18f, s * 0.80f)
                        close()
                    },
                    tint,
                )
                drawRoundRect(tint, Offset(s * 0.69f, s * 0.20f), Size(s * 0.12f, s * 0.60f), CornerRadius(s * 0.04f))
            }
            "list" -> {
                listOf(0.26f, 0.50f, 0.74f).forEach { y ->
                    drawCircle(tint, s * 0.06f, Offset(s * 0.18f, s * y))
                    drawLine(tint, Offset(s * 0.34f, s * y), Offset(s * 0.84f, s * y), strokeWidth = s * 0.08f, cap = StrokeCap.Round)
                }
            }
            "paste" -> {
                drawRoundRect(
                    tint,
                    Offset(s * 0.22f, s * 0.24f),
                    Size(s * 0.56f, s * 0.62f),
                    CornerRadius(s * 0.08f),
                    style = stroke,
                )
                drawRoundRect(tint, Offset(s * 0.36f, s * 0.12f), Size(s * 0.28f, s * 0.18f), CornerRadius(s * 0.05f))
            }
            "up" -> drawPath(
                Path().apply {
                    moveTo(s * 0.50f, s * 0.16f)
                    lineTo(s * 0.82f, s * 0.58f)
                    lineTo(s * 0.18f, s * 0.58f)
                    close()
                },
                tint,
            )
            "down" -> drawPath(
                Path().apply {
                    moveTo(s * 0.18f, s * 0.36f)
                    lineTo(s * 0.82f, s * 0.36f)
                    lineTo(s * 0.50f, s * 0.82f)
                    close()
                },
                tint,
            )
            "remove" -> {
                drawLine(tint, Offset(s * 0.24f, s * 0.24f), Offset(s * 0.76f, s * 0.76f), strokeWidth = s * 0.1f, cap = StrokeCap.Round)
                drawLine(tint, Offset(s * 0.76f, s * 0.24f), Offset(s * 0.24f, s * 0.76f), strokeWidth = s * 0.1f, cap = StrokeCap.Round)
            }
            "bookmark" -> drawPath(
                Path().apply {
                    moveTo(s * 0.22f, s * 0.12f)
                    lineTo(s * 0.78f, s * 0.12f)
                    lineTo(s * 0.78f, s * 0.88f)
                    lineTo(s * 0.50f, s * 0.66f)
                    lineTo(s * 0.22f, s * 0.88f)
                    close()
                },
                tint,
            )
            "trailer" -> {
                drawRoundRect(
                    tint,
                    Offset(s * 0.08f, s * 0.22f),
                    Size(s * 0.84f, s * 0.56f),
                    CornerRadius(s * 0.08f),
                    style = stroke,
                )
                drawPath(
                    Path().apply {
                        moveTo(s * 0.40f, s * 0.34f)
                        lineTo(s * 0.66f, s * 0.50f)
                        lineTo(s * 0.40f, s * 0.66f)
                        close()
                    },
                    tint,
                )
            }
            "external" -> {
                drawPath(
                    Path().apply {
                        moveTo(s * 0.48f, s * 0.20f)
                        lineTo(s * 0.20f, s * 0.20f)
                        lineTo(s * 0.20f, s * 0.80f)
                        lineTo(s * 0.80f, s * 0.80f)
                        lineTo(s * 0.80f, s * 0.52f)
                    },
                    tint,
                    style = thinStroke,
                )
                drawLine(tint, Offset(s * 0.46f, s * 0.54f), Offset(s * 0.84f, s * 0.16f), strokeWidth = s * 0.085f, cap = StrokeCap.Round)
                drawPath(
                    Path().apply {
                        moveTo(s * 0.60f, s * 0.16f)
                        lineTo(s * 0.84f, s * 0.16f)
                        lineTo(s * 0.84f, s * 0.40f)
                    },
                    tint,
                    style = thinStroke,
                )
            }
            "check" -> drawPath(
                Path().apply {
                    moveTo(s * 0.16f, s * 0.52f)
                    lineTo(s * 0.40f, s * 0.76f)
                    lineTo(s * 0.84f, s * 0.24f)
                },
                tint,
                style = stroke,
            )
            "power" -> {
                drawArc(tint, 200f, 280f, false, Offset(s * 0.22f, s * 0.22f), Size(s * 0.56f, s * 0.56f), style = stroke)
                drawLine(tint, Offset(s * 0.50f, s * 0.12f), Offset(s * 0.50f, s * 0.48f), strokeWidth = s * 0.1f, cap = StrokeCap.Round)
            }
            else -> drawCircle(tint, s * 0.28f, style = stroke)
        }
    }
}
