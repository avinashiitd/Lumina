package app.lumina.tv.ui.discover

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.Text
import app.lumina.tv.data.DiscoverSection
import app.lumina.tv.data.DiscoverTarget
import app.lumina.tv.data.LuminaRepository
import app.lumina.tv.data.Title
import app.lumina.tv.ui.LocalRepo
import app.lumina.tv.ui.RegisterContentEntry
import app.lumina.tv.ui.components.EmptyState
import app.lumina.tv.ui.components.LuminaChip
import app.lumina.tv.ui.components.PosterCard
import app.lumina.tv.ui.components.PosterSkeletonRow
import app.lumina.tv.ui.components.Spinner
import app.lumina.tv.ui.components.cardStyleFor
import app.lumina.tv.ui.requestFocusWhenReady
import app.lumina.tv.ui.tryRequestFocus
import app.lumina.tv.ui.theme.GlassPanel
import app.lumina.tv.ui.theme.Hairline
import app.lumina.tv.ui.theme.LuminaType
import app.lumina.tv.ui.theme.Mist
import app.lumina.tv.ui.theme.Overscan
import app.lumina.tv.ui.theme.Radius
import app.lumina.tv.ui.theme.Space
import kotlinx.coroutines.launch

class DiscoverViewModel(private val repo: LuminaRepository) : ViewModel() {
    var sections by mutableStateOf<List<DiscoverSection>>(emptyList())
    var sectionKey by mutableStateOf("movie")
    var targetKey by mutableStateOf("")
    var genre by mutableStateOf("All")
    var genres by mutableStateOf<List<String>>(emptyList())
    var items by mutableStateOf<List<Title>>(emptyList())
    var loading by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)

    val activeSection: DiscoverSection?
        get() = sections.firstOrNull { it.key == sectionKey } ?: sections.firstOrNull()

    val activeTargets: List<DiscoverTarget>
        get() = activeSection?.targets.orEmpty()

    val activeTarget: DiscoverTarget?
        get() = activeTargets.firstOrNull { it.key == targetKey } ?: activeTargets.firstOrNull()

    fun syncSections() {
        val next = repo.discoverSections()
        val prevTargetKey = activeTarget?.key
        sections = next
        val resolvedSection = next.firstOrNull { it.key == sectionKey } ?: next.firstOrNull()
        sectionKey = resolvedSection?.key ?: "movie"
        val resolvedTarget = resolvedSection?.targets?.firstOrNull { it.key == targetKey }
            ?: resolvedSection?.targets?.firstOrNull()
        targetKey = resolvedTarget?.key.orEmpty()
        if (resolvedTarget != null && (items.isEmpty() || prevTargetKey != resolvedTarget.key)) {
            applyTargetDefaults(resolvedTarget)
            load()
        } else if (resolvedTarget == null) {
            items = emptyList()
            genres = emptyList()
            error = "No browseable catalog is installed."
        }
    }

    fun selectSection(nextKey: String) {
        if (sectionKey == nextKey && items.isNotEmpty()) return
        sectionKey = nextKey
        val target = activeSection?.targets?.firstOrNull()
        targetKey = target?.key.orEmpty()
        if (target != null) applyTargetDefaults(target)
        load()
    }

    fun selectTarget(nextKey: String) {
        if (targetKey == nextKey) return
        targetKey = nextKey
        activeTarget?.let { applyTargetDefaults(it) }
        load()
    }

    fun selectGenre(next: String) {
        if (genre == next) return
        genre = next
        load()
    }

    private fun applyTargetDefaults(target: DiscoverTarget) {
        val available = genreListFor(target)
        genres = available
        genre = target.defaultGenre?.takeIf { it in available } ?: available.firstOrNull().orEmpty()
    }

    private fun genreListFor(target: DiscoverTarget): List<String> {
        if (target.genres.isEmpty()) return emptyList()
        val trimmed = target.genres.take(24)
        return if (target.genreRequired) trimmed else listOf("All") + trimmed
    }

    fun load() {
        viewModelScope.launch {
            loading = true
            error = null
            if (sections.isEmpty()) sections = repo.discoverSections()
            val target = activeTarget
            if (target == null) {
                items = emptyList()
                genres = emptyList()
                error = "No catalog is installed for this category."
                loading = false
                return@launch
            }
            val available = genreListFor(target)
            genres = available
            if (available.isEmpty()) {
                genre = ""
            } else if (genre !in available) {
                genre = target.defaultGenre?.takeIf { it in available } ?: available.first()
            }
            try {
                val extra = if (genre.isBlank() || genre == "All") emptyMap() else mapOf("genre" to genre)
                items = repo.catalog(target.addonId, target.type, target.catalogId, extra)
            } catch (failure: Exception) {
                items = emptyList()
                error = failure.message ?: "Couldn't load this catalog."
            }
            loading = false
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DiscoverScreen(vm: DiscoverViewModel, onOpen: (Title) -> Unit) {
    val appState by LocalRepo.current.state.collectAsState()
    val cardStyle = cardStyleFor(appState.settings().posterScale)
    val addonsSig = remember(appState) {
        appState.addons().joinToString("|") { addon ->
            "${addon.transportUrl}:${addon.enabled}:${addon.catalogs.count { it.hidden }}"
        }
    }
    LaunchedEffect(addonsSig) { vm.syncSections() }

    val gridState = rememberLazyGridState()
    var lastId by rememberSaveable { mutableStateOf("") }
    var catalogMenuOpen by remember { mutableStateOf(false) }
    var genreMenuOpen by remember { mutableStateOf(false) }
    val requesters = remember { mutableMapOf<String, FocusRequester>() }
    val typeFocus = remember { FocusRequester() }
    val catalogMenuFocus = remember { FocusRequester() }
    val genreMenuFocus = remember { FocusRequester() }
    fun requesterFor(id: String) = requesters.getOrPut(id) { FocusRequester() }
    fun enter(): Boolean {
        val wanted = vm.items.firstOrNull { it.id == lastId } ?: vm.items.firstOrNull()
        val request = wanted?.let { requesterFor(it.id) } ?: typeFocus
        return request.tryRequestFocus()
    }
    var placed by remember { mutableStateOf(false) }
    LaunchedEffect(vm.items.isNotEmpty()) {
        if (placed) return@LaunchedEffect
        val wanted = vm.items.firstOrNull { it.id == lastId } ?: vm.items.firstOrNull()
        val request = wanted?.let { requesterFor(it.id) } ?: typeFocus
        if (request.requestFocusWhenReady()) placed = true
    }
    LaunchedEffect(catalogMenuOpen) {
        if (catalogMenuOpen) catalogMenuFocus.requestFocusWhenReady(attempts = 6)
    }
    LaunchedEffect(genreMenuOpen) {
        if (genreMenuOpen) genreMenuFocus.requestFocusWhenReady(attempts = 6)
    }
    BackHandler(enabled = catalogMenuOpen || genreMenuOpen) {
        catalogMenuOpen = false
        genreMenuOpen = false
    }
    RegisterContentEntry { enter() }

    val activeSection = vm.activeSection
    val activeTarget = vm.activeTarget
    val isSports = activeSection?.isSports == true

    Column(
        Modifier
            .fillMaxSize()
            .padding(top = 20.dp),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(start = Overscan.Start, end = Overscan.Horizontal, bottom = Space.Xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.Md),
        ) {
            Text("Discover", color = Mist, style = LuminaType.Headline)
            Row(horizontalArrangement = Arrangement.spacedBy(Space.Xs), verticalAlignment = Alignment.CenterVertically) {
                vm.sections.forEachIndexed { idx, section ->
                    LuminaChip(
                        label = section.label,
                        selected = activeSection?.key == section.key,
                        onClick = {
                            catalogMenuOpen = false
                            genreMenuOpen = false
                            vm.selectSection(section.key)
                        },
                        modifier = if (idx == 0) Modifier.focusRequester(typeFocus) else Modifier,
                    )
                }
                if (vm.activeTargets.size > 1 && activeTarget != null) {
                    Box(
                        Modifier
                            .padding(horizontal = 4.dp)
                            .width(1.dp)
                            .height(22.dp)
                            .background(Hairline),
                    )
                    val feedPrefix = if (isSports) "Feed" else "Catalog"
                    LuminaChip(
                        label = "$feedPrefix: ${activeTarget.displayName}  ▾",
                        selected = catalogMenuOpen,
                        onClick = {
                            genreMenuOpen = false
                            catalogMenuOpen = !catalogMenuOpen
                        },
                    )
                }
                if (vm.genres.size > 1) {
                    Box(
                        Modifier
                            .padding(horizontal = 4.dp)
                            .width(1.dp)
                            .height(22.dp)
                            .background(Hairline),
                    )
                    val genrePrefix = if (isSports) "Sport" else "Genre"
                    LuminaChip(
                        label = "$genrePrefix: ${vm.genre}  ▾",
                        selected = (vm.genre.isNotBlank() && vm.genre != "All") || genreMenuOpen,
                        onClick = {
                            catalogMenuOpen = false
                            genreMenuOpen = !genreMenuOpen
                        },
                    )
                }
                if (vm.loading) Spinner(Modifier.padding(start = Space.Xs), diameter = 26.dp)
            }
        }
        if (catalogMenuOpen && vm.activeTargets.size > 1) {
            val shape = remember { RoundedCornerShape(Radius.Card) }
            FlowRow(
                Modifier
                    .fillMaxWidth()
                    .padding(start = Overscan.Start, end = Overscan.Horizontal, bottom = Space.Sm)
                    .clip(shape)
                    .background(GlassPanel)
                    .border(1.dp, Hairline, shape)
                    .padding(Space.Sm),
                horizontalArrangement = Arrangement.spacedBy(Space.Xs),
                verticalArrangement = Arrangement.spacedBy(Space.Xs),
            ) {
                vm.activeTargets.forEachIndexed { idx, target ->
                    LuminaChip(
                        label = target.displayName,
                        selected = activeTarget?.key == target.key,
                        onClick = {
                            vm.selectTarget(target.key)
                            catalogMenuOpen = false
                        },
                        modifier = if (idx == 0) Modifier.focusRequester(catalogMenuFocus) else Modifier,
                    )
                }
            }
        }
        if (genreMenuOpen && vm.genres.size > 1) {
            val shape = remember { RoundedCornerShape(Radius.Card) }
            FlowRow(
                Modifier
                    .fillMaxWidth()
                    .padding(start = Overscan.Start, end = Overscan.Horizontal, bottom = Space.Sm)
                    .clip(shape)
                    .background(GlassPanel)
                    .border(1.dp, Hairline, shape)
                    .padding(Space.Sm),
                horizontalArrangement = Arrangement.spacedBy(Space.Xs),
                verticalArrangement = Arrangement.spacedBy(Space.Xs),
            ) {
                vm.genres.forEachIndexed { idx, item ->
                    LuminaChip(
                        label = item,
                        selected = vm.genre == item,
                        onClick = {
                            vm.selectGenre(item)
                            genreMenuOpen = false
                        },
                        modifier = if (idx == 0) Modifier.focusRequester(genreMenuFocus) else Modifier,
                    )
                }
            }
        }
        when {
            vm.loading && vm.items.isEmpty() -> Column(
                Modifier.padding(start = Overscan.Start, top = Space.Md),
                verticalArrangement = Arrangement.spacedBy(Space.Md),
            ) {
                PosterSkeletonRow(count = cardStyle.gridColumns, width = cardStyle.width, ratio = cardStyle.ratio)
                PosterSkeletonRow(count = cardStyle.gridColumns, width = cardStyle.width, ratio = cardStyle.ratio)
            }
            vm.error != null && vm.items.isEmpty() -> EmptyState(
                title = "Couldn't load this catalog",
                message = vm.error,
                actionLabel = "Try again",
                onAction = vm::load,
            )
            vm.items.isEmpty() -> EmptyState(
                title = "Nothing in this catalog",
                message = if (isSports) "Try another feed or sport." else "Try another genre.",
            )
            else -> LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Fixed(cardStyle.gridColumns),
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(start = Overscan.Start, end = Overscan.Horizontal, top = Space.Xs, bottom = Overscan.Vertical),
                horizontalArrangement = Arrangement.spacedBy(Space.Md),
                verticalArrangement = Arrangement.spacedBy(Space.Md),
            ) {
                items(vm.items, key = { it.id }) { title ->
                    PosterCard(
                        name = title.name,
                        poster = if (cardStyle.landscape) (title.background ?: title.poster) else (title.poster ?: title.background),
                        caption = title.year ?: title.releaseInfo,
                        ratio = cardStyle.ratio,
                        decodeWidth = cardStyle.decodeWidth,
                        decodeHeight = cardStyle.decodeHeight,
                        onClick = { onOpen(title) },
                        modifier = Modifier
                            .focusRequester(requesterFor(title.id))
                            .onFocusChanged { state ->
                                if (state.isFocused) lastId = title.id
                            },
                    )
                }
            }
        }
    }
}
