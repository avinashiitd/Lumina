package app.lumina.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.focus.FocusRequester
import app.lumina.tv.ui.theme.asColor
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import app.lumina.tv.data.AppState
import app.lumina.tv.data.LuminaRepository
import app.lumina.tv.data.ProgressEntry
import app.lumina.tv.data.Title
import app.lumina.tv.ui.addons.AddonsScreen
import app.lumina.tv.ui.details.DetailsScreen
import app.lumina.tv.ui.details.DetailsViewModel
import app.lumina.tv.ui.discover.DiscoverScreen
import app.lumina.tv.ui.discover.DiscoverViewModel
import app.lumina.tv.ui.home.HomeScreen
import app.lumina.tv.ui.home.HomeViewModel
import app.lumina.tv.ui.library.LibraryScreen
import app.lumina.tv.ui.player.PlayerScreen
import app.lumina.tv.ui.player.StreamsScreen
import app.lumina.tv.ui.player.StreamsViewModel
import app.lumina.tv.ui.profiles.ProfilesScreen
import app.lumina.tv.ui.search.SearchScreen
import app.lumina.tv.ui.search.SearchViewModel
import app.lumina.tv.ui.settings.SettingsScreen
import app.lumina.tv.ui.theme.Ink

val LocalRepo = staticCompositionLocalOf<LuminaRepository> { error("LuminaRepository missing") }

@Composable
fun AppRoot() {
    val repo = LocalRepo.current
    val state by repo.state.collectAsState()
    var entered by remember { mutableStateOf(!state.settings().askWhoOnStart) }
    if (!entered || state.profiles.isEmpty() || state.activeProfileId == null) {
        ProfilesScreen(repo, state, gate = true, onEntered = { entered = true })
    } else {
        Shell()
    }
}

@Composable
private fun Shell() {
    val repo = LocalRepo.current
    val nav = viewModel<NavViewModel>()
    val state by repo.state.collectAsState()
    val profileId = state.activeProfileId
    LaunchedEffect(profileId) {
        if (nav.route !is Route.Home && nav.route !is Route.Profiles && nav.stack.size == 1) {
            nav.selectTab(Route.Home)
        }
    }
    val holder = rememberSaveableStateHolder()
    val contentFocus = remember { ContentFocus() }
    val railEntry = remember { FocusRequester() }
    var railFocused by remember { mutableStateOf(false) }
    // Back climbs one level at a time: close the page, then return to the rail, then Home, then leave the app.
    BackHandler(enabled = !(nav.stack.size == 1 && nav.route is Route.Home && railFocused)) {
        when {
            nav.stack.size > 1 -> nav.pop()
            !railFocused -> runCatching { railEntry.requestFocus() }
            else -> nav.selectTab(Route.Home)
        }
    }
    CompositionLocalProvider(LocalContentFocus provides contentFocus) {
        Box(Modifier.fillMaxSize().background(Ink)) {
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(start = if (nav.showRail) RailWidth else 0.dp),
            ) {
                val shown = nav.route
                // Each stack entry keeps its remembered state (scroll, selection, last focus) while it is covered.
                holder.SaveableStateProvider(routeKey(nav.stack.size, shown)) {
                    ScreenHost(shown, nav, state)
                }
            }
            if (nav.showRail) {
                Rail(
                    current = nav.route,
                    profile = state.profile()?.name ?: "Profile",
                    profileColor = state.profile()?.colorHex?.let { hex -> runCatching { hex.asColor() }.getOrNull() },
                    onSelect = nav::selectTab,
                    entry = railEntry,
                    onEnterContent = { contentFocus.enter?.invoke() == true },
                    onFocusChange = { railFocused = it },
                    modifier = Modifier.align(Alignment.CenterStart),
                )
            }
        }
    }
}

