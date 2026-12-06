package app.lumina.tv.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import app.lumina.tv.ui.theme.Amber
import app.lumina.tv.ui.theme.Ink
import app.lumina.tv.ui.theme.LuminaType
import app.lumina.tv.ui.theme.Mist
import app.lumina.tv.ui.theme.MistDim
import app.lumina.tv.ui.theme.Motion
import app.lumina.tv.ui.theme.Radius
import app.lumina.tv.ui.theme.Space
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision

/** Section heading above a shelf or a group of controls. */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        color = Mist,
        style = LuminaType.Title,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

/** Screen title with an optional one-line explanation. */
@Composable
fun ScreenHeader(title: String, modifier: Modifier = Modifier, subtitle: String? = null) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Space.Xxs)) {
        Text(title, color = Mist, style = LuminaType.Headline, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (!subtitle.isNullOrBlank()) {
            Text(subtitle, color = MistDim, style = LuminaType.BodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** A moving sheen shared by every skeleton block that is handed the same brush. */
@Composable
fun rememberShimmerBrush(): Brush {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 1400, easing = LinearEasing)),
        label = "shimmer-phase",
    )
    val center = phase * 1600f - 300f
    return Brush.horizontalGradient(
        colors = listOf(Color.White.copy(alpha = 0.05f), Color.White.copy(alpha = 0.12f), Color.White.copy(alpha = 0.05f)),
        startX = center - 300f,
        endX = center + 300f,
    )
}

/** Placeholder row of poster-shaped blocks while a shelf loads. Not focusable, so D-pad passes over it. */
@Composable
fun PosterSkeletonRow(
    modifier: Modifier = Modifier,
    count: Int = 6,
    width: Dp = 140.dp,
    ratio: Float = 2f / 3f,
) {
    val brush = rememberShimmerBrush()
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(Space.Md)) {
        repeat(count) {
            Box(
                Modifier
                    .width(width)
                    .aspectRatio(ratio)
                    .clip(RoundedCornerShape(Radius.Card))
                    .background(brush),
            )
        }
    }
}

/** Spinner for waits with no known length. */
@Composable
fun Spinner(modifier: Modifier = Modifier, diameter: Dp = 48.dp) {
    val transition = rememberInfiniteTransition(label = "spinner")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 900, easing = LinearEasing)),
        label = "spinner-angle",
    )
    Canvas(
        modifier
            .size(diameter)
            .semantics { contentDescription = "Loading" },
    ) {
        drawArc(
            color = Amber,
            startAngle = angle,
            sweepAngle = 110f,
            useCenter = false,
            style = Stroke(width = (diameter.value / 10f).dp.toPx(), cap = StrokeCap.Round),
        )
    }
}

/** Centered spinner with a line of text. */
@Composable
fun LoadingState(message: String, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Spinner()
        Text(
            message,
            color = MistDim,
            style = LuminaType.Body,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = Space.Md),
        )
    }
}

/**
 * Empty or failed screen. If there is something the viewer can do about it, [actionLabel] adds a button that
 * takes focus on arrival, so the remote is never left with nothing to press.
 */
@Composable
fun EmptyState(
    title: String,
    message: String?,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val requester = remember { FocusRequester() }
    val actionable = actionLabel != null && onAction != null
    if (actionable) {
        LaunchedEffect(Unit) {
            kotlinx.coroutines.delay(60)
            runCatching { requester.requestFocus() }
        }
    }
    Column(
        modifier.fillMaxSize().padding(horizontal = Space.Xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(title, color = Mist, style = LuminaType.Headline, textAlign = TextAlign.Center)
        if (!message.isNullOrBlank()) {
            Text(
                message,
                color = MistDim,
                style = LuminaType.Body,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = Space.Xs).fillMaxWidth(0.6f),
            )
        }
        if (actionable) {
            LuminaButton(
                actionLabel.orEmpty(),
                onClick = { onAction?.invoke() },
                primary = true,
                modifier = Modifier.padding(top = Space.Lg).focusRequester(requester),
            )
        }
    }
}

/** Full-bleed artwork downsampled to 720p for fast TV decoding, crossfaded cleanly when the URL changes. */
@Composable
fun Backdrop(url: String?, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Crossfade(
        targetState = url?.takeIf { it.isNotBlank() },
        animationSpec = tween(Motion.Slow),
        modifier = modifier,
        label = "backdrop",
    ) { current ->
        if (current != null) {
            val request = remember(current) {
                ImageRequest.Builder(context)
                    .data(current)
                    .size(1280, 720)
                    .precision(Precision.INEXACT)
                    .crossfade(false)
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(Modifier.fillMaxSize())
        }
    }
}

/** Cinematic multi-stop vignette darkening the left and bottom so hero copy stays crisp on any artwork. */
@Composable
fun HeroScrim(modifier: Modifier = Modifier) {
    Box(
        modifier
            .background(
                Brush.horizontalGradient(
                    0f to Ink.copy(alpha = 0.98f),
                    0.34f to Ink.copy(alpha = 0.78f),
                    0.62f to Ink.copy(alpha = 0.28f),
                    1f to Color.Transparent,
                ),
            ),
    )
    Box(
        modifier
            .background(
                Brush.verticalGradient(
                    0f to Ink.copy(alpha = 0.28f),
                    0.42f to Color.Transparent,
                    0.78f to Ink.copy(alpha = 0.78f),
                    1f to Ink,
                ),
            ),
    )
}
