package app.lumina.tv.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.window.Dialog
import androidx.tv.material3.Text
import app.lumina.tv.data.ProgressEntry
import app.lumina.tv.ui.requestFocusWhenReady
import app.lumina.tv.ui.theme.Amber
import app.lumina.tv.ui.theme.CardBorder
import app.lumina.tv.ui.theme.Hairline
import app.lumina.tv.ui.theme.InkCard
import app.lumina.tv.ui.theme.InkRaised
import app.lumina.tv.ui.theme.LuminaType
import app.lumina.tv.ui.theme.Mist
import app.lumina.tv.ui.theme.MistDim
import app.lumina.tv.ui.theme.Radius
import app.lumina.tv.ui.theme.Space
import app.lumina.tv.ui.theme.luminaFocus
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import coil.request.ImageRequest
import coil.size.Precision

private val PosterRatio = 2f / 3f
private val LandscapeRatio = 16f / 9f
private val CardShape = RoundedCornerShape(Radius.Card)
private val BadgeShape = RoundedCornerShape(6.dp)
private val ProgressShape = RoundedCornerShape(99.dp)

@Immutable
data class CardStyleSpec(
    val key: String,
    val label: String,
    val width: Dp,
    val ratio: Float,
    val landscape: Boolean,
    val gridColumns: Int,
    val decodeWidth: Int,
    val decodeHeight: Int,
)

val CardStyles: List<CardStyleSpec> = listOf(
    CardStyleSpec(
        key = "small",
        label = "Small Poster",
        width = 114.dp,
        ratio = 2f / 3f,
        landscape = false,
        gridColumns = 6,
        decodeWidth = 260,
        decodeHeight = 390,
    ),
    CardStyleSpec(
        key = "regular",
        label = "Poster",
        width = 140.dp,
        ratio = 2f / 3f,
        landscape = false,
        gridColumns = 5,
        decodeWidth = 320,
        decodeHeight = 480,
    ),
    CardStyleSpec(
        key = "large",
        label = "Large Poster",
        width = 176.dp,
        ratio = 2f / 3f,
        landscape = false,
        gridColumns = 4,
        decodeWidth = 380,
        decodeHeight = 570,
    ),
    CardStyleSpec(
        key = "tall",
        label = "Long Poster",
        width = 136.dp,
        ratio = 0.60f,
        landscape = false,
        gridColumns = 5,
        decodeWidth = 320,
        decodeHeight = 534,
    ),
    CardStyleSpec(
        key = "landscape",
        label = "Landscape 16:9",
        width = 248.dp,
        ratio = 16f / 9f,
        landscape = true,
        gridColumns = 3,
        decodeWidth = 520,
        decodeHeight = 292,
    ),
)

fun cardStyleFor(key: String?): CardStyleSpec =
    CardStyles.firstOrNull { it.key == key } ?: CardStyles[1]

private fun Modifier.cardWidth(width: Dp): Modifier =
    if (width.isSpecified) this.width(width) else this.fillMaxWidth()

