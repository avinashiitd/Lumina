package app.lumina.tv.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import app.lumina.tv.data.VideoRef

sealed interface Route {
    data object Home : Route
    data object Discover : Route
    data object Library : Route
    data object Addons : Route
    data object Search : Route
    data object Settings : Route
    data object Profiles : Route
    data class Details(val type: String, val id: String) : Route
    data class Streams(
        val type: String,
        val metaId: String,
        val videoId: String,
        val title: String,
        val videoTitle: String?,
        val poster: String?,
        val background: String?,
        val season: Int?,
        val episode: Int?,
        val resumeMs: Long,
        val upcoming: List<VideoRef>,
        val token: Long = System.nanoTime(),
    ) : Route
    data object Player : Route
}

class NavViewModel : ViewModel() {
    var stack by mutableStateOf(listOf<Route>(Route.Home))
        private set

    val route: Route get() = stack.last()

    fun selectTab(route: Route) {
        stack = listOf(route)
    }

    fun push(route: Route) {
        stack = stack + route
    }

    fun replaceTop(route: Route) {
        stack = stack.dropLast(1) + route
    }

    fun pop() {
        if (stack.size > 1) stack = stack.dropLast(1)
    }

    val showRail: Boolean
        get() = route is Route.Home ||
            route is Route.Discover ||
            route is Route.Library ||
            route is Route.Addons ||
            route is Route.Search ||
            route is Route.Settings ||
            route is Route.Profiles
}
