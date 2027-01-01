package app.lumina.tv.ui.details
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.Text
import app.lumina.tv.data.DeviceProfileProbe
import app.lumina.tv.data.Episode
import app.lumina.tv.data.LuminaRepository
import app.lumina.tv.data.StreamOffer
import app.lumina.tv.data.streamDeviceScore
import app.lumina.tv.data.streamEstimatedBytes
import app.lumina.tv.data.streamResolutionRank
import app.lumina.tv.data.ProgressEntry
import app.lumina.tv.data.Title
import app.lumina.tv.data.defaultEpisode
import app.lumina.tv.data.orderedEpisodes
import app.lumina.tv.data.upcomingAfter
import app.lumina.tv.ui.LocalRepo
import app.lumina.tv.ui.Route
import app.lumina.tv.ui.components.Backdrop
import app.lumina.tv.ui.components.EmptyState
import app.lumina.tv.ui.components.HeroScrim
import app.lumina.tv.ui.components.LoadingState
import app.lumina.tv.ui.components.LuminaButton
import app.lumina.tv.ui.components.LuminaChip
import app.lumina.tv.ui.components.MetaChips
import app.lumina.tv.ui.components.PosterCard
import app.lumina.tv.ui.components.PosterImage
import app.lumina.tv.ui.components.ProgressBar
import app.lumina.tv.ui.components.SectionTitle
import app.lumina.tv.ui.components.Spinner
import app.lumina.tv.ui.components.rememberShimmerBrush
import app.lumina.tv.ui.releaseLabel
import app.lumina.tv.ui.requestFocusWhenReady
import app.lumina.tv.ui.theme.Amber
import app.lumina.tv.ui.theme.Dims
import app.lumina.tv.ui.theme.FocusStyle
import app.lumina.tv.ui.theme.GlassPanel
import app.lumina.tv.ui.theme.Hairline
import app.lumina.tv.ui.theme.Ink
import app.lumina.tv.ui.theme.InkCard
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
import app.lumina.tv.ui.theme.luminaFocus
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class DetailsViewModel(
    private val repo: LuminaRepository,
    private val type: String,
    private val id: String,
) : ViewModel() {
    private val seeded: Title? = repo.peekTitle(type, id)
    var title by mutableStateOf<Title?>(seeded)
    var loading by mutableStateOf(seeded == null)
    var metaLoading by mutableStateOf(true)
    var error by mutableStateOf<String?>(null)
    var saved by mutableStateOf(false)
    var liked by mutableStateOf(false)
    var disliked by mutableStateOf(false)
    var progress by mutableStateOf<ProgressEntry?>(null)
    var progressEntries by mutableStateOf<List<ProgressEntry>>(emptyList())
    var watchedTitle by mutableStateOf(false)
    var season by mutableIntStateOf(1)
    var busy by mutableStateOf(false)
    var message by mutableStateOf<String?>(null)
    var related by mutableStateOf<List<Title>>(emptyList())

    init {
        applyLibrary(repo.state.value, pickSeason = true)
        viewModelScope.launch {
            repo.state.collect { applyLibrary(it, pickSeason = false) }
        }
        viewModelScope.launch {
            val loaded = runCatching { repo.meta(type, id) }.getOrNull()
            if (loaded != null) {
                title = loaded
                applyLibrary(repo.state.value, pickSeason = true)
            } else if (title == null) {
                error = "Couldn't load this title."
            }
            loading = false
            metaLoading = false
            val resolved = title ?: return@launch
            launch {
                related = runCatching { repo.similar(resolved) }.getOrDefault(emptyList())
            }
            launch {
                if (resolved.contentRating.isNullOrBlank()) {
                    val cert = runCatching {
                        repo.certificateFor(resolved.type, resolved.name, resolved.year ?: resolved.released, resolved.id)
                    }.getOrNull()
                    if (!cert.isNullOrBlank() && title?.id == resolved.id) {
                        title = title?.copy(contentRating = cert)
                    }
                }
            }
        }
    }

    fun toggleSaved() {
        val current = title ?: return
        viewModelScope.launch { repo.toggleWatch(current) }
    }

    fun toggleLike() {
        val current = title ?: return
        viewModelScope.launch { repo.toggleLike(current) }
    }

    fun toggleDislike() {
        val current = title ?: return
        viewModelScope.launch { repo.toggleDislike(current) }
    }

    fun markWatched() {
        val current = title ?: return
        viewModelScope.launch { repo.markWatched(current) }
    }

    fun progressFor(videoId: String): ProgressEntry? = progressEntries.firstOrNull { it.videoId == videoId }

    private fun applyLibrary(state: app.lumina.tv.data.AppState, pickSeason: Boolean) {
        saved = state.watchlist().any { it.metaId == id && it.type == type && it.listName.equals("Watchlist", true) }
        val feedbackKey = app.lumina.tv.data.RecommendationEngine.itemKey(type, id)
        liked = feedbackKey in state.liked()
        disliked = feedbackKey in state.disliked()
        progressEntries = state.progress().filter { it.metaId == id }
        progress = progressEntries.maxByOrNull { it.updatedAt }
        watchedTitle = progressEntries.any { it.watched }
        if (pickSeason) {
            val ordered = title?.orderedEpisodes().orEmpty()
            // Open on the season being watched, so Play and the episode list agree.
            val resumeSeason = title?.defaultEpisode(progress?.videoId)?.season
                ?.takeIf { wanted -> ordered.any { it.season == wanted } }
            season = resumeSeason
                ?: ordered.firstOrNull { (it.season ?: 1) > 0 }?.season
                ?: ordered.firstOrNull()?.season
                ?: 1
        }
    }

    fun playTarget(): Episode? = title?.defaultEpisode(progress?.videoId)

    fun streamsRoute(episode: Episode?, resumeMs: Long): Route.Streams? {
        val current = title ?: return null
        val effectiveEpisode = if (current.type.equals("movie", ignoreCase = true)) null else episode
        val videoId = effectiveEpisode?.id ?: current.id
        val upcoming = if (effectiveEpisode != null) current.upcomingAfter(videoId) else emptyList()
        return Route.Streams(
            type = current.type,
            metaId = current.id,
            videoId = videoId,
            title = current.name,
            videoTitle = effectiveEpisode?.title,
            poster = current.poster,
            background = current.background,
            season = effectiveEpisode?.season,
            episode = effectiveEpisode?.episode,
            resumeMs = resumeMs,
            upcoming = upcoming,
        )
    }

    suspend fun openPlayerOrStreams(
        context: android.content.Context,
        episode: Episode?,
        resumeMs: Long,
        nav: (Route) -> Unit,
        replace: Boolean,
    ) {
        val current = title ?: return
        val route = streamsRoute(episode, resumeMs) ?: return
        val effectiveEpisode = if (current.type.equals("movie", ignoreCase = true)) null else episode
        val videoId = route.videoId
        val upcoming = route.upcoming
        // Autoplay is off by default: open Sources immediately so streams appear live.
        val settings = repo.state.value.settings()
        if (!settings.autoplayFirstStream) {
            nav(route)
            return
        }
        busy = true
        message = null
        repo.prefetchSubtitles(current.type, videoId)
        val device = DeviceProfileProbe.inspect(context)
        val preferredSubLang = if (settings.openSubtitles) settings.subtitleLang else ""
        val cleanSdh = settings.cleanSdh
        val earlyExitScore = if (preferredSubLang.isNotBlank()) 112 else 95
        var latestOffers: List<StreamOffer> = emptyList()
        try {
            // Movie add-ons often take 3-6s to return results; wait up to 8s for the first playable batch,
            // then at most 1.1s for additional add-ons (even if another add-on is hung), or exit immediately
            // if a top-tier stream arrives sooner.
            withTimeoutOrNull(8_000) {
                kotlinx.coroutines.coroutineScope {
                    var settleJob: kotlinx.coroutines.Job? = null
                    var collectJob: kotlinx.coroutines.Job? = null
                    collectJob = launch {
                        repo.streamsFlow(current.type, videoId).collect { batch ->
                            val direct = batch.filter { it.source.directUrl != null }
                            if (direct.isNotEmpty()) {
                                latestOffers = direct
                                val topScore = direct.maxOfOrNull {
                                    streamDeviceScore(it.source, device, preferredSubLang, cleanSdh)
                                } ?: -10_000
                                if (topScore >= earlyExitScore) {
                                    settleJob?.cancel()
                                    collectJob?.cancel()
                                    return@collect
                                }
                                if (settleJob == null) {
                                    settleJob = this@coroutineScope.launch {
                                        kotlinx.coroutines.delay(1_100L)
                                        collectJob?.cancel()
                                    }
                                }
                            }
                        }
                    }
                    try {
                        collectJob.join()
                    } finally {
                        settleJob?.cancel()
                    }
                }
            }
        } catch (err: Exception) {
            if (err is kotlinx.coroutines.CancellationException) throw err
            if (latestOffers.isEmpty()) {
                busy = false
                message = err.message
                return
            }
        }
        val playable = latestOffers
            .filter { it.source.directUrl != null }
            .sortedWith(
                compareByDescending<StreamOffer> { streamDeviceScore(it.source, device, preferredSubLang, cleanSdh) }
                    .thenByDescending { streamResolutionRank(it.source) }
                    .thenByDescending { streamEstimatedBytes(it.source) },
            )
        if (playable.isNotEmpty()) {
            val chosen = playable.first()
            val request = runCatching {
                repo.playbackFrom(
                    offer = chosen,
                    type = current.type,
                    metaId = current.id,
                    name = current.name,
                    poster = current.poster,
                    background = current.background,
                    videoId = videoId,
                    videoTitle = effectiveEpisode?.title,
                    season = effectiveEpisode?.season,
                    episode = effectiveEpisode?.episode,
                    resumeMs = resumeMs,
                    upcoming = upcoming,
                    fallbacks = playable.drop(1).mapNotNull { candidate ->
                        candidate.source.directUrl?.let { app.lumina.tv.data.DirectSource(it, candidate.source.headers) }
                    },
                    contentRating = current.contentRating,
                    year = current.year ?: current.released,
                    autoSelected = true,
                )
            }.getOrNull()
            busy = false
            if (request != null) {
                repo.armedPlayback = request
                nav(Route.Player)
            } else {
                nav(route)
            }
        } else {
            busy = false
            nav(route)
        }
    }
}