/** Card with its name and a caption underneath. Used in grids and library shelves. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PosterCard(
    name: String,
    poster: String?,
    caption: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = Dp.Unspecified,
    ratio: Float = PosterRatio,
    decodeWidth: Int = 320,
    decodeHeight: Int = 480,
    onLongClick: (() -> Unit)? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    Column(
        modifier
            .cardWidth(width)
            .semantics { contentDescription = listOfNotNull(name, caption).joinToString(", ") }
            .then(
                if (onLongClick != null) {
                    Modifier
                        .onKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown && event.key == Key.Menu) {
                                onLongClick()
                                true
                            } else {
                                false
                            }
                        }
                        .combinedClickable(
                            interactionSource = interaction,
                            indication = null,
                            role = Role.Button,
                            onClick = onClick,
                            onLongClick = onLongClick,
                        )
                } else {
                    Modifier.clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
                },
            ),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(ratio)
                .luminaFocus(focused, Radius.Card)
                .clip(CardShape)
                .then(if (!focused) Modifier.border(1.dp, CardBorder, CardShape) else Modifier),
        ) {
            PosterImage(
                url = poster,
                label = name,
                modifier = Modifier.fillMaxSize(),
                radius = 0.dp,
                decodeWidth = decodeWidth,
                decodeHeight = decodeHeight,
            )
        }
        Text(
            text = name,
            color = if (focused) Color.White else Mist,
            style = LuminaType.BodySmall.copy(fontWeight = FontWeight.Medium),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = Space.Xs, start = Space.Xxs, end = Space.Xxs),
        )
        if (!caption.isNullOrBlank()) {
            Text(
                text = caption,
                color = MistDim,
                style = LuminaType.Caption,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = Space.Xxs, end = Space.Xxs),
            )
        }
    }
}

/** Landscape card with the title underneath and an optional resume bar. Used by the library. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WideCard(
    title: String,
    subtitle: String?,
    image: String?,
    progress: Float?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = 256.dp,
    onLongClick: (() -> Unit)? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    Column(
        modifier
            .cardWidth(width)
            .semantics { contentDescription = listOfNotNull(title, subtitle).joinToString(", ") }
            .then(
                if (onLongClick != null) {
                    Modifier
                        .onKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown && event.key == Key.Menu) {
                                onLongClick()
                                true
                            } else {
                                false
                            }
                        }
                        .combinedClickable(
                            interactionSource = interaction,
                            indication = null,
                            role = Role.Button,
                            onClick = onClick,
                            onLongClick = onLongClick,
                        )
                } else {
                    Modifier.clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
                },
            ),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(LandscapeRatio)
                .luminaFocus(focused, Radius.Card)
                .clip(CardShape)
                .then(if (!focused) Modifier.border(1.dp, CardBorder, CardShape) else Modifier),
        ) {
            PosterImage(
                url = image,
                label = title,
                modifier = Modifier.fillMaxSize(),
                radius = 0.dp,
                decodeWidth = 540,
                decodeHeight = 304,
            )
            if (progress != null && progress > 0f) {
                ProgressBar(progress, Modifier.align(Alignment.BottomStart))
            }
        }
        Text(
            text = title,
            color = if (focused) Color.White else Mist,
            style = LuminaType.BodySmall.copy(fontWeight = FontWeight.Medium),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = Space.Xs, start = Space.Xxs, end = Space.Xxs),
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                color = MistDim,
                style = LuminaType.Caption,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = Space.Xxs, end = Space.Xxs),
            )
        }
    }
}

/** Shelf artwork tile supporting portrait, tall/long poster, and 16:9 landscape OTT views. */
@Composable
fun PosterTile(
    name: String,
    poster: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = Dp.Unspecified,
    ratio: Float = PosterRatio,
    decodeWidth: Int = 320,
    decodeHeight: Int = 480,
    showTitleOverlay: Boolean = false,
) {
    CardFrame(onClick, modifier.cardWidth(width).aspectRatio(ratio).semantics { contentDescription = name }) { _ ->
        PosterImage(
            url = poster,
            label = name,
            modifier = Modifier.fillMaxSize(),
            radius = 0.dp,
            decodeWidth = decodeWidth,
            decodeHeight = decodeHeight,
        )
        if (showTitleOverlay) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            0.45f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.88f),
                        ),
                    ),
            )
            Text(
                name,
                color = Color.White,
                style = LuminaType.BodySmall.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = Space.Sm, vertical = Space.Xs),
            )
        }
    }
}

