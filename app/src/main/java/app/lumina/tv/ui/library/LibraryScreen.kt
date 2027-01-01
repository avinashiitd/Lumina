package app.lumina.tv.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import app.lumina.tv.data.AppState
import app.lumina.tv.data.LuminaRepository
import app.lumina.tv.data.ProgressEntry
import app.lumina.tv.data.Title
import app.lumina.tv.data.WatchItem
import app.lumina.tv.ui.RegisterContentEntry
import app.lumina.tv.ui.components.ContinueActionDialog
import app.lumina.tv.ui.components.EmptyState
import app.lumina.tv.ui.components.LuminaButton
import app.lumina.tv.ui.components.CardStyleSpec
import app.lumina.tv.ui.components.PosterCard
import app.lumina.tv.ui.components.SectionTitle
import app.lumina.tv.ui.components.WatchlistActionDialog
import app.lumina.tv.ui.components.WideCard
import app.lumina.tv.ui.components.cardStyleFor
import app.lumina.tv.ui.requestFocusWhenReady
import app.lumina.tv.ui.tryRequestFocus
import app.lumina.tv.ui.theme.Dims
import app.lumina.tv.ui.theme.LuminaType
import app.lumina.tv.ui.theme.Mist
import app.lumina.tv.ui.theme.Overscan
import app.lumina.tv.ui.theme.Space
import kotlinx.coroutines.launch

/** What the action button at the top of the screen applies to: the item that last had focus. */
private sealed interface LibraryAction {
    data class MarkWatched(val entry: ProgressEntry) : LibraryAction
    data class Remove(val list: String, val title: Title) : LibraryAction
}