private val HeroHeight = 276.dp

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DetailsScreen(
    vm: DetailsViewModel,
    onBack: () -> Unit = {},
    onPlay: (Route) -> Unit,
) {
    val title = vm.title
    val repo = LocalRepo.current
    val appState by repo.state.collectAsState()
    val autoplayEnabled = appState.settings().autoplayFirstStream
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val playFocus = remember { FocusRequester() }
    if (vm.loading) {
        LoadingState("Loading…")
        return
    }
    if (title == null) {
        EmptyState(
            title = "Couldn't load this title",
            message = vm.error,
            actionLabel = "Go back",
            onAction = onBack,
        )
        return
    }
    val episodes = title.orderedEpisodes()
    val seasons = episodes.mapNotNull { it.season }.filter { it > 0 }.distinct().sorted()
    val shown = if (seasons.isEmpty()) episodes else episodes.filter { it.season == vm.season }
    val firstEpisodeId = shown.firstOrNull()?.id
    val resumeEpisodeId = vm.playTarget()?.id
    // Kept across a trip to Streams or the player, so the list still points at the episode that was playing.
    var selectedId by rememberSaveable(title.id, vm.season) {
        mutableStateOf(resumeEpisodeId?.takeIf { id -> shown.any { it.id == id } } ?: firstEpisodeId)
    }
    var focusedEpisode by rememberSaveable(title.id) { mutableStateOf<String?>(null) }
    val episodeRequesters = remember(title.id) { mutableMapOf<String, FocusRequester>() }
    val target = if (title.type == "series" && shown.isNotEmpty()) {
        shown.firstOrNull { it.id == selectedId } ?: shown.first()
    } else {
        vm.playTarget()
    }
    val targetSeason = target?.season
    val targetEpisode = target?.episode
    val resume = vm.progress?.takeIf { it.videoId == (target?.id ?: title.id) && it.stillWatching }
    val listState = rememberLazyListState()
    // Open on Play with the full hero scrolled to top, or return to the focused episode.
    LaunchedEffect(title.id) {
        val wanted = focusedEpisode?.let { id -> episodeRequesters[id] }
        if (wanted != null && wanted.requestFocusWhenReady(attempts = 8)) return@LaunchedEffect
        listState.scrollToItem(0)
        playFocus.requestFocusWhenReady()
    }
    val resumeLeftLabel = resume?.let { entry ->
        val leftMs = (entry.durationMs - entry.positionMs).coerceAtLeast(0L)
        if (leftMs > 0L) {
            val mins = (leftMs / 60_000L).coerceAtLeast(1L)
            if (mins >= 60L) "${mins / 60L}h ${mins % 60L}m left" else "${mins}m left"
        } else null
    }
    val playLabel = when {
        vm.busy -> "Finding stream…"
        resume != null && targetSeason != null ->
            listOfNotNull("Resume S$targetSeason E$targetEpisode", resumeLeftLabel).joinToString(" · ")
        resume != null ->
            listOfNotNull("Resume", resumeLeftLabel).joinToString(" · ")
        targetSeason != null && title.type == "series" -> "Play S$targetSeason E$targetEpisode"
        else -> "Play"
    }
    var pendingSeason by remember(title.id) { mutableIntStateOf(vm.season) }
    LaunchedEffect(vm.season) { pendingSeason = vm.season }
    LaunchedEffect(pendingSeason) {
        if (pendingSeason != vm.season) {
            kotlinx.coroutines.delay(150L)
            vm.season = pendingSeason
        }
    }
    val watchLabel = if (vm.saved) "In watchlist" else "Add to watchlist"
    val watchedLabel = if (vm.watchedTitle) "Watched" else "Mark watched"
    // Keep focused rows comfortably in view without pinning the hero Play button to y=0.
    val pinList = remember {
        object : BringIntoViewSpec {
            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
                if (containerSize <= 0f) return 0f
                val topEdge = containerSize * 0.12f
                val bottomEdge = containerSize * 0.86f
                val end = offset + size
                return when {
                    offset >= topEdge && end <= bottomEdge -> 0f
                    offset < topEdge -> offset - topEdge
                    else -> end - bottomEdge
                }
            }
        }
    }
    Box(Modifier.fillMaxSize().background(Ink)) {
        Backdrop(title.background ?: title.poster, Modifier.fillMaxSize())
        HeroScrim(Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Ink.copy(alpha = 0.30f)))
        CompositionLocalProvider(LocalBringIntoViewSpec provides pinList) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = Overscan.Horizontal,
                    end = Overscan.Horizontal,
                    top = Overscan.Vertical,
                    bottom = Overscan.Vertical,
                ),
                verticalArrangement = Arrangement.spacedBy(Space.Sm),
            ) {
                item(key = "hero") {
                    Column(
                        Modifier.fillMaxWidth().heightIn(min = HeroHeight),
                        verticalArrangement = Arrangement.Bottom,
                    ) {
                        if (!title.logo.isNullOrBlank()) {
                            val logoRequest = remember(title.logo) {
                                ImageRequest.Builder(context)
                                    .data(title.logo)
                                    .size(600, 140)
                                    .precision(Precision.INEXACT)
                                    .crossfade(120)
                                    .build()
                            }
                            AsyncImage(
                                model = logoRequest,
                                contentDescription = title.name,
                                contentScale = ContentScale.Fit,
                                alignment = Alignment.CenterStart,
                                modifier = Modifier.height(64.dp).widthIn(max = 380.dp),
                            )
                        } else {
                            Text(
                                title.name,
                                color = Mist,
                                style = LuminaType.Display,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth(0.7f),
                            )
                        }
                        MetaChips(title, Modifier.padding(top = Space.Xs))
                        if (!title.description.isNullOrBlank()) {
                            Text(
                                title.description,
                                color = Mist,
                                style = LuminaType.BodySmall,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth(0.62f).padding(top = Space.Xs),
                            )
                        } else if (vm.metaLoading) {
                            val shimmer = rememberShimmerBrush()
                            Column(
                                Modifier.fillMaxWidth(0.56f).padding(top = Space.Xs),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Box(Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(4.dp)).background(shimmer))
                                Box(Modifier.fillMaxWidth(0.75f).height(12.dp).clip(RoundedCornerShape(4.dp)).background(shimmer))
                            }
                        }
                        if (title.director.isNotEmpty()) {
                            Text(
                                "Director   ${title.director.joinToString(", ")}",
                                color = MistDim,
                                style = LuminaType.BodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth(0.6f).padding(top = Space.Xs),
                            )
                        }
                        if (!title.awards.isNullOrBlank()) {
                            Text(
                                title.awards,
                                color = Amber,
                                style = LuminaType.BodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth(0.6f).padding(top = Space.Xxs),
                            )
                        }
                        val revealHero: (Boolean) -> Unit = { isFocused ->
                            if (isFocused) {
                                focusedEpisode = null
                                scope.launch { listState.animateScrollToItem(0) }
                            }
                        }
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(top = Space.Md, bottom = Space.Xs),
                            horizontalArrangement = Arrangement.spacedBy(Space.Sm),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            LuminaButton(
                                playLabel,
                                primary = true,
                                icon = "play",
                                modifier = Modifier.focusRequester(playFocus),
                                onFocused = revealHero,
                                onClick = {
                                    if (!vm.busy) {
                                        scope.launch {
                                            vm.openPlayerOrStreams(context, target, resume?.positionMs ?: 0L, onPlay, replace = false)
                                        }
                                    }
                                },
                            )
                            if (resume != null) {
                                LuminaButton(
                                    "Restart",
                                    onFocused = revealHero,
                                    onClick = {
                                        if (!vm.busy) {
                                            scope.launch {
                                                vm.openPlayerOrStreams(context, target, 0L, onPlay, replace = false)
                                            }
                                        }
                                    },
                                )
                            }
                            if (autoplayEnabled) {
                                LuminaButton(
                                    "Sources",
                                    icon = "list",
                                    onFocused = revealHero,
                                    onClick = {
                                        if (!vm.busy) {
                                            vm.streamsRoute(target, resume?.positionMs ?: 0L)?.let(onPlay)
                                        }
                                    },
                                )
                            }
                            LuminaButton(watchLabel, icon = "bookmark", accent = vm.saved, onFocused = revealHero, onClick = vm::toggleSaved)
                            LuminaButton(watchedLabel, icon = "check", accent = vm.watchedTitle, onFocused = revealHero, onClick = vm::markWatched)
                            LuminaChip(if (vm.liked) "Liked" else "Like", selected = vm.liked, onFocused = revealHero, onClick = vm::toggleLike)
                            LuminaChip(if (vm.disliked) "Hidden" else "Not for me", selected = vm.disliked, onFocused = revealHero, onClick = vm::toggleDislike)
                        }
                        val note = vm.message
                        if (!note.isNullOrBlank()) {
                            Text(note, color = Amber, style = LuminaType.BodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                if (seasons.size > 1) {
                    item(key = "seasons") {
                        LazyRow(
                            modifier = Modifier.offset(x = -Space.Xs),
                            horizontalArrangement = Arrangement.spacedBy(Space.Xs),
                            contentPadding = PaddingValues(horizontal = Space.Xs, vertical = Space.Xs),
                        ) {
                            items(seasons) { item ->
                                LuminaChip(
                                    if (item == 0) "Specials" else "Season $item",
                                    selected = pendingSeason == item,
                                    modifier = Modifier.onPreviewKeyEvent { event ->
                                        if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionDown && pendingSeason != vm.season) {
                                            vm.season = pendingSeason
                                        }
                                        false
                                    },
                                    onClick = {
                                        pendingSeason = item
                                        vm.season = item
                                    },
                                    onFocused = { focused ->
                                        if (focused) pendingSeason = item
                                    },
                                )
                            }
                        }
                    }
                }
                if (shown.isNotEmpty()) {
                    item(key = "episodes-title") {
                        SectionTitle("Episodes", Modifier.padding(top = Space.Xs))
                    }
                }
                items(shown, key = { it.id }) { episode ->
                    val entry = vm.progressFor(episode.id)
                    val hasProgress = entry != null && entry.positionMs > 0L && entry.durationMs > 0L
                    val code = when {
                        episode.season != null && episode.episode != null -> "S${episode.season} E${episode.episode}"
                        episode.episode != null -> "E${episode.episode}"
                        episode.season != null -> "S${episode.season}"
                        else -> null
                    }
                    val episodeTitle = episode.title?.takeIf { it.isNotBlank() }
                        ?: episode.episode?.let { "Episode $it" }
                        ?: "Episode"
                    val aired = releaseLabel(episode.released)
                    val heading = listOfNotNull(code, aired).joinToString("   ·   ").ifBlank { null }
                    val watchedLine = if (hasProgress && entry != null) episodeProgressLabel(entry) else null
                    EpisodeRow(
                        code = heading,
                        title = episodeTitle,
                        status = watchedLine,
                        detail = episode.overview?.takeIf { it.isNotBlank() },
                        image = episode.thumbnail ?: title.poster,
                        progress = entry?.resumeFraction?.takeIf { hasProgress },
                        selected = episode.id == selectedId,
                        modifier = Modifier.focusRequester(episodeRequesters.getOrPut(episode.id) { FocusRequester() }),
                        onFocused = {
                            if (it) {
                                selectedId = episode.id
                                focusedEpisode = episode.id
                            }
                        },
                        onClick = {
                            selectedId = episode.id
                            val resumeMs = entry?.takeIf { it.stillWatching }?.positionMs ?: 0L
                            scope.launch { vm.openPlayerOrStreams(context, episode, resumeMs, onPlay, replace = false) }
                        },
                    )
                }
                if (vm.related.isNotEmpty()) {
                    item(key = "related") {
                        Column {
                            SectionTitle("More like this", Modifier.padding(top = Space.Md))
                            LazyRow(
                                modifier = Modifier.offset(x = -Space.Xs),
                                horizontalArrangement = Arrangement.spacedBy(Space.Md),
                                contentPadding = PaddingValues(horizontal = Space.Xs, vertical = Space.Sm),
                            ) {
                                items(vm.related, key = { it.id }) { related ->
                                    PosterCard(
                                        name = related.name,
                                        poster = related.poster,
                                        caption = related.year,
                                        width = Dims.PosterWidth,
                                        onClick = { onPlay(Route.Details(related.type, related.id)) },
                                    )
                                }
                            }
                        }
                    }
                }
                if (title.cast.isNotEmpty()) {
                    item(key = "cast") {
                        Column {
                            SectionTitle("Cast", Modifier.padding(top = Space.Md))
                            LazyRow(
                                modifier = Modifier.offset(x = -Space.Xs),
                                horizontalArrangement = Arrangement.spacedBy(Space.Md),
                                contentPadding = PaddingValues(horizontal = Space.Xs, vertical = Space.Sm),
                            ) {
                                items(title.cast.take(12)) { person ->
                                    PersonChip(person, onClick = {
                                        repo.pendingSearch.value = person
                                        onPlay(Route.Search)
                                    })
                                }
                            }
                        }
                    }
                }
            }
        }
        if (vm.busy) {
            val pillShape = remember { RoundedCornerShape(Radius.Panel) }
            Row(
                Modifier
                    .align(Alignment.Center)
                    .clip(pillShape)
                    .background(GlassPanel)
                    .border(1.dp, Hairline, pillShape)
                    .padding(horizontal = Space.Lg, vertical = Space.Md),
                horizontalArrangement = Arrangement.spacedBy(Space.Sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Spinner(diameter = 26.dp)
                Text("Finding best stream…", color = Mist, style = LuminaType.Subtitle)
            }
        }
    }
}

