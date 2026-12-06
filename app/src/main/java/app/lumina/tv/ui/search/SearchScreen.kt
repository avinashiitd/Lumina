package app.lumina.tv.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.Text
import app.lumina.tv.data.LuminaRepository
import app.lumina.tv.data.Title
import app.lumina.tv.ui.RegisterContentEntry
import app.lumina.tv.ui.components.EmptyState
import app.lumina.tv.ui.components.LoadingState
import app.lumina.tv.ui.components.LuminaChip
import app.lumina.tv.ui.components.PosterCard
import app.lumina.tv.ui.components.TvField
import app.lumina.tv.ui.components.cardStyleFor
import app.lumina.tv.ui.components.clipboardText
import app.lumina.tv.ui.requestFocusWhenReady
import app.lumina.tv.ui.tryRequestFocus
import app.lumina.tv.ui.theme.Hairline
import app.lumina.tv.ui.theme.LuminaType
import app.lumina.tv.ui.theme.Mist
import app.lumina.tv.ui.theme.Overscan
import app.lumina.tv.ui.theme.Space
import app.lumina.tv.ui.theme.fadeTopEdge
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class SearchViewModel(private val repo: LuminaRepository) : ViewModel() {
    var query by mutableStateOf("")
    var results by mutableStateOf<List<Title>>(emptyList())
    var loading by mutableStateOf(false)
    private var job: Job? = null

    fun update(value: String) {
        query = value
        job?.cancel()
        if (value.trim().length < 2) {
            results = emptyList()
            loading = false
            return
        }
        job = viewModelScope.launch {
            delay(350)
            loading = true
            results = runCatching { repo.search(value.trim()) }.getOrDefault(emptyList())
            loading = false
        }
    }
}