@Composable
fun LibraryScreen(
    repo: LuminaRepository,
    state: AppState,
    onOpenTitle: (String, String) -> Unit,
    onOpenProgress: (ProgressEntry) -> Unit,
    onBrowse: () -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val cardStyle = cardStyleFor(state.settings().posterScale)
    val watching = remember(state) { state.continueWatching() }
    val lists = remember(state) { state.watchlist().groupBy { it.listName.ifBlank { "Watchlist" } } }
    val history = remember(state) { state.progress().filterNot { it.watched }.sortedByDescending { it.updatedAt }.distinctBy { it.metaId } }
    val watched = remember(state) { state.progress().filter { it.watched }.sortedByDescending { it.updatedAt }.distinctBy { it.metaId } }
    var action by remember { mutableStateOf<LibraryAction?>(null) }
    var menuEntry by remember { mutableStateOf<ProgressEntry?>(null) }
    var watchlistMenu by remember { mutableStateOf<Pair<String, Title>?>(null) }
    val liveAction = when (val current = action) {
        is LibraryAction.MarkWatched -> current.takeIf {
            watching.any { it.metaId == current.entry.metaId && it.videoId == current.entry.videoId }
        }
        is LibraryAction.Remove -> current.takeIf {
            lists[current.list].orEmpty().any { it.metaId == current.title.id && it.type == current.title.type }
        }
        null -> null
    }

    // Focus memory: "<shelf>|<index>" of the last card focused, restored when coming back from Details.
    var lastFocus by rememberSaveable { mutableStateOf("") }
    val requesters = remember { mutableMapOf<String, FocusRequester>() }
    fun requesterFor(key: String) = requesters.getOrPut(key) { FocusRequester() }
    val firstKey = when {
        watching.isNotEmpty() -> "Continue|0"
        lists.isNotEmpty() && lists.values.first().isNotEmpty() -> "${lists.keys.first()}|0"
        history.isNotEmpty() -> "History|0"
        watched.isNotEmpty() -> "Watched|0"
        else -> null
    }
    fun enter(): Boolean {
        val key = lastFocus.takeIf { it in requesters } ?: firstKey ?: return false
        return requesterFor(key).tryRequestFocus()
    }
    var placed by remember { mutableStateOf(false) }
    LaunchedEffect(firstKey) {
        if (placed) return@LaunchedEffect
        val key = lastFocus.ifEmpty { firstKey } ?: return@LaunchedEffect
        if (requesterFor(key).requestFocusWhenReady(attempts = 8) || (firstKey != null && requesterFor(firstKey).requestFocusWhenReady())) {
            placed = true
        }
    }
    RegisterContentEntry { enter() }
    // The action button disappears once it has run, so hand focus back to the shelves instead of dropping it.
    suspend fun refocus() {
        val key = lastFocus.takeIf { it.isNotEmpty() } ?: firstKey ?: return
        if (!requesterFor(key).requestFocusWhenReady(attempts = 6) && firstKey != null) {
            requesterFor(firstKey).requestFocusWhenReady(attempts = 6)
        }
    }

    val nothingSaved = watching.isEmpty() && lists.isEmpty() && history.isEmpty() && watched.isEmpty()
    if (nothingSaved) {
        EmptyState(
            title = "Your library is empty",
            message = "Save titles from their detail page or from Search. Anything you start watching shows up here.",
            actionLabel = "Browse Discover",
            onAction = onBrowse,
        )
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = Overscan.Vertical, bottom = Overscan.Vertical),
        verticalArrangement = Arrangement.spacedBy(Space.Md),
    ) {
        item(key = "library-header") {
            Row(
                Modifier.padding(start = Overscan.Start, end = Overscan.Horizontal).height(Dims.Button),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.Lg),
            ) {
                Text("Library", color = Mist, style = LuminaType.Headline)
                when (val current = liveAction) {
                    is LibraryAction.MarkWatched -> LuminaButton(
                        "Mark ${current.entry.name} watched",
                        icon = "check",
                        compact = true,
                        onClick = {
                            val entry = current.entry
                            scope.launch {
                                repo.markWatched(
                                    Title(
                                        id = entry.metaId,
                                        type = entry.type,
                                        name = entry.name,
                                        poster = entry.poster,
                                        background = entry.background,
                                    ),
                                )
                                refocus()
                            }
                        },
                    )
                    is LibraryAction.Remove -> LuminaButton(
                        "Remove ${current.title.name} from ${current.list}",
                        icon = "remove",
                        compact = true,
                        danger = true,
                        onClick = {
                            scope.launch {
                                repo.toggleWatch(current.title, current.list)
                                refocus()
                            }
                        },
                    )
                    null -> Unit
                }
            }
        }
        if (watching.isNotEmpty()) {
            item(key = "library-continue") {
                Shelf("Continue") {
                    LazyRow(
                        state = rememberLazyListState(),
                        horizontalArrangement = Arrangement.spacedBy(Space.Md),
                        contentPadding = ShelfPadding,
                    ) {
                        itemsIndexed(watching, key = { _, entry -> entry.videoId }) { index, entry ->
                            val key = "Continue|$index"
                            WideCard(
                                title = entry.name,
                                subtitle = continueLabel(entry),
                                image = entry.background ?: entry.poster,
                                progress = entry.resumeFraction,
                                width = 256.dp,
                                onClick = { onOpenProgress(entry) },
                                onLongClick = { menuEntry = entry },
                                modifier = Modifier
                                    .focusRequester(requesterFor(key))
                                    .onFocusChanged { focus ->
                                        if (focus.isFocused) {
                                            lastFocus = key
                                            action = LibraryAction.MarkWatched(entry)
                                        }
                                    },
                            )
                        }
                    }
                }
            }
        }
        lists.forEach { (name, saved) ->
            item(key = "library-list-$name") {
                PosterShelf(
                    title = name,
                    titles = saved.map { it.toTitle() },
                    cardStyle = cardStyle,
                    onOpen = onOpenTitle,
                    keyPrefix = name,
                    requesterFor = ::requesterFor,
                    onFocusCard = { index, title ->
                        lastFocus = "$name|$index"
                        action = LibraryAction.Remove(name, title)
                    },
                    onLongClickCard = { title -> watchlistMenu = name to title },
                )
            }
        }
        if (history.isNotEmpty()) {
            item(key = "library-history") {
                PosterShelf(
                    title = "History",
                    titles = history.map {
                        Title(id = it.metaId, type = it.type, name = it.name, poster = it.poster, background = it.background)
                    },
                    cardStyle = cardStyle,
                    onOpen = onOpenTitle,
                    keyPrefix = "History",
                    requesterFor = ::requesterFor,
                    onFocusCard = { index, _ -> lastFocus = "History|$index" },
                )
            }
        }
        if (watched.isNotEmpty()) {
            item(key = "library-watched") {
                PosterShelf(
                    title = "Watched",
                    titles = watched.map {
                        Title(id = it.metaId, type = it.type, name = it.name, poster = it.poster, background = it.background)
                    },
                    cardStyle = cardStyle,
                    onOpen = onOpenTitle,
                    keyPrefix = "Watched",
                    requesterFor = ::requesterFor,
                    onFocusCard = { index, _ -> lastFocus = "Watched|$index" },
                )
            }
        }
    }
    menuEntry?.let { entry ->
        ContinueActionDialog(
            entry = entry,
            onDetails = { onOpenTitle(entry.type, entry.metaId) },
            onMarkWatched = {
                scope.launch {
                    repo.markWatched(
                        Title(
                            id = entry.metaId,
                            type = entry.type,
                            name = entry.name,
                            poster = entry.poster,
                            background = entry.background,
                        ),
                    )
                    refocus()
                }
            },
            onRemove = {
                scope.launch {
                    repo.removeFromContinueWatching(entry.metaId, entry.type)
                    refocus()
                }
            },
            onDismiss = { menuEntry = null },
        )
    }
    watchlistMenu?.let { (listName, title) ->
        WatchlistActionDialog(
            name = title.name,
            listName = listName,
            onDetails = { onOpenTitle(title.type, title.id) },
            onRemove = {
                scope.launch {
                    repo.toggleWatch(title, listName)
                    refocus()
                }
            },
            onDismiss = { watchlistMenu = null },
        )
    }
}

