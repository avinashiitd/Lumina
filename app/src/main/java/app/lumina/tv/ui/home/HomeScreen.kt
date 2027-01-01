package app.lumina.tv.ui.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.Text
import app.lumina.tv.data.LuminaRepository
import app.lumina.tv.data.ProgressEntry
import app.lumina.tv.data.RecommendedShelf
import app.lumina.tv.data.Title
import app.lumina.tv.ui.LocalRepo
import app.lumina.tv.ui.RailWidth
import app.lumina.tv.ui.RegisterContentEntry
import app.lumina.tv.ui.components.Backdrop
import app.lumina.tv.ui.components.ContinueActionDialog
import app.lumina.tv.ui.components.ContinueCard
import app.lumina.tv.ui.components.EmptyState
import app.lumina.tv.ui.components.HeroScrim
import app.lumina.tv.ui.components.LuminaButton
import app.lumina.tv.ui.components.MetaChips
import app.lumina.tv.ui.components.PosterSkeletonRow
import app.lumina.tv.ui.components.PosterTile
import app.lumina.tv.ui.components.cardStyleFor
import app.lumina.tv.ui.components.SectionTitle
import app.lumina.tv.ui.requestFocusWhenReady
import app.lumina.tv.ui.tryRequestFocus
import app.lumina.tv.ui.theme.Amber
import app.lumina.tv.ui.theme.Dims
import app.lumina.tv.ui.theme.Ink
import app.lumina.tv.ui.theme.LuminaType
import app.lumina.tv.ui.theme.Mist
import app.lumina.tv.ui.theme.MistDim
import app.lumina.tv.ui.theme.Overscan
import app.lumina.tv.ui.theme.Space
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import coil.size.Precision
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Immutable
data class ShelfRow(
    val key: String,
    val title: String,
    val addonId: String,
    val type: String,
    val catalogId: String,
    val supportsSkip: Boolean,
    val items: List<Title>,
    val loading: Boolean,
    val loadingMore: Boolean,
    val error: String?,
)

class HomeViewModel(private val repo: LuminaRepository) : ViewModel() {
    var profileName by mutableStateOf("")
    var hero by mutableStateOf<Title?>(null)
    var heroEpisodeLabel by mutableStateOf<String?>(null)
    var continueWatching by mutableStateOf<List<ProgressEntry>>(emptyList())
    var recommendedShelves by mutableStateOf<List<RecommendedShelf>>(emptyList())
    var rows by mutableStateOf<List<ShelfRow>>(emptyList())
    var generation by mutableIntStateOf(0)
    private var boundProfile: String? = null
    private var lastRecSig: String? = null
    private var recJob: Job? = null
    private val loaded = mutableSetOf<String>()
    private val metaById = mutableMapOf<String, Title>()
    private val metaInFlight = mutableSetOf<String>()
    private val metaAttempted = mutableSetOf<String>()
    private var focusMetaJob: Job? = null

    init {
        viewModelScope.launch {
            repo.state.collect { state ->
                val id = state.activeProfileId
                if (id != boundProfile) {
                    boundProfile = id
                    hero = null
                    heroEpisodeLabel = null
                    loaded.clear()
                    rows = emptyList()
                    recommendedShelves = emptyList()
                    lastRecSig = null
                    generation++
                }
                profileName = state.profile()?.name.orEmpty()
                continueWatching = state.continueWatching()
                publishShelf(state)
                scheduleRecommendations(state)
            }
        }
    }

    private fun scheduleRecommendations(state: app.lumina.tv.data.AppState) {
        val sig = listOf(
            state.activeProfileId,
            state.progress().take(12).joinToString(",") { "${it.metaId}:${it.watched}:${it.resumeFraction > 0.2f}" },
            state.watchlist().take(12).joinToString(",") { it.metaId },
            state.liked().size,
            state.liked().hashCode(),
            state.disliked().size,
            state.disliked().hashCode(),
        ).joinToString("|")
        if (sig == lastRecSig) return
        lastRecSig = sig
        recJob?.cancel()
        recJob = viewModelScope.launch {
            delay(250L)
            val built = runCatching { repo.personalizedShelves() }.getOrDefault(emptyList())
            recommendedShelves = built
        }
    }