/** Landscape artwork with the episode, title and time left drawn over it. */
@Composable
fun ContinueCard(
    title: String,
    episode: String?,
    timeLeft: String?,
    image: String?,
    progress: Float?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = Dp.Unspecified,
    onLongClick: (() -> Unit)? = null,
) {
    val description = listOfNotNull(title, episode, timeLeft).joinToString(", ")
    CardFrame(
        onClick,
        modifier.cardWidth(width).aspectRatio(LandscapeRatio).semantics { contentDescription = description },
        onLongClick = onLongClick,
    ) { focused ->
        PosterImage(
            url = image,
            label = title,
            modifier = Modifier.fillMaxSize(),
            radius = 0.dp,
            decodeWidth = 560,
            decodeHeight = 315,
        )
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.38f to Color.Black.copy(alpha = 0.12f),
                        1f to Color.Black.copy(alpha = 0.92f),
                    ),
                ),
        )
        if (focused && onLongClick != null) {
            Text(
                "Hold OK",
                color = Mist,
                style = LuminaType.Caption,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(Space.Xs)
                    .background(Color.Black.copy(alpha = 0.76f), BadgeShape)
                    .padding(horizontal = Space.Xs, vertical = 3.dp),
            )
        }
        if (!timeLeft.isNullOrBlank()) {
            Text(
                timeLeft,
                color = Color.White,
                style = LuminaType.Caption,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(Space.Xs)
                    .background(Color.Black.copy(alpha = 0.72f), BadgeShape)
                    .padding(horizontal = Space.Xs, vertical = 3.dp),
            )
        }
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .padding(start = Space.Sm, end = Space.Sm, bottom = Space.Sm),
        ) {
            if (!episode.isNullOrBlank()) {
                Text(
                    episode,
                    color = Amber,
                    style = LuminaType.Caption.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                title,
                color = Color.White,
                style = LuminaType.Subtitle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (progress != null && progress > 0f) {
            ProgressBar(progress, Modifier.align(Alignment.BottomStart))
        }
    }
}

/** Shared frame for artwork-only cards: focus ring, scale, rounded clip and a click target. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CardFrame(
    onClick: () -> Unit,
    modifier: Modifier,
    onLongClick: (() -> Unit)? = null,
    content: @Composable BoxScope.(focused: Boolean) -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    Box(
        modifier
            .luminaFocus(focused, Radius.Card)
            .clip(CardShape)
            .then(if (!focused) Modifier.border(1.dp, CardBorder, CardShape) else Modifier)
            .then(
                if (onLongClick != null) {
                    Modifier
                        .onKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown && event.key == Key.Menu) {
                                onLongClick()
                                true
                            } else {
                                false
                            }
                        }
                        .combinedClickable(
                            interactionSource = interaction,
                            indication = null,
                            role = Role.Button,
                            onClick = onClick,
                            onLongClick = onLongClick,
                        )
                } else {
                    Modifier.clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
                },
            ),
    ) {
        content(focused)
    }
}

/** TV-remote-friendly action dialog shown when holding OK/Select (or pressing Menu) on a Continue Watching card. */
@Composable
fun ContinueActionDialog(
    entry: ProgressEntry,
    onDetails: () -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
    onMarkWatched: (() -> Unit)? = null,
) {
    val firstFocus = remember { FocusRequester() }
    // Ignore trailing key-repeat / key-up from the OK hold that opened this dialog.
    var armed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { firstFocus.requestFocusWhenReady(attempts = 8) }
    val subtitle = when {
        entry.season != null && entry.episode != null ->
            listOfNotNull("S${entry.season} E${entry.episode}", entry.videoTitle).joinToString(" · ")
        !entry.videoTitle.isNullOrBlank() -> entry.videoTitle
        else -> null
    }
    val detailsLabel = if (entry.type == "series") "Go to show details" else "Go to movie details"
    Dialog(onDismissRequest = onDismiss) {
        val shape = remember { RoundedCornerShape(Radius.Panel) }
        Column(
            Modifier
                .width(420.dp)
                .clip(shape)
                .background(InkRaised)
                .border(1.dp, Hairline, shape)
                .onPreviewKeyEvent { event ->
                    val isSelect = event.key == Key.DirectionCenter || event.key == Key.Enter || event.key == Key.NumPadEnter
                    if (!isSelect) return@onPreviewKeyEvent false
                    when (event.type) {
                        KeyEventType.KeyDown -> {
                            if (event.nativeKeyEvent.repeatCount > 0) {
                                true
                            } else {
                                armed = true
                                false
                            }
                        }
                        KeyEventType.KeyUp -> !armed
                        else -> false
                    }
                }
                .padding(Space.Lg),
            verticalArrangement = Arrangement.spacedBy(Space.Sm),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    entry.name,
                    color = Mist,
                    style = LuminaType.Title,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        subtitle,
                        color = Amber,
                        style = LuminaType.BodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            LuminaButton(
                detailsLabel,
                primary = true,
                onClick = {
                    onDismiss()
                    onDetails()
                },
                modifier = Modifier.fillMaxWidth().focusRequester(firstFocus),
            )
            if (onMarkWatched != null) {
                LuminaButton(
                    "Mark watched",
                    icon = "check",
                    onClick = {
                        onDismiss()
                        onMarkWatched()
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            LuminaButton(
                "Remove from Continue Watching",
                danger = true,
                onClick = {
                    onDismiss()
                    onRemove()
                },
                modifier = Modifier.fillMaxWidth(),
            )
            LuminaButton(
                "Cancel",
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** TV-remote-friendly action dialog shown when holding OK/Select (or pressing Menu) on a Watchlist card. */
@Composable
fun WatchlistActionDialog(
    name: String,
    listName: String,
    onDetails: () -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    val firstFocus = remember { FocusRequester() }
    var armed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { firstFocus.requestFocusWhenReady(attempts = 8) }
    Dialog(onDismissRequest = onDismiss) {
        val shape = remember { RoundedCornerShape(Radius.Panel) }
        Column(
            Modifier
                .width(420.dp)
                .clip(shape)
                .background(InkRaised)
                .border(1.dp, Hairline, shape)
                .onPreviewKeyEvent { event ->
                    val isSelect = event.key == Key.DirectionCenter || event.key == Key.Enter || event.key == Key.NumPadEnter
                    if (!isSelect) return@onPreviewKeyEvent false
                    when (event.type) {
                        KeyEventType.KeyDown -> {
                            if (event.nativeKeyEvent.repeatCount > 0) {
                                true
                            } else {
                                armed = true
                                false
                            }
                        }
                        KeyEventType.KeyUp -> !armed
                        else -> false
                    }
                }
                .padding(Space.Lg),
            verticalArrangement = Arrangement.spacedBy(Space.Sm),
        ) {
            Text(
                name,
                color = Mist,
                style = LuminaType.Title,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            LuminaButton(
                "Open details",
                primary = true,
                onClick = {
                    onDismiss()
                    onDetails()
                },
                modifier = Modifier.fillMaxWidth().focusRequester(firstFocus),
            )
            LuminaButton(
                "Remove from $listName",
                icon = "remove",
                danger = true,
                onClick = {
                    onDismiss()
                    onRemove()
                },
                modifier = Modifier.fillMaxWidth(),
            )
            LuminaButton(
                "Cancel",
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** Thin resume bar pinned to the bottom edge of artwork. */
@Composable
fun ProgressBar(fraction: Float, modifier: Modifier = Modifier, height: Dp = 4.dp) {
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .background(Color.White.copy(alpha = 0.18f)),
    ) {
        Box(
            Modifier
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .height(height)
                .clip(ProgressShape)
                .background(Amber),
        )
    }
}

/**
 * Downsampled artwork with a tinted letter placeholder underneath.
 * Explicitly sized for TV memory efficiency so Coil never decodes full-res 4K art into poster slots.
 */
@Composable
fun PosterImage(
    url: String?,
    label: String,
    modifier: Modifier = Modifier,
    radius: Dp = Radius.Image,
    decodeWidth: Int = 320,
    decodeHeight: Int = 480,
) {
    val shape = remember(radius) { RoundedCornerShape(radius) }
    val hasUrl = !url.isNullOrBlank()
    var imageState by remember(url) { mutableStateOf<AsyncImagePainter.State>(AsyncImagePainter.State.Empty) }
    Box(
        modifier
            .then(if (radius > 0.dp) Modifier.clip(shape) else Modifier)
            .background(Brush.verticalGradient(listOf(InkCard, InkRaised))),
        contentAlignment = Alignment.Center,
    ) {
        if (!hasUrl || imageState is AsyncImagePainter.State.Error) {
            Text(
                label.trim().take(1).uppercase(),
                color = Amber.copy(alpha = 0.65f),
                style = LuminaType.Headline,
            )
        } else if (imageState !is AsyncImagePainter.State.Success) {
            Box(Modifier.fillMaxSize().background(rememberShimmerBrush()))
        }
        if (hasUrl) {
            val context = LocalContext.current
            val request = remember(url, decodeWidth, decodeHeight) {
                ImageRequest.Builder(context)
                    .data(url)
                    .size(decodeWidth, decodeHeight)
                    .precision(Precision.INEXACT)
                    .crossfade(100)
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onState = { imageState = it },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