private val ShelfPadding = PaddingValues(
    start = Overscan.Start,
    end = Overscan.Horizontal,
    top = Space.Sm,
    bottom = Space.Sm,
)

@Composable
private fun Shelf(title: String, content: @Composable () -> Unit) {
    Column {
        SectionTitle(title, Modifier.padding(start = Overscan.Start))
        content()
    }
}

@Composable
private fun PosterShelf(
    title: String,
    titles: List<Title>,
    cardStyle: CardStyleSpec,
    onOpen: (String, String) -> Unit,
    keyPrefix: String,
    requesterFor: (String) -> FocusRequester,
    onFocusCard: (Int, Title) -> Unit,
    onLongClickCard: ((Title) -> Unit)? = null,
) {
    if (titles.isEmpty()) return
    Shelf(title) {
        LazyRow(
            state = rememberLazyListState(),
            horizontalArrangement = Arrangement.spacedBy(Space.Md),
            contentPadding = ShelfPadding,
        ) {
            itemsIndexed(titles, key = { _, item -> item.type + item.id }) { index, item ->
                PosterCard(
                    name = item.name,
                    poster = if (cardStyle.landscape) (item.background ?: item.poster) else item.poster,
                    caption = item.year,
                    width = cardStyle.width,
                    ratio = cardStyle.ratio,
                    decodeWidth = cardStyle.decodeWidth,
                    decodeHeight = cardStyle.decodeHeight,
                    onClick = { onOpen(item.type, item.id) },
                    onLongClick = onLongClickCard?.let { handler -> { handler(item) } },
                    modifier = Modifier
                        .focusRequester(requesterFor("$keyPrefix|$index"))
                        .onFocusChanged { state -> if (state.isFocused) onFocusCard(index, item) },
                )
            }
        }
    }
}

private fun continueLabel(entry: ProgressEntry): String {
    val episode = if (entry.season != null && entry.episode != null) "S${entry.season} E${entry.episode}" else entry.videoTitle
    val left = when {
        entry.upNext -> "Up next"
        entry.durationMs > entry.positionMs -> {
            val minutes = ((entry.durationMs - entry.positionMs) / 60000).coerceAtLeast(1)
            if (minutes >= 60) "${minutes / 60}h ${minutes % 60}m left" else "${minutes}m left"
        }
        else -> null
    }
    return listOfNotNull(episode, left).joinToString("   ·   ").ifBlank { "Resume" }
}

private fun WatchItem.toTitle() = Title(
    id = metaId,
    type = type,
    name = name,
    poster = poster,
    background = background,
    year = year,
)