@Composable
private fun ScreenHost(route: Route, nav: NavViewModel, state: AppState) {
    val repo = LocalRepo.current
    when (route) {
        Route.Home -> {
            val vm = luminaViewModel<HomeViewModel>("home") { HomeViewModel(it) }
            HomeScreen(
                vm,
                onOpen = { nav.push(Route.Details(it.type, it.id)) },
                onOpenProgress = { openContinue(repo, nav, it) },
                onOpenAddons = { nav.selectTab(Route.Addons) },
            )
        }
        Route.Discover -> {
            val vm = luminaViewModel<DiscoverViewModel>("discover") { DiscoverViewModel(it) }
            DiscoverScreen(vm) { nav.push(Route.Details(it.type, it.id)) }
        }
        Route.Library -> LibraryScreen(
            repo,
            state,
            onOpenTitle = { type, id -> nav.push(Route.Details(type, id)) },
            onOpenProgress = { openContinue(repo, nav, it) },
            onBrowse = { nav.selectTab(Route.Discover) },
        )
        Route.Addons -> AddonsScreen(repo, state)
        Route.Search -> {
            val vm = luminaViewModel<SearchViewModel>("search") { SearchViewModel(it) }
            SearchScreen(vm) { nav.push(Route.Details(it.type, it.id)) }
        }
        Route.Settings -> SettingsScreen(repo, state)
        Route.Profiles -> ProfilesScreen(repo, state, gate = false)
        is Route.Details -> {
            val vm = luminaViewModel<DetailsViewModel>("details-${route.type}-${route.id}") {
                DetailsViewModel(it, route.type, route.id)
            }
            DetailsScreen(vm, onPlay = { nav.push(it) }, onBack = nav::pop)
        }
        is Route.Streams -> {
            val vm = luminaViewModel<StreamsViewModel>("streams-${route.token}") {
                StreamsViewModel(
                    repo = it,
                    type = route.type,
                    videoId = route.videoId,
                    metaId = route.metaId,
                    name = route.title,
                    poster = route.poster,
                    background = route.background,
                    videoTitle = route.videoTitle,
                    season = route.season,
                    episode = route.episode,
                    resumeMs = route.resumeMs,
                    upcoming = route.upcoming,
                )
            }
            val subtitle = listOfNotNull(
                route.season?.let { season -> route.episode?.let { "S$season E$it" } },
                route.videoTitle,
            ).joinToString("   ")
            StreamsScreen(
                vm,
                route.title,
                subtitle.ifBlank { null },
                backdrop = route.background ?: route.poster,
                onBack = nav::pop,
                onPlay = { nav.replaceTop(Route.Player) },
            )
        }
        Route.Player -> PlayerScreen(repo, onExit = nav::pop)
    }
}

private fun routeKey(depth: Int, route: Route): String = when (route) {
    is Route.Details -> "$depth|details|${route.type}|${route.id}"
    is Route.Streams -> "$depth|streams|${route.token}"
    else -> "$depth|${route::class.simpleName}"
}

private fun openContinue(repo: LuminaRepository, nav: NavViewModel, entry: ProgressEntry) {
    val url = entry.lastUrl
    if (url.isNullOrBlank()) {
        nav.push(Route.Details(entry.type, entry.metaId))
        return
    }
    repo.armedPlayback = app.lumina.tv.data.PlaybackRequest(
        url = url,
        headers = emptyMap(),
        title = entry.name,
        videoTitle = entry.videoTitle,
        subtitles = emptyList(),
        resumeMs = entry.positionMs,
        metaId = entry.metaId,
        type = entry.type,
        videoId = entry.videoId,
        poster = entry.poster,
        background = entry.background,
        season = entry.season,
        episode = entry.episode,
        upcoming = emptyList(),
        contentRating = repo.cachedCertificate(entry.metaId),
    )
    nav.push(Route.Player)
}

@Composable
inline fun <reified VM : ViewModel> luminaViewModel(key: String, crossinline create: (LuminaRepository) -> VM): VM {
    val repo = LocalRepo.current
    val factory = remember(key) {
        object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                @Suppress("UNCHECKED_CAST")
                return create(repo) as T
            }
        }
    }
    return viewModel(key = key, factory = factory)
}
