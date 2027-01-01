package app.lumina.tv.ui.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.Text
import app.lumina.tv.data.LuminaRepository
import app.lumina.tv.data.PlaybackRequest
import app.lumina.tv.data.StreamOffer
import app.lumina.tv.data.VideoRef
import app.lumina.tv.data.streamEstimatedBytes
import app.lumina.tv.data.streamHeading
import app.lumina.tv.data.streamPropertyLabels
import app.lumina.tv.data.streamReleaseName
import app.lumina.tv.data.streamResolutionRank
import app.lumina.tv.data.streamSmoothnessScore
import app.lumina.tv.ui.components.Backdrop
import app.lumina.tv.ui.components.EmptyState
import app.lumina.tv.ui.components.HeroScrim
import app.lumina.tv.ui.components.LuminaChip
import app.lumina.tv.ui.components.Spinner
import app.lumina.tv.ui.components.rememberShimmerBrush
import app.lumina.tv.ui.requestFocusWhenReady
import app.lumina.tv.ui.theme.Amber
import app.lumina.tv.ui.theme.AmberSoft
import app.lumina.tv.ui.theme.Danger
import app.lumina.tv.ui.theme.FocusFill
import app.lumina.tv.ui.theme.FocusStyle
import app.lumina.tv.ui.theme.GlassPanel
import app.lumina.tv.ui.theme.Hairline
import app.lumina.tv.ui.theme.OnFocusFill
import app.lumina.tv.ui.theme.Ink
import app.lumina.tv.ui.theme.InkCardFocused
import app.lumina.tv.ui.theme.InkRaised
import app.lumina.tv.ui.theme.LuminaType
import app.lumina.tv.ui.theme.Mist
import app.lumina.tv.ui.theme.MistDim
import app.lumina.tv.ui.theme.Motion
import app.lumina.tv.ui.theme.OnAmber
import app.lumina.tv.ui.theme.Overscan
import app.lumina.tv.ui.theme.Radius
import app.lumina.tv.ui.theme.Space
import app.lumina.tv.ui.theme.Success
import app.lumina.tv.ui.theme.fadeTopEdge
import app.lumina.tv.ui.theme.luminaFocus
import kotlinx.coroutines.launch

class StreamsViewModel(
    private val repo: LuminaRepository,
    private val type: String,
    private val videoId: String,
    private val metaId: String,
    private val name: String,
    private val poster: String?,
    private val background: String?,
    private val videoTitle: String?,
    private val season: Int?,
    private val episode: Int?,
    private val resumeMs: Long,
    private val upcoming: List<VideoRef>,
) : ViewModel() {
    var loading by mutableStateOf(true)
    var searchingMore by mutableStateOf(true)
    var offers by mutableStateOf<List<StreamOffer>>(emptyList())
    var error by mutableStateOf<String?>(null)
    var preparing by mutableStateOf(false)

    init {
        // Warm subtitle add-ons in parallel while the user browses streams so Play starts instantly.
        repo.prefetchSubtitles(type, videoId)
        viewModelScope.launch {
            runCatching {
                repo.streamsFlow(type, videoId).collect { batch ->
                    offers = batch
                    if (batch.isNotEmpty()) loading = false
                }
            }.onFailure {
                if (offers.isEmpty()) error = it.message
            }
            loading = false
            searchingMore = false
        }
    }

    fun play(offer: StreamOffer, onReady: (PlaybackRequest) -> Unit, onMessage: (String) -> Unit) {
        val direct = offer.source.directUrl
        if (direct == null) {
            onMessage(explain(offer))
            return
        }
        viewModelScope.launch {
            preparing = true
            val fallbacks = offers.mapNotNull { candidate ->
                candidate.source.directUrl?.let { url -> app.lumina.tv.data.DirectSource(url, candidate.source.headers) }
            }.filter { it.url != direct }
            val request = runCatching {
                repo.playbackFrom(
                    offer = offer,
                    type = type,
                    metaId = metaId,
                    name = name,
                    poster = poster,
                    background = background,
                    videoId = videoId,
                    videoTitle = videoTitle,
                    season = season,
                    episode = episode,
                    resumeMs = resumeMs,
                    upcoming = upcoming,
                    fallbacks = fallbacks,
                )
            }
            preparing = false
            request.onSuccess {
                repo.armedPlayback = it
                onReady(it)
            }.onFailure { onMessage(it.message ?: "Couldn't start playback.") }
        }
    }

    fun lastPlayed(offer: StreamOffer): Boolean {
        val url = offer.source.directUrl ?: return false
        return repo.state.value.progress().any { it.videoId == videoId && it.lastUrl == url }
    }

    private fun explain(offer: StreamOffer): String = when {
        offer.source.externalUrl != null -> "This source opens outside Lumina."
        offer.source.ytId != null -> "This source is a YouTube link."
        offer.source.infoHash != null -> "This source only has a torrent hash. Lumina plays direct HTTP, HLS, and DASH links."
        else -> "This source has no direct link."
    }
}

