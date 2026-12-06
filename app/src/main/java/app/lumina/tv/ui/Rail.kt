package app.lumina.tv.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import app.lumina.tv.ui.theme.Amber
import app.lumina.tv.ui.theme.FocusFill
import app.lumina.tv.ui.theme.Ink
import app.lumina.tv.ui.theme.LuminaType
import app.lumina.tv.ui.theme.Mist
import app.lumina.tv.ui.theme.Motion
import app.lumina.tv.ui.theme.OnAmber
import app.lumina.tv.ui.theme.OnFocusFill
import app.lumina.tv.ui.theme.Overscan

/** Width the rail reserves in layout. Focus reveals the full overlay without re-measuring rows. */
val RailWidth = 88.dp
private val RailExpanded = 264.dp
private val RailInset = 16.dp
private val SlotHeight = 50.dp
private val IconArea = 56.dp
private val PillShape = RoundedCornerShape(50)
private val IndicatorShape = RoundedCornerShape(99.dp)

/**
 * Left navigation rail. Collapsed to icons with a subtle amber active bar while content has focus;
 * focusing inside fades in the labels and scrim using GPU graphicsLayer—zero per-frame width relayout.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun Rail(
    current: Route,
    profile: String,
    profileColor: Color?,
    onSelect: (Route) -> Unit,
    entry: FocusRequester,
    onEnterContent: () -> Boolean,
    onFocusChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val items = remember(profile) {
        listOf(
            Route.Home to ("home" to "Home"),
            Route.Discover to ("discover" to "Discover"),
            Route.Library to ("library" to "Library"),
            Route.Addons to ("addons" to "Add-ons"),
            Route.Search to ("search" to "Search"),
            Route.Settings to ("settings" to "Settings"),
            Route.Profiles to ("profile" to profile.ifBlank { "Profiles" }),
        )
    }
    val own = remember { List(items.size) { FocusRequester() } }
    val selectedIndex = items.indexOfFirst { (route, _) ->
        if (route is Route.Profiles) current is Route.Profiles else current == route
    }
    fun requesterAt(index: Int) = if (index == selectedIndex) entry else own[index]
    var focusedIndex by remember { mutableIntStateOf(-1) }
    val expanded = focusedIndex >= 0
    LaunchedEffect(expanded) { onFocusChange(expanded) }
    val reveal = animateFloatAsState(
        targetValue = if (expanded) 1f else 0f,
        animationSpec = tween(Motion.Normal, easing = FastOutSlowInEasing),
        label = "rail-reveal",
    )
    val railBoxWidth = if (expanded || reveal.value > 0.01f) RailExpanded else RailWidth
    Box(modifier.width(railBoxWidth).fillMaxHeight()) {
        // Soft dark glass gradient overlay when expanded (alpha driven purely on GPU).
        Box(
            Modifier
                .matchParentSize()
                .graphicsLayer { alpha = reveal.value }
                .background(
                    Brush.horizontalGradient(
                        0f to Ink.copy(alpha = 0.98f),
                        0.76f to Ink.copy(alpha = 0.93f),
                        1f to Color.Transparent,
                    ),
                ),
        )
        Column(
            Modifier
                .fillMaxHeight()
                .padding(start = RailInset, top = Overscan.Vertical, bottom = Overscan.Vertical)
                .focusProperties { enter = { entry } }
                .focusGroup()
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown || focusedIndex < 0) return@onPreviewKeyEvent false
                    val next = when (event.key) {
                        Key.DirectionDown -> (focusedIndex + 1).coerceAtMost(items.lastIndex)
                        Key.DirectionUp -> (focusedIndex - 1).coerceAtLeast(0)
                        Key.DirectionRight -> return@onPreviewKeyEvent onEnterContent()
                        else -> return@onPreviewKeyEvent false
                    }
                    if (next != focusedIndex) runCatching { requesterAt(next).requestFocus() }
                    true
                },
        ) {
            Row(Modifier.height(SlotHeight), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(IconArea), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(Amber),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("L", color = OnAmber, style = LuminaType.Subtitle.copy(fontWeight = FontWeight.Bold))
                    }
                }
                Text(
                    "Lumina",
                    color = Mist,
                    style = LuminaType.Title,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.graphicsLayer {
                        alpha = reveal.value
                        translationX = (1f - reveal.value) * -10f
                    },
                )
            }
            Spacer(Modifier.height(10.dp))
            items.forEachIndexed { index, (route, pair) ->
                val (kind, label) = pair
                if (index == items.lastIndex) Spacer(Modifier.weight(1f))
                RailSlot(
                    kind = kind,
                    label = label,
                    selected = index == selectedIndex,
                    expanded = expanded,
                    revealProvider = { reveal.value },
                    requester = requesterAt(index),
                    onFocused = { focused ->
                        if (focused) focusedIndex = index
                        else if (focusedIndex == index) focusedIndex = -1
                    },
                    onClick = { onSelect(if (route is Route.Profiles) Route.Profiles else route) },
                    letter = if (kind == "profile") profile.take(1).uppercase().ifBlank { "P" } else null,
                    avatar = if (kind == "profile") profileColor else null,
                )
            }
        }
    }
}

@Composable
private fun RailSlot(
    kind: String,
    label: String,
    selected: Boolean,
    expanded: Boolean,
    revealProvider: () -> Float,
    requester: FocusRequester,
    onFocused: (Boolean) -> Unit,
    onClick: () -> Unit,
    letter: String? = null,
    avatar: Color? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    LaunchedEffect(focused) { onFocused(focused) }
    val tint by animateColorAsState(
        when {
            focused -> OnFocusFill
            selected -> Amber
            else -> Mist.copy(alpha = 0.68f)
        },
        tween(Motion.Fast),
        label = "rail-tint",
    )
    val fill by animateColorAsState(
        when {
            focused -> FocusFill
            selected -> Amber.copy(alpha = 0.14f)
            else -> Color.Transparent
        },
        tween(Motion.Fast),
        label = "rail-fill",
    )
    Box(
        Modifier
            .width(if (expanded) RailExpanded - RailInset * 2 else IconArea)
            .height(SlotHeight - 4.dp)
            .focusRequester(requester)
            .semantics {
                contentDescription = label
                this.selected = selected
            }
            .clip(PillShape)
            .background(fill)
            .clickable(interactionSource = interaction, indication = null, role = Role.Tab, onClick = onClick),
    ) {
        if (selected && !focused) {
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 3.dp)
                    .width(3.dp)
                    .height(20.dp)
                    .clip(IndicatorShape)
                    .background(Amber),
            )
        }
        Row(
            Modifier.fillMaxHeight(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.width(IconArea).fillMaxHeight(), contentAlignment = Alignment.Center) {
                if (letter != null) {
                    Box(
                        Modifier.size(32.dp).clip(CircleShape).background(avatar ?: Amber),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(letter, color = OnAmber, style = LuminaType.Label.copy(fontWeight = FontWeight.Bold))
                    }
                } else {
                    RailGlyph(kind, tint)
                }
            }
            if (expanded) {
                Text(
                    label,
                    color = tint,
                    style = LuminaType.Subtitle,
                    maxLines = 1,
                    overflow = TextOverflow.Clip,
                    softWrap = false,
                    modifier = Modifier.graphicsLayer {
                        val r = revealProvider()
                        alpha = r
                        translationX = (1f - r) * -8f
                    },
                )
            }
        }
    }
}

@Composable
private fun RailGlyph(kind: String, tint: Color) {
    Canvas(Modifier.size(24.dp)) {
        val s = size.minDimension
        val stroke = Stroke(width = s * 0.09f, cap = StrokeCap.Round)
        when (kind) {
            "home" -> drawPath(
                Path().apply {
                    moveTo(s * 0.18f, s * 0.46f)
                    lineTo(s * 0.50f, s * 0.18f)
                    lineTo(s * 0.82f, s * 0.46f)
                    lineTo(s * 0.70f, s * 0.46f)
                    lineTo(s * 0.70f, s * 0.80f)
                    lineTo(s * 0.30f, s * 0.80f)
                    lineTo(s * 0.30f, s * 0.46f)
                    close()
                },
                tint,
            )
            "discover" -> {
                drawCircle(tint, radius = s * 0.28f, style = stroke)
                drawLine(tint, Offset(s * 0.50f, s * 0.26f), Offset(s * 0.50f, s * 0.74f), strokeWidth = s * 0.08f, cap = StrokeCap.Round)
                drawLine(tint, Offset(s * 0.26f, s * 0.50f), Offset(s * 0.74f, s * 0.50f), strokeWidth = s * 0.08f, cap = StrokeCap.Round)
            }
            "library" -> drawPath(
                Path().apply {
                    moveTo(s * 0.30f, s * 0.16f)
                    lineTo(s * 0.70f, s * 0.16f)
                    lineTo(s * 0.70f, s * 0.84f)
                    lineTo(s * 0.50f, s * 0.68f)
                    lineTo(s * 0.30f, s * 0.84f)
                    close()
                },
                tint,
            )
            "addons" -> {
                listOf(0.18f to 0.18f, 0.52f to 0.18f, 0.18f to 0.52f, 0.52f to 0.52f).forEach { (x, y) ->
                    drawRoundRect(
                        color = tint,
                        topLeft = Offset(s * x, s * y),
                        size = Size(s * 0.30f, s * 0.30f),
                        cornerRadius = CornerRadius(s * 0.08f, s * 0.08f),
                    )
                }
            }
            "search" -> {
                drawCircle(tint, radius = s * 0.24f, center = Offset(s * 0.42f, s * 0.42f), style = stroke)
                drawLine(tint, Offset(s * 0.60f, s * 0.60f), Offset(s * 0.82f, s * 0.82f), strokeWidth = s * 0.10f, cap = StrokeCap.Round)
            }
            "settings" -> {
                listOf(0.28f, 0.50f, 0.72f).forEachIndexed { index, y ->
                    drawLine(tint, Offset(s * 0.18f, s * y), Offset(s * 0.82f, s * y), strokeWidth = s * 0.08f, cap = StrokeCap.Round)
                    val knob = if (index == 1) 0.34f else 0.64f
                    drawCircle(tint, radius = s * 0.08f, center = Offset(s * knob, s * y))
                }
            }
            else -> drawCircle(tint, radius = s * 0.28f, style = stroke)
        }
    }
}