@Composable
private fun EpisodeRow(
    code: String?,
    title: String,
    detail: String?,
    status: String? = null,
    image: String?,
    progress: Float?,
    selected: Boolean,
    onClick: () -> Unit,
    onFocused: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    LaunchedEffect(focused) { onFocused(focused) }
    val shape = RoundedCornerShape(Radius.Card)
    val container by animateColorAsState(
        when {
            focused -> InkCardFocused
            selected -> InkCard
            else -> InkRaised.copy(alpha = 0.78f)
        },
        tween(Motion.Fast),
        label = "episode-container",
    )
    Row(
        modifier
            .fillMaxWidth()
            .semantics { contentDescription = listOfNotNull(code, title).joinToString(" ") }
            .luminaFocus(focused, Radius.Card, FocusStyle.RowScale)
            .clip(shape)
            .background(container)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(Space.Xs),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(Space.Md),
    ) {
        Box(
            Modifier
                .width(Dims.EpisodeThumb)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(Radius.Image)),
        ) {
            PosterImage(
                url = image,
                label = title,
                modifier = Modifier.fillMaxSize(),
                decodeWidth = 420,
                decodeHeight = 236,
            )
            if (progress != null && progress > 0f) {
                ProgressBar(progress, Modifier.align(Alignment.BottomStart), height = 4.dp)
            }
        }
        Column(
            Modifier.weight(1f).padding(vertical = Space.Xxs),
            verticalArrangement = Arrangement.spacedBy(Space.Xxs),
        ) {
            if (!code.isNullOrBlank()) {
                Text(code, color = Amber, style = LuminaType.Caption, maxLines = 1)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.Xs)) {
                Text(
                    title,
                    color = if (focused) Color.White else Mist,
                    style = LuminaType.Subtitle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (selected && !focused) {
                    Text(
                        "UP NEXT",
                        color = OnAmber,
                        style = LuminaType.Caption,
                        modifier = Modifier.background(Amber, RoundedCornerShape(4.dp)).padding(horizontal = 6.dp, vertical = 1.dp),
                    )
                }
            }
            if (!status.isNullOrBlank()) {
                Text(status, color = MistDim, style = LuminaType.Caption, maxLines = 1, overflow = TextOverflow.Ellipsis, softWrap = false)
            }
            if (!detail.isNullOrBlank()) {
                Text(
                    detail,
                    color = MistDim,
                    style = LuminaType.BodySmall,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}



private fun episodeProgressLabel(entry: ProgressEntry): String {
    val percent = (entry.resumeFraction * 100f).roundToInt().coerceIn(0, 100)
    val status = if (entry.watched) {
        "Watched"
    } else {
        val minutes = ((entry.durationMs - entry.positionMs).coerceAtLeast(0L) / 60_000L)
        "${minutes}m left"
    }
    return "$percent%   ·   $status"
}

@Composable
private fun PersonChip(name: String, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val initial = name.trim().firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "?"
    Column(
        Modifier
            .width(92.dp)
            .semantics { contentDescription = name }
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(68.dp)
                .luminaFocus(focused, Radius.Pill, FocusStyle.CardScale)
                .clip(CircleShape)
                .background(if (focused) Amber else InkCard),
            contentAlignment = Alignment.Center,
        ) {
            Text(initial, color = if (focused) OnAmber else Amber, style = LuminaType.Headline)
        }
        Text(
            name,
            color = if (focused) Color.White else Mist,
            style = LuminaType.Caption,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = Space.Xs),
        )
    }
}
