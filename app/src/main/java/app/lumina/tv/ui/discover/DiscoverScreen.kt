package app.lumina.tv.ui.discover

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
    var type by mutableStateOf("movie")
    var genre by mutableStateOf("All")
    var genres by mutableStateOf(listOf("All"))
    var items by mutableStateOf<List<Title>>(emptyList())
    var loading by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)

    fun selectType(next: String) {
        if (type == next) return
        type = next
        genre = "All"
        load()
    }

    fun selectGenre(next: String) {
        if (genre == next) return
        genre = next
        load()
    }

    fun load() {
        viewModelScope.launch {
            loading = true
            error = null
            val target = repo.discoverTarget(type)
            if (target == null) {
                items = emptyList()
                genres = listOf("All")
                error = "No genre catalog is installed for this type."
                loading = false
                return@launch
            }
            genres = listOf("All") + target.genres.take(24)
            if (genre !in genres) genre = "All"
            try {
                val extra = if (genre == "All") emptyMap() else mapOf("genre" to genre)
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
    LaunchedEffect(Unit) { if (vm.items.isEmpty() && !vm.loading) vm.load() }
    val gridState = rememberLazyGridState()
    var lastId by rememberSaveable { mutableStateOf("") }
    var genreMenuOpen by remember { mutableStateOf(false) }
    val requesters = remember { mutableMapOf<String, FocusRequester>() }
    val typeFocus = remember { FocusRequester() }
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
    LaunchedEffect(genreMenuOpen) {
        if (genreMenuOpen) genreMenuFocus.requestFocusWhenReady(attempts = 6)
    }
    BackHandler(enabled = genreMenuOpen) { genreMenuOpen = false }
    RegisterContentEntry { enter() }

    Column(
        Modifier
            .fillMaxSize()
            .padding(top = 20.dp),
    ) {
        // Single compact top bar: Title + Movies/Series + Genre dropdown frees an entire extra row for posters.
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = Overscan.Start, end = Overscan.Horizontal, bottom = Space.Xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.Md),
        ) {
            Text("Discover", color = Mist, style = LuminaType.Headline)
            Row(horizontalArrangement = Arrangement.spacedBy(Space.Xs), verticalAlignment = Alignment.CenterVertically) {
                LuminaChip(
                    "Movies",
                    selected = vm.type == "movie",
                    onClick = {
                        genreMenuOpen = false
                        vm.selectType("movie")
                    },
                    modifier = Modifier.focusRequester(typeFocus),
                )
                LuminaChip(
                    "Series",
                    selected = vm.type == "series",
                    onClick = {
                        genreMenuOpen = false
                        vm.selectType("series")
                    },
                )
                if (vm.genres.size > 1) {
                    Box(
                        Modifier
                            .padding(horizontal = 4.dp)
                            .width(1.dp)
                            .height(22.dp)
                            .background(Hairline),
                    )
                    LuminaChip(
                        label = "Genre: ${vm.genre}  ▾",
                        selected = vm.genre != "All" || genreMenuOpen,
                        onClick = { genreMenuOpen = !genreMenuOpen },
                    )
                }
                if (vm.loading) Spinner(Modifier.padding(start = Space.Xs), diameter = 26.dp)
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
            vm.items.isEmpty() -> EmptyState(title = "Nothing in this catalog", message = "Try another genre.")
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
                        poster = if (cardStyle.landscape) (title.background ?: title.poster) else title.poster,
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