@Composable
fun SearchScreen(vm: SearchViewModel, onOpen: (Title) -> Unit) {
    val context = LocalContext.current
    val repo = app.lumina.tv.ui.LocalRepo.current
    val pending by repo.pendingSearch.collectAsState()
    val library by repo.state.collectAsState()
    val cardStyle = cardStyleFor(library.settings().posterScale)
    var typeFilter by rememberSaveable { mutableStateOf("all") }

    val movieCount = remember(vm.results) { vm.results.count { it.type.equals("movie", ignoreCase = true) } }
    val seriesCount = remember(vm.results) { vm.results.count { it.type.equals("series", ignoreCase = true) } }
    val shownResults = remember(vm.results, typeFilter) {
        when (typeFilter) {
            "movie" -> vm.results.filter { it.type.equals("movie", ignoreCase = true) }
            "series" -> vm.results.filter { it.type.equals("series", ignoreCase = true) }
            else -> vm.results
        }
    }

    LaunchedEffect(pending) {
        val query = pending ?: return@LaunchedEffect
        repo.pendingSearch.value = null
        if (query.isNotBlank()) vm.update(query)
    }
    val gridState = rememberLazyGridState()
    var lastId by rememberSaveable { mutableStateOf("") }
    val requesters = remember { mutableMapOf<String, FocusRequester>() }
    val queryFocus = remember { FocusRequester() }
    fun requesterFor(key: String) = requesters.getOrPut(key) { FocusRequester() }
    fun enter(): Boolean {
        val wanted = shownResults.firstOrNull { it.type + it.id == lastId }
        val request = wanted?.let { requesterFor(it.type + it.id) } ?: queryFocus
        return request.tryRequestFocus()
    }
    // Back from Details returns to the poster that was open. A fresh visit starts in the field.
    var placed by remember { mutableStateOf(false) }
    LaunchedEffect(shownResults.isNotEmpty()) {
        if (placed) return@LaunchedEffect
        val wanted = shownResults.firstOrNull { it.type + it.id == lastId }
        if (wanted != null) {
            if (requesterFor(wanted.type + wanted.id).requestFocusWhenReady()) placed = true
        } else if (vm.query.isNotBlank()) {
            if (queryFocus.requestFocusWhenReady()) placed = true
        } else {
            placed = true
        }
    }
    RegisterContentEntry { enter() }
    val inset = Modifier.padding(start = Overscan.Start, end = Overscan.Horizontal)
    Column(
        Modifier
            .fillMaxSize()
            .padding(top = Overscan.Vertical),
    ) {
        Text("Search", color = Mist, style = LuminaType.Headline, modifier = inset)
        TvField(
            value = vm.query,
            onValueChange = vm::update,
            hint = "Titles, people, years",
            onSubmit = { vm.update(vm.query) },
            autofocus = vm.query.isBlank() && lastId.isEmpty(),
            modifier = inset.padding(top = Space.Xs).focusRequester(queryFocus),
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(Space.Xs),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .padding(vertical = Space.Xs)
                .horizontalScroll(rememberScrollState())
                .padding(start = Overscan.Start, end = Overscan.Horizontal),
        ) {
            LuminaChip(
                label = if (vm.results.isNotEmpty()) "All (${vm.results.size})" else "All",
                selected = typeFilter == "all",
                small = true,
                onClick = { typeFilter = "all" },
            )
            LuminaChip(
                label = if (vm.results.isNotEmpty()) "Movies ($movieCount)" else "Movies",
                selected = typeFilter == "movie",
                small = true,
                onClick = { typeFilter = "movie" },
            )
            LuminaChip(
                label = if (vm.results.isNotEmpty()) "TV Shows ($seriesCount)" else "TV Shows",
                selected = typeFilter == "series",
                small = true,
                onClick = { typeFilter = "series" },
            )
            Box(
                Modifier
                    .padding(horizontal = 4.dp)
                    .width(1.dp)
                    .height(20.dp)
                    .background(Hairline),
            )
            LuminaChip(
                label = "Paste",
                selected = false,
                small = true,
                onClick = {
                    val pasted = clipboardText(context)
                    if (!pasted.isNullOrBlank()) vm.update(pasted.trim())
                },
            )
            LuminaChip(
                label = "Clear",
                selected = false,
                small = true,
                onClick = {
                    typeFilter = "all"
                    vm.update("")
                },
            )
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                vm.loading && vm.results.isEmpty() -> LoadingState("Searching…")
                vm.query.trim().length < 2 -> EmptyState(
                    title = "Find something to watch",
                    message = "Type at least two letters. Titles, people and years all work.",
                )
                vm.results.isEmpty() -> EmptyState(
                    title = "No titles found",
                    message = "Check the spelling, or try an actor or a year.",
                )
                shownResults.isEmpty() -> EmptyState(
                    title = if (typeFilter == "movie") "No movies in these results" else "No TV shows in these results",
                    message = "Try switching back to All to see all ${vm.results.size} matches.",
                    actionLabel = "Show all",
                    onAction = { typeFilter = "all" },
                )
                else -> LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Fixed(cardStyle.gridColumns),
                    modifier = Modifier.fillMaxSize().fadeTopEdge(Space.Sm),
                    contentPadding = PaddingValues(start = Overscan.Start, end = Overscan.Horizontal, top = Space.Sm, bottom = Overscan.Vertical),
                    horizontalArrangement = Arrangement.spacedBy(Space.Md),
                    verticalArrangement = Arrangement.spacedBy(Space.Md),
                ) {
                    items(shownResults, key = { it.type + it.id }) { title ->
                        PosterCard(
                            name = title.name,
                            poster = if (cardStyle.landscape) (title.background ?: title.poster) else title.poster,
                            caption = title.year ?: if (title.type.equals("series", true)) "TV Show" else "Movie",
                            ratio = cardStyle.ratio,
                            decodeWidth = cardStyle.decodeWidth,
                            decodeHeight = cardStyle.decodeHeight,
                            onClick = { onOpen(title) },
                            modifier = Modifier
                                .focusRequester(requesterFor(title.type + title.id))
                                .onFocusChanged { state ->
                                    if (state.isFocused) {
                                        lastId = title.type + title.id
                                    }
                                },
                        )
                    }
                }
            }
        }
    }
}