    fun focus(title: Title, watchLabel: String? = null) {
        heroEpisodeLabel = watchLabel
        val cached = metaById[title.id]
        val shown = if (cached != null) enrich(title, cached) else title
        hero = shown
        focusMetaJob?.cancel()
        if (cached != null || shown.id.isBlank() || !shown.needsDetail() || shown.id in metaAttempted) return
        val type = shown.type
        val id = shown.id
        // Debounce network metadata enrichment so holding D-pad across a row triggers zero HTTP storms.
        focusMetaJob = viewModelScope.launch {
            delay(MetaDebounceMs)
            if (!metaInFlight.add(id)) return@launch
            try {
                val loaded = repo.meta(type, id)
                metaAttempted.add(id)
                if (loaded != null) {
                    metaById[id] = loaded
                    if (hero?.id == id) hero = enrich(hero ?: title, loaded)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                metaAttempted.add(id)
            } finally {
                metaInFlight.remove(id)
            }
        }
    }

    fun reload() {
        loaded.clear()
        rows = rows.map { it.copy(items = emptyList(), loading = true, error = null) }
        generation++
    }

    fun ensure(key: String) {
        if (!loaded.add(key)) return
        val row = rows.find { it.key == key } ?: return
        viewModelScope.launch {
            try {
                val items = repo.catalog(row.addonId, row.type, row.catalogId, emptyMap())
                update(key) { it.copy(items = items, loading = false, error = null) }
                if (hero == null && items.isNotEmpty()) hero = items.first()
            } catch (error: Exception) {
                update(key) { it.copy(loading = false, error = error.message ?: "Couldn't load this row.") }
            }
        }
    }

    fun retry(key: String) {
        loaded.remove(key)
        update(key) { it.copy(items = emptyList(), loading = true, error = null) }
        ensure(key)
    }

    fun loadMore(key: String) {
        val row = rows.find { it.key == key } ?: return
        if (!row.supportsSkip || row.loadingMore) return
        update(key) { it.copy(loadingMore = true) }
        viewModelScope.launch {
            try {
                val more = repo.catalog(row.addonId, row.type, row.catalogId, mapOf("skip" to row.items.size.toString()))
                val fresh = more.filter { candidate -> row.items.none { it.id == candidate.id } }
                update(key) {
                    it.copy(
                        items = it.items + fresh,
                        loadingMore = false,
                        supportsSkip = fresh.isNotEmpty(),
                    )
                }
            } catch (_: Exception) {
                update(key) { it.copy(loadingMore = false, supportsSkip = false) }
            }
        }
    }

    private fun publishShelf(state: app.lumina.tv.data.AppState) {
        val allowAdult = state.settings().allowAdult
        val built = mutableListOf<ShelfRow>()
        state.addons().forEach { addon ->
            val manifest = runCatching { addon.manifest() }.getOrNull() ?: return@forEach
            if (!addon.enabled || (manifest.adult && !allowAdult)) return@forEach
            val defs = manifest.catalogs.associateBy { it.key }
            addon.catalogs.sortedBy { it.order }.forEach { pref ->
                if (pref.hidden) return@forEach
                val def = defs[pref.key] ?: return@forEach
                if (!def.shelfReady) return@forEach
                val key = manifest.id + "|" + def.key
                val existing = rows.find { it.key == key }
                val fresh = ShelfRow(
                    key = key,
                    title = catalogLabel(def.name, def.type),
                    addonId = manifest.id,
                    type = def.type,
                    catalogId = def.id,
                    supportsSkip = def.supports("skip"),
                    items = emptyList(),
                    loading = true,
                    loadingMore = false,
                    error = null,
                )
                built += existing?.copy(title = fresh.title, supportsSkip = fresh.supportsSkip) ?: fresh
            }
        }
        val counts = built.groupingBy { it.title }.eachCount()
        val labeled = built.map { row ->
            if ((counts[row.title] ?: 0) < 2) row
            else row.copy(title = "${row.title} · ${manifestName(state, row.addonId)}")
        }
        if (labeled.map { it.key to it.title } != rows.map { it.key to it.title }) rows = labeled
    }

    private fun manifestName(state: app.lumina.tv.data.AppState, addonId: String): String =
        state.addons().firstNotNullOfOrNull { addon ->
            runCatching { addon.manifest() }.getOrNull()?.takeIf { it.id == addonId }?.name
        } ?: "Addon"

    private fun update(key: String, block: (ShelfRow) -> ShelfRow) {
        rows = rows.map { if (it.key == key) block(it) else it }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    vm: HomeViewModel,
    onOpen: (Title) -> Unit,
    onOpenProgress: (ProgressEntry) -> Unit,
    onOpenAddons: () -> Unit = {},
) {
    val repo = LocalRepo.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val appState by repo.state.collectAsState()
    val cardStyle = cardStyleFor(appState.settings().posterScale)
    var menuEntry by remember { mutableStateOf<ProgressEntry?>(null) }
    val continueListState = rememberLazyListState()
    val rowStates = remember(vm.generation) { mutableMapOf<String, LazyListState>() }
    val prefetchedShelves = remember(vm.generation) { mutableSetOf<String>() }

    fun prefetchImage(url: String?, width: Int, height: Int) {
        if (url.isNullOrBlank()) return
        context.imageLoader.enqueue(
            ImageRequest.Builder(context)
                .data(url)
                .size(width, height)
                .precision(Precision.INEXACT)
                .build(),
        )
    }

    LaunchedEffect(vm.rows, cardStyle.key) {
        vm.rows.take(3).forEach { row ->
            if (row.items.isNotEmpty() && prefetchedShelves.add("${row.key}|${cardStyle.key}")) {
                row.items.take(8).forEach { title ->
                    val art = if (cardStyle.landscape) (title.background ?: title.poster) else title.poster
                    prefetchImage(art, cardStyle.decodeWidth, cardStyle.decodeHeight)
                }
            }
        }
    }

    // Where focus was when the viewer left, so returning from Details lands on the same poster.
    // Only read from effects and callbacks, so moving focus never recomposes the whole screen.
    var lastRow by rememberSaveable { mutableStateOf("") }
    var lastIndex by rememberSaveable { mutableIntStateOf(0) }
    val requesters = remember { mutableMapOf<String, FocusRequester>() }
    fun requesterFor(row: String, index: Int) = requesters.getOrPut("$row|$index") { FocusRequester() }

    fun defaultRow(): String? = when {
        vm.continueWatching.isNotEmpty() -> CONTINUE
        vm.recommendedShelves.any { it.items.isNotEmpty() } -> vm.recommendedShelves.first { it.items.isNotEmpty() }.key
        else -> vm.rows.firstOrNull { it.items.isNotEmpty() }?.key
    }
    fun entry(): Pair<String, Int>? {
        val savedValid = lastRow.isNotEmpty() && (
            (lastRow == CONTINUE && lastIndex < vm.continueWatching.size) ||
                vm.recommendedShelves.any { it.key == lastRow && lastIndex < it.items.size } ||
                vm.rows.any { it.key == lastRow && lastIndex < it.items.size }
            )
        if (savedValid) return lastRow to lastIndex
        return defaultRow()?.let { it to 0 }
    }
    var placed by remember { mutableStateOf(false) }
    val readyKey = defaultRow()
    LaunchedEffect(readyKey) {
        if (placed) return@LaunchedEffect
        val (row, index) = entry() ?: return@LaunchedEffect
        if (requesterFor(row, index).requestFocusWhenReady()) placed = true
    }
    RegisterContentEntry {
        val (row, index) = entry() ?: return@RegisterContentEntry false
        requesterFor(row, index).tryRequestFocus()
    }

    LaunchedEffect(vm.generation, vm.rows.map { it.key }) {
        vm.rows.forEach { vm.ensure(it.key) }
    }
    // Pin the focused poster just under its own title. The row above leaves; rows below stay visible.
    val titleLead = with(LocalDensity.current) { ShelfLead.toPx() }
    val pinShelf = remember(titleLead) {
        object : BringIntoViewSpec {
            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float =
                offset - titleLead
        }
    }
    val alongRow = remember {
        object : BringIntoViewSpec {
            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
                val end = offset + size
                return when {
                    offset >= 0f && end <= containerSize -> 0f
                    offset < 0f -> offset
                    else -> end - containerSize
                }
            }
        }
    }
    val columnState = rememberLazyListState()
    Box(Modifier.fillMaxSize().background(Ink)) {
        // Single full-screen cinema backdrop behind both hero copy and shelves—zero horizontal seam.
        HeroBackdropLayer(
            vm = vm,
            modifier = Modifier.fillMaxSize().bleedBehindRail(),
        )
        val empty = vm.rows.isEmpty() && vm.continueWatching.isEmpty()
        if (empty) {
            EmptyState(
                title = "Nothing to show yet",
                message = "Add-ons supply the catalogs on this screen. Install one to fill it.",
                actionLabel = "Open Add-ons",
                onAction = onOpenAddons,
            )
        } else Column(Modifier.fillMaxSize()) {
            // Isolated hero copy scope: only this small text block updates when focus settles.
            HeroCopyLayer(vm)
            CompositionLocalProvider(LocalBringIntoViewSpec provides pinShelf) {
                LazyColumn(
                    state = columnState,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(bottom = Overscan.Vertical),
                    verticalArrangement = Arrangement.spacedBy(Space.Xs),
                ) {
                    if (vm.continueWatching.isNotEmpty()) {
                        item(key = CONTINUE, contentType = "continue") {
                            Column {
                                SectionTitle("Continue watching", Modifier.padding(start = Overscan.Start, bottom = Space.Xs))
                                CompositionLocalProvider(LocalBringIntoViewSpec provides alongRow) {
                                    LazyRow(
                                        state = continueListState,
                                        contentPadding = PaddingValues(start = Overscan.Start, end = Overscan.Horizontal, top = Space.Sm, bottom = Space.Sm),
                                        horizontalArrangement = Arrangement.spacedBy(Space.Md),
                                    ) {
                                        itemsIndexed(
                                            vm.continueWatching,
                                            key = { index, entry -> "continue|$index|${entry.metaId}|${entry.videoId}" },
                                            contentType = { _, _ -> "continue-card" },
                                        ) { index, entry ->
                                            val episode = episodeTitle(entry)
                                            val left = timeLeft(entry)
                                            ContinueCard(
                                                title = entry.name,
                                                episode = episode,
                                                timeLeft = left,
                                                image = entry.background ?: entry.poster,
                                                progress = entry.resumeFraction,
                                                width = Dims.ContinueWidth,
                                                onClick = { onOpenProgress(entry) },
                                                onLongClick = { menuEntry = entry },
                                                modifier = Modifier
                                                    .focusRequester(requesterFor(CONTINUE, index))
                                                    .onFocusChanged { state ->
                                                        if (state.isFocused) {
                                                            lastRow = CONTINUE
                                                            lastIndex = index
                                                            vm.focus(
                                                                Title(
                                                                    id = entry.metaId,
                                                                    type = entry.type,
                                                                    name = entry.name,
                                                                    poster = entry.poster,
                                                                    background = entry.background,
                                                                ),
                                                                listOfNotNull(episode, left).joinToString("   ·   ").ifBlank { null },
                                                            )
                                                        }
                                                    },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    itemsIndexed(vm.recommendedShelves, key = { _, shelf -> shelf.key }, contentType = { _, _ -> "shelf" }) { _, shelf ->
                        Column {
                            SectionTitle(shelf.title, Modifier.padding(start = Overscan.Start, end = Overscan.Horizontal, bottom = Space.Xs))
                            CompositionLocalProvider(LocalBringIntoViewSpec provides alongRow) {
                                val shelfState = rowStates.getOrPut(shelf.key) { LazyListState() }
                                LazyRow(
                                    state = shelfState,
                                    contentPadding = PaddingValues(start = Overscan.Start, end = Overscan.Horizontal, top = Space.Sm, bottom = Space.Sm),
                                    horizontalArrangement = Arrangement.spacedBy(Space.Md),
                                ) {
                                    itemsIndexed(
                                        shelf.items,
                                        key = { index, title -> "${shelf.key}|${title.id}|$index" },
                                        contentType = { _, _ -> "poster-tile" },
                                    ) { index, title ->
                                        PosterTile(
                                            name = title.name,
                                            poster = if (cardStyle.landscape) (title.background ?: title.poster) else title.poster,
                                            onClick = { onOpen(title) },
                                            width = cardStyle.width,
                                            ratio = cardStyle.ratio,
                                            decodeWidth = cardStyle.decodeWidth,
                                            decodeHeight = cardStyle.decodeHeight,
                                            showTitleOverlay = cardStyle.landscape,
                                            modifier = Modifier
                                                .focusRequester(requesterFor(shelf.key, index))
                                                .onFocusChanged { state ->
                                                    if (state.isFocused) {
                                                        lastRow = shelf.key
                                                        lastIndex = index
                                                        vm.focus(title, shelf.reasons[title.id])
                                                        prefetchImage(title.background ?: title.poster, 1280, 720)
                                                        for (ahead in 1..4) {
                                                            val next = shelf.items.getOrNull(index + ahead) ?: break
                                                            val art = if (cardStyle.landscape) (next.background ?: next.poster) else next.poster
                                                            prefetchImage(art, cardStyle.decodeWidth, cardStyle.decodeHeight)
                                                        }
                                                    }
                                                },
                                        )
                                    }
                                }
                            }
                        }
                    }
                    itemsIndexed(vm.rows, key = { _, row -> row.key }, contentType = { _, _ -> "shelf" }) { _, row ->
                        Column {
                            SectionTitle(row.title, Modifier.padding(start = Overscan.Start, end = Overscan.Horizontal, bottom = Space.Xs))
                            val failed = row.error != null && row.items.isEmpty()
                            when {
                                failed -> Row(
                                    Modifier.padding(start = Overscan.Start, top = Space.Sm, bottom = Space.Sm),
                                    horizontalArrangement = Arrangement.spacedBy(Space.Md),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    LuminaButton(
                                        "Try again",
                                        onClick = { vm.retry(row.key) },
                                        compact = true,
                                        modifier = Modifier
                                            .focusRequester(requesterFor(row.key, 0))
                                            .onFocusChanged { state ->
                                                if (state.isFocused) {
                                                    lastRow = row.key
                                                    lastIndex = 0
                                                }
                                            },
                                    )
                                    Text(
                                        row.error.orEmpty(),
                                        color = MistDim,
                                        style = LuminaType.BodySmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(end = Overscan.Horizontal),
                                    )
                                }
                                row.loading && row.items.isEmpty() -> PosterSkeletonRow(
                                    Modifier.padding(start = Overscan.Start, top = Space.Sm, bottom = Space.Sm),
                                    width = cardStyle.width,
                                    ratio = cardStyle.ratio,
                                )
                                row.items.isEmpty() -> Text(
                                    "Nothing in this catalog.",
                                    color = MistDim,
                                    style = LuminaType.BodySmall,
                                    modifier = Modifier.padding(start = Overscan.Start, top = Space.Sm, bottom = Space.Sm),
                                )
                                else -> CompositionLocalProvider(LocalBringIntoViewSpec provides alongRow) {
                                    val shelfState = rowStates.getOrPut(row.key) { LazyListState() }
                                    LazyRow(
                                        state = shelfState,
                                        contentPadding = PaddingValues(start = Overscan.Start, end = Overscan.Horizontal, top = Space.Sm, bottom = Space.Sm),
                                        horizontalArrangement = Arrangement.spacedBy(Space.Md),
                                    ) {
                                        itemsIndexed(
                                            row.items,
                                            key = { index, title -> "${row.key}|${title.id}|$index" },
                                            contentType = { _, _ -> "poster-tile" },
                                        ) { index, title ->
                                            PosterTile(
                                                name = title.name,
                                                poster = if (cardStyle.landscape) (title.background ?: title.poster) else title.poster,
                                                onClick = { onOpen(title) },
                                                width = cardStyle.width,
                                                ratio = cardStyle.ratio,
                                                decodeWidth = cardStyle.decodeWidth,
                                                decodeHeight = cardStyle.decodeHeight,
                                                showTitleOverlay = cardStyle.landscape,
                                                modifier = Modifier
                                                    .focusRequester(requesterFor(row.key, index))
                                                    .onFocusChanged { state ->
                                                        if (state.isFocused) {
                                                            lastRow = row.key
                                                            lastIndex = index
                                                            vm.focus(title)
                                                            prefetchImage(title.background ?: title.poster, 1280, 720)
                                                            for (ahead in 1..4) {
                                                                val next = row.items.getOrNull(index + ahead) ?: break
                                                                val art = if (cardStyle.landscape) (next.background ?: next.poster) else next.poster
                                                                prefetchImage(art, cardStyle.decodeWidth, cardStyle.decodeHeight)
                                                            }
                                                            if (index >= row.items.lastIndex - 3) vm.loadMore(row.key)
                                                        }
                                                    },
                                            )
                                        }
                                        if (row.loadingMore) {
                                            item(key = "${row.key}|more", contentType = "skeleton") {
                                                PosterSkeletonRow(count = 2, width = cardStyle.width, ratio = cardStyle.ratio)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        menuEntry?.let { entry ->
            val title = Title(
                id = entry.metaId,
                type = entry.type,
                name = entry.name,
                poster = entry.poster,
                background = entry.background,
            )
            ContinueActionDialog(
                entry = entry,
                onDetails = { onOpen(title) },
                onMarkWatched = {
                    scope.launch { repo.markWatched(title) }
                },
                onRemove = {
                    scope.launch { repo.removeFromContinueWatching(entry.metaId, entry.type) }
                },
                onDismiss = { menuEntry = null },
            )
        }
    }
}

@Composable
private fun HeroBackdropLayer(vm: HomeViewModel, modifier: Modifier = Modifier) {
    val hero = rememberSettledHero(vm)
    Box(modifier) {
        Backdrop(hero?.background ?: hero?.poster, Modifier.fillMaxSize())
        HeroScrim(Modifier.fillMaxSize())
    }
}

@Composable
private fun HeroCopyLayer(vm: HomeViewModel) {
    val hero = rememberSettledHero(vm)
    HeroCopy(hero, vm.heroEpisodeLabel)
}

/**
 * The hero follows focus, but waits for it to settle so flicking through a row does not strobe the artwork.
 * Reading vm.hero inside dedicated child composables keeps the LazyColumn from recomposing on focus moves.
 */
@Composable
private fun rememberSettledHero(vm: HomeViewModel): Title? {
    var settled by remember { mutableStateOf(vm.hero) }
    val target = vm.hero
    LaunchedEffect(target) {
        val current = settled
        if (current == null || target == null || (current.id == target.id && current.background == target.background)) {
            settled = target
        } else {
            delay(HeroSettleMs)
            settled = target
        }
    }
    return settled
}

/** Title, facts and synopsis of whatever has focus, laid over the backdrop. */
@Composable
private fun HeroCopy(hero: Title?, watchLabel: String?) {
    val context = LocalContext.current
    AnimatedContent(
        targetState = hero to watchLabel,
        transitionSpec = { fadeIn(tween(140)) togetherWith fadeOut(tween(90)) },
        contentKey = { (targetHero, targetLabel) -> "${targetHero?.id}|${targetHero?.logo}|${targetHero?.imdbRating}|${targetHero?.contentRating}|${targetHero?.description?.take(24)}|$targetLabel" },
        label = "hero-copy",
        modifier = Modifier
            .fillMaxWidth()
            .height(HeroCopyHeight)
            .padding(start = Overscan.Start, end = Overscan.Horizontal, top = 14.dp),
    ) { (shownHero, shownLabel) ->
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxWidth().height(48.dp), contentAlignment = Alignment.CenterStart) {
                val logo = shownHero?.logo
                if (!logo.isNullOrBlank()) {
                    val logoRequest = remember(logo) {
                        ImageRequest.Builder(context)
                            .data(logo)
                            .size(520, 108)
                            .precision(Precision.INEXACT)
                            .crossfade(120)
                            .build()
                    }
                    AsyncImage(
                        model = logoRequest,
                        contentDescription = shownHero.name,
                        contentScale = ContentScale.Fit,
                        alignment = Alignment.CenterStart,
                        modifier = Modifier.height(46.dp).width(340.dp),
                    )
                } else {
                    Text(
                        shownHero?.name ?: "Lumina",
                        color = Mist,
                        style = LuminaType.Display,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Box(Modifier.fillMaxWidth().height(20.dp), contentAlignment = Alignment.CenterStart) {
                if (!shownLabel.isNullOrBlank()) {
                    Text(
                        shownLabel,
                        color = Amber,
                        style = LuminaType.Label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Box(Modifier.fillMaxWidth().height(28.dp), contentAlignment = Alignment.CenterStart) {
                if (shownHero != null) {
                    MetaChips(shownHero)
                }
            }
            Box(Modifier.fillMaxWidth(0.58f).height(44.dp).padding(top = Space.Xxs), contentAlignment = Alignment.TopStart) {
                val description = shownHero?.description
                if (!description.isNullOrBlank()) {
                    Text(
                        description,
                        color = Mist.copy(alpha = 0.90f),
                        style = LuminaType.BodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

private fun Modifier.bleedBehindRail(): Modifier = layout { measurable, constraints ->
    val extra = RailWidth.roundToPx()
    val placeable = measurable.measure(constraints.copy(maxWidth = constraints.maxWidth + extra))
    layout(constraints.maxWidth, placeable.height) {
        placeable.place(-extra, 0)
    }
}

private const val CONTINUE = "continue"
private const val HeroSettleMs = 200L
private const val MetaDebounceMs = 280L
private val HeroCopyHeight = 160.dp

/** Room above a pinned poster for its shelf title, so the title stays on screen when a row is pinned. */
private val ShelfLead = 46.dp

private fun Title.needsDetail(): Boolean =
    logo.missingMeta() || imdbRating.missingMeta() || contentRating.missingMeta() || genres.isEmpty() ||
        runtime.missingMeta() || description.missingMeta() || (type == "movie" && released.missingMeta())

private fun String?.missingMeta(): Boolean = isNullOrBlank() || this == "null"

private fun enrich(base: Title, incoming: Title): Title {
    fun pick(preferred: String?, keep: String?): String? {
        val next = preferred?.takeIf { it.isNotBlank() && it != "null" }
        return next ?: keep?.takeIf { it.isNotBlank() && it != "null" }
    }
    return base.copy(
        name = if (incoming.name.isBlank() || incoming.name == "Untitled") base.name else incoming.name,
        poster = pick(incoming.poster, base.poster),
        background = pick(incoming.background, base.background),
        logo = pick(incoming.logo, base.logo),
        description = pick(incoming.description, base.description),
        releaseInfo = pick(incoming.releaseInfo, base.releaseInfo),
        year = pick(incoming.year, base.year),
        released = pick(incoming.released, base.released),
        imdbRating = pick(incoming.imdbRating, base.imdbRating),
        contentRating = pick(incoming.contentRating, base.contentRating),
        genres = incoming.genres.ifEmpty { base.genres },
        runtime = pick(incoming.runtime, base.runtime),
        cast = incoming.cast.ifEmpty { base.cast },
        director = incoming.director.ifEmpty { base.director },
        trailers = incoming.trailers.ifEmpty { base.trailers },
        videos = incoming.videos.ifEmpty { base.videos },
        awards = pick(incoming.awards, base.awards),
        links = incoming.links.ifEmpty { base.links },
    )
}

private fun episodeTitle(entry: ProgressEntry): String? =
    if (entry.season != null && entry.episode != null) "S${entry.season} E${entry.episode}" else entry.videoTitle

private fun timeLeft(entry: ProgressEntry): String? = when {
    entry.upNext -> "Up next"
    entry.durationMs > entry.positionMs -> "${(entry.durationMs - entry.positionMs).asClockLeft()} left"
    else -> null
}

private fun catalogLabel(name: String, type: String): String {
    val kind = when (type) {
        "movie" -> "Movie"
        "series" -> "Series"
        else -> type.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
    }
    return "$name - $kind"
}

private fun Long.asClockLeft(): String {
    val minutes = (this / 60000).coerceAtLeast(1)
    return if (minutes >= 60) "${minutes / 60}h ${minutes % 60}m" else "${minutes}m"
}