@Composable
fun StreamsScreen(
    vm: StreamsViewModel,
    heading: String,
    subheading: String?,
    backdrop: String? = null,
    onBack: () -> Unit = {},
    onPlay: () -> Unit,
) {
    val firstFocus = remember { FocusRequester() }
    Box(Modifier.fillMaxSize()) {
        Backdrop(backdrop, Modifier.fillMaxSize())
        HeroScrim(Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Ink.copy(alpha = 0.55f)))
        Column(
            Modifier
                .fillMaxSize()
                .padding(horizontal = Overscan.Horizontal, vertical = Overscan.Vertical),
            verticalArrangement = Arrangement.spacedBy(Space.Xs),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.Md)) {
                Column(Modifier.weight(1f)) {
                    Text(heading, color = Mist, style = LuminaType.Headline, maxLines = 1, overflow = TextOverflow.Ellipsis, softWrap = false)
                    Text(
                        when {
                            vm.preparing -> "Opening…"
                            vm.searchingMore && vm.offers.isNotEmpty() -> "${vm.offers.size} sources ready  ·  checking more…"
                            !subheading.isNullOrBlank() -> subheading
                            else -> "Choose a source"
                        },
                        color = if (vm.preparing || (vm.searchingMore && vm.offers.isNotEmpty())) Amber else MistDim,
                        style = LuminaType.Body,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        softWrap = false,
                    )
                }
                if (vm.preparing || (vm.searchingMore && vm.offers.isNotEmpty())) Spinner(diameter = 32.dp)
            }
            vm.error?.let {
                Text(it, color = Danger, style = LuminaType.BodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            when {
                vm.loading -> Column(Modifier.padding(top = Space.Sm), verticalArrangement = Arrangement.spacedBy(Space.Xs)) {
                    val shimmer = rememberShimmerBrush()
                    repeat(4) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(SourceRowHeight)
                                .clip(RoundedCornerShape(Radius.Card))
                                .background(shimmer),
                        )
                    }
                }
                vm.offers.isEmpty() -> EmptyState(
                    title = "No sources found",
                    message = "Install an add-on that provides streams, then come back.",
                    actionLabel = "Go back",
                    onAction = onBack,
                )
                else -> {
                    var selectedAddon by remember { mutableStateOf<String?>(null) }
                    var selectedQuality by remember { mutableStateOf<String?>(null) }
                    var sortMode by remember { mutableStateOf(StreamSort.Smooth) }
                    var addonMenuOpen by remember { mutableStateOf(false) }
                    val addonMenuFocus = remember { FocusRequester() }
                    val addonCounts = remember(vm.offers) {
                        vm.offers.groupingBy { it.addonName }.eachCount().entries.toList()
                    }
                    val addonFiltered = remember(vm.offers, selectedAddon) {
                        val active = selectedAddon
                        if (active == null) vm.offers else vm.offers.filter { it.addonName == active }
                    }
                    val qualityCounts = remember(addonFiltered) {
                        QualityOptions.associateWith { q -> addonFiltered.count { matchesQuality(it, q) } }
                    }
                    val visibleOffers = remember(addonFiltered, selectedQuality, sortMode) {
                        val q = selectedQuality
                        val base = if (q == null) addonFiltered else addonFiltered.filter { matchesQuality(it, q) }
                        when (sortMode) {
                            StreamSort.Smooth -> base.sortedWith(
                                compareBy<StreamOffer> { if (it.source.directUrl == null) 1 else 0 }
                                    .thenByDescending { streamSmoothnessScore(it.source) }
                                    .thenByDescending { streamResolutionRank(it.source) }
                                    .thenByDescending { streamEstimatedBytes(it.source) },
                            )
                            StreamSort.Quality -> base.sortedWith(
                                compareBy<StreamOffer> { if (it.source.directUrl == null) 1 else 0 }
                                    .thenByDescending { streamResolutionRank(it.source) }
                                    .thenByDescending { streamEstimatedBytes(it.source) },
                            )
                            StreamSort.Light -> base.sortedWith(
                                compareBy<StreamOffer> { if (it.source.directUrl == null) 1 else 0 }
                                    .thenBy { val b = streamEstimatedBytes(it.source); if (b <= 0L) Long.MAX_VALUE else b }
                                    .thenByDescending { streamResolutionRank(it.source) },
                            )
                        }
                    }
                    var initialFocused by remember { mutableStateOf(false) }
                    LaunchedEffect(visibleOffers.isNotEmpty()) {
                        if (!initialFocused && visibleOffers.isNotEmpty()) {
                            if (firstFocus.requestFocusWhenReady()) initialFocused = true
                        }
                    }
                    LaunchedEffect(addonMenuOpen) {
                        if (addonMenuOpen) addonMenuFocus.requestFocusWhenReady(attempts = 6)
                    }
                    BackHandler(enabled = addonMenuOpen) { addonMenuOpen = false }
                    // Single compact filter row: Sort toggle + Add-on dropdown + Quality filter chips.
                    LazyRow(
                        modifier = Modifier.fillMaxWidth().padding(top = Space.Xxs, bottom = Space.Xxs),
                        horizontalArrangement = Arrangement.spacedBy(Space.Xs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        item(key = "sort-mode") {
                            LuminaChip(
                                label = "Sort: ${sortMode.label}",
                                selected = sortMode != StreamSort.Smooth,
                                onClick = {
                                    val all = StreamSort.entries
                                    sortMode = all[(sortMode.ordinal + 1) % all.size]
                                },
                            )
                        }
                        if (addonCounts.size > 1) {
                            item(key = "addon-dropdown") {
                                val activeLabel = selectedAddon?.let { name ->
                                    val c = addonCounts.firstOrNull { it.key == name }?.value ?: 0
                                    "$name ($c)  ▾"
                                } ?: "Add-on: All (${vm.offers.size})  ▾"
                                LuminaChip(
                                    label = activeLabel,
                                    selected = selectedAddon != null || addonMenuOpen,
                                    onClick = { addonMenuOpen = !addonMenuOpen },
                                )
                            }
                        }
                        item(key = "filter-divider") {
                            Box(
                                Modifier
                                    .padding(horizontal = 4.dp)
                                    .width(1.dp)
                                    .height(22.dp)
                                    .background(Hairline),
                            )
                        }
                        item(key = "quality-all") {
                            LuminaChip(
                                label = "All (${addonFiltered.size})",
                                selected = selectedQuality == null,
                                onClick = { selectedQuality = null },
                            )
                        }
                        val availableQualities = QualityOptions.filter { q -> (qualityCounts[q] ?: 0) > 0 || selectedQuality == q }
                        items(availableQualities, key = { "quality-$it" }) { quality ->
                            val count = qualityCounts[quality] ?: 0
                            LuminaChip(
                                label = "$quality ($count)",
                                selected = selectedQuality == quality,
                                onClick = { selectedQuality = quality },
                            )
                        }
                    }
                    if (addonMenuOpen && addonCounts.size > 1) {
                        val menuShape = remember { RoundedCornerShape(Radius.Card) }
                        Column(
                            Modifier
                                .width(320.dp)
                                .clip(menuShape)
                                .background(GlassPanel)
                                .border(1.dp, Hairline, menuShape)
                                .padding(Space.Xs),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            AddonMenuOption(
                                label = "All add-ons (${vm.offers.size})",
                                selected = selectedAddon == null,
                                onClick = {
                                    selectedAddon = null
                                    addonMenuOpen = false
                                },
                                modifier = Modifier.focusRequester(addonMenuFocus),
                            )
                            addonCounts.forEach { (addonName, count) ->
                                AddonMenuOption(
                                    label = "$addonName ($count)",
                                    selected = selectedAddon == addonName,
                                    onClick = {
                                        selectedAddon = addonName
                                        addonMenuOpen = false
                                    },
                                )
                            }
                        }
                    }
                    if (visibleOffers.isEmpty()) {
                        EmptyState(
                            title = "No matching sources",
                            message = "No ${selectedQuality ?: ""} streams found${selectedAddon?.let { " in $it" } ?: ""}.",
                            actionLabel = "Show all",
                            onAction = {
                                selectedAddon = null
                                selectedQuality = null
                            },
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(Space.Xs),
                            contentPadding = PaddingValues(top = Space.Xs, bottom = Space.Lg),
                        ) {
                            itemsIndexed(visibleOffers, key = { index, offer ->
                                "${offer.addonName}-$index-${offer.source.directUrl ?: offer.source.externalUrl ?: offer.source.infoHash ?: offer.source.ytId}"
                            }) { index, offer ->
                                val source = offer.source
                                val (label, facts, detail) = remember(offer) {
                                    val headingLabel = streamHeading(offer.addonName, source.name)
                                    val parsedFacts = streamPropertyLabels(
                                        name = source.name,
                                        title = source.title,
                                        description = source.description,
                                        filename = source.filename,
                                        videoSizeBytes = source.videoSizeBytes,
                                        addonName = offer.addonName,
                                    )
                                    val parsedDetail = streamReleaseName(source.title, source.description, source.filename)
                                        ?.takeIf { it.isNotBlank() && !it.equals(headingLabel, ignoreCase = true) }
                                    Triple(headingLabel, parsedFacts, parsedDetail)
                                }
                                val played = remember(offer) { vm.lastPlayed(offer) }
                                SourceRow(
                                    label = label,
                                    facts = facts,
                                    detail = detail,
                                    best = index == 0 && sortMode == StreamSort.Smooth && source.directUrl != null,
                                    lastPlayed = played,
                                    playable = source.directUrl != null,
                                    onClick = { if (!vm.preparing) vm.play(offer, { onPlay() }, { vm.error = it }) },
                                    modifier = if (index == 0) Modifier.focusRequester(firstFocus) else Modifier,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddonMenuOption(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val shape = remember { RoundedCornerShape(Radius.Button) }
    val fill by animateColorAsState(
        when {
            focused -> FocusFill
            selected -> AmberSoft
            else -> Color.Transparent
        },
        tween(Motion.Fast),
        label = "addon-menu-opt",
    )
    val ink = when {
        focused -> OnFocusFill
        selected -> Amber
        else -> Mist
    }
    Row(
        modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(shape)
            .background(fill)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = Space.Sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            color = ink,
            style = LuminaType.BodySmall.copy(fontWeight = if (selected || focused) FontWeight.SemiBold else FontWeight.Medium),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private enum class StreamSort(val label: String) {
    Smooth("Smooth"),
    Quality("Quality"),
    Light("Light"),
}

private val SourceRowHeight = 62.dp
private val QualityOptions = listOf("4K", "1080p", "720p")
private val FourKRegex = Regex("""\b(4k|2160p|uhd)\b""", RegexOption.IGNORE_CASE)
private val FullHdRegex = Regex("""\b(1080p|1080i|fhd)\b""", RegexOption.IGNORE_CASE)
private val HdRegex = Regex("""\b720p\b""", RegexOption.IGNORE_CASE)

private fun matchesQuality(offer: StreamOffer, quality: String): Boolean {
    val text = listOfNotNull(offer.source.name, offer.source.title, offer.source.description, offer.source.filename).joinToString(" ")
    return when (quality) {
        "4K" -> FourKRegex.containsMatchIn(text)
        "1080p" -> FullHdRegex.containsMatchIn(text)
        "720p" -> HdRegex.containsMatchIn(text)
        else -> true
    }
}
private val SizePattern = Regex("""^\d+(\.\d+)?\s?(TB|GB|MB)$""", RegexOption.IGNORE_CASE)
private val QualityPattern = Regex("""^(4K|\d{3,4}p|CAM.*|TS|HDTS)$""", RegexOption.IGNORE_CASE)
private val PremiumTags = setOf("DV", "HDR10+", "HDR10", "HDR", "Atmos", "TrueHD", "REMUX")

/** One source: where it comes from on the left, what it is (quality, size, codec) as badges on the right. */
@Composable
private fun SourceRow(
    label: String,
    facts: List<String>,
    detail: String?,
    best: Boolean = false,
    lastPlayed: Boolean,
    playable: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val shape = RoundedCornerShape(Radius.Card)
    val container by animateColorAsState(
        if (focused) InkCardFocused else InkRaised.copy(alpha = 0.88f),
        tween(Motion.Fast),
        label = "source-container",
    )
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = SourceRowHeight)
            .luminaFocus(focused, Radius.Card, FocusStyle.RowScale)
            .clip(shape)
            .background(container)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = Space.Md, vertical = Space.Sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.Md),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.Xxs)) {
            Text(
                label,
                color = if (!playable) MistDim else if (focused) Color.White else Mist,
                style = LuminaType.Subtitle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                softWrap = false,
            )
            if (!detail.isNullOrBlank()) {
                Text(
                    detail,
                    color = MistDim,
                    style = LuminaType.Caption,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    softWrap = false,
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Space.Xs), verticalAlignment = Alignment.CenterVertically) {
            if (best && !lastPlayed) Badge("Best", BadgeKind.Success)
            if (lastPlayed) Badge("Last played", BadgeKind.Success)
            if (!playable) Badge("No direct link", BadgeKind.Warning)
            facts.take(6).forEach { fact ->
                val kind = when {
                    QualityPattern.matches(fact) -> if (fact.equals("4K", true) || fact.startsWith("1080")) BadgeKind.Quality else BadgeKind.QualityLow
                    fact in PremiumTags -> BadgeKind.QualityLow
                    SizePattern.matches(fact) -> BadgeKind.Size
                    else -> BadgeKind.Tag
                }
                Badge(fact, kind)
            }
        }
    }
}

private enum class BadgeKind { Quality, QualityLow, Size, Tag, Success, Warning }

@Composable
private fun Badge(text: String, kind: BadgeKind) {
    val shape = RoundedCornerShape(6.dp)
    val (fill, ink) = when (kind) {
        BadgeKind.Quality -> Amber to OnAmber
        BadgeKind.QualityLow -> Amber.copy(alpha = 0.30f) to Amber
        BadgeKind.Size -> Color.White.copy(alpha = 0.16f) to Mist
        BadgeKind.Tag -> Color.Transparent to Mist
        BadgeKind.Success -> Success.copy(alpha = 0.22f) to Success
        BadgeKind.Warning -> Danger.copy(alpha = 0.20f) to Danger
    }
    Text(
        text,
        color = ink,
        style = LuminaType.Caption.copy(fontWeight = if (kind == BadgeKind.Quality) FontWeight.Bold else FontWeight.Medium),
        maxLines = 1,
        softWrap = false,
        modifier = Modifier
            .background(fill, shape)
            .then(if (kind == BadgeKind.Tag) Modifier.border(1.dp, Hairline, shape) else Modifier)
            .padding(horizontal = Space.Xs, vertical = 3.dp),
    )
}
