package app.lumina.tv.ui.theme

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.zIndex

/**
 * GPU-friendly TV focus treatment: a snappy 120 ms scale-up, crisp white focus ring,
 * and subtle outer halo stroke—without per-frame shadowElevation mesh recalculation.
 * Layout size never changes, so rows never shift or re-measure when focus moves.
 */
@Composable
fun Modifier.luminaFocus(
    focused: Boolean,
    cornerRadius: Dp = Radius.Card,
    scale: Float = FocusStyle.CardScale,
    ring: Boolean = true,
    glow: Boolean = true,
): Modifier {
    val progress = animateFloatAsState(
        targetValue = if (focused) 1f else 0f,
        animationSpec = tween(Motion.Focus, easing = FastOutSlowInEasing),
        label = "focus",
    )
    return this
        .zIndex(if (focused) 1f else 0f)
        .graphicsLayer {
            val p = progress.value
            val s = 1f + (scale - 1f) * p
            scaleX = s
            scaleY = s
        }
        .drawWithContent {
            drawContent()
            val p = progress.value
            if (p > 0.01f) {
                if (glow) {
                    val halo = FocusStyle.HaloWidth.toPx()
                    val outerRadius = (cornerRadius.toPx() + halo * 0.35f).coerceAtLeast(0f)
                    drawRoundRect(
                        color = FocusHalo.copy(alpha = FocusHalo.alpha * p),
                        topLeft = Offset(-halo * 0.35f, -halo * 0.35f),
                        size = Size(size.width + halo * 0.7f, size.height + halo * 0.7f),
                        cornerRadius = CornerRadius(outerRadius, outerRadius),
                        style = Stroke(halo),
                    )
                }
                if (ring) {
                    val width = FocusStyle.RingWidth.toPx()
                    val radius = (cornerRadius.toPx() - width / 2f).coerceAtLeast(0f)
                    drawRoundRect(
                        color = FocusRing.copy(alpha = p),
                        topLeft = Offset(width / 2f, width / 2f),
                        size = Size(size.width - width, size.height - width),
                        cornerRadius = CornerRadius(radius, radius),
                        style = Stroke(width),
                    )
                }
            }
        }
}

/**
 * Softly fades the top edge of a scrolling region using a lightweight gradient overlay
 * instead of CompositingStrategy.Offscreen, avoiding full-screen FBO stalls on TV GPUs.
 */
fun Modifier.fadeTopEdge(height: Dp, color: Color = Ink): Modifier = this.drawWithContent {
    drawContent()
    val fade = height.toPx()
    if (fade > 0f) {
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(color, Color.Transparent),
                startY = 0f,
                endY = fade,
            ),
            size = Size(size.width, fade),
        )
    }
}
