package app.lumina.tv.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.focus.FocusRequester
import kotlinx.coroutines.delay

/**
 * Lets the rail hand focus to whichever element the current screen wants to be entered at: the last focused
 * poster on Home, the first result on Search, and so on. Screens register through [RegisterContentEntry].
 */
class ContentFocus {
    var enter: (() -> Boolean)? = null
}

val LocalContentFocus = staticCompositionLocalOf { ContentFocus() }

/** Registers [enter] as this screen's entry point while it is composed. It must return true if it took focus. */
@Composable
fun RegisterContentEntry(enter: () -> Boolean) {
    val focus = LocalContentFocus.current
    val latest by rememberUpdatedState(enter)
    DisposableEffect(focus) {
        val mine: () -> Boolean = { latest() }
        focus.enter = mine
        onDispose { if (focus.enter === mine) focus.enter = null }
    }
}

/**
 * Requests focus once the target is attached and laid out. A requester used right after composition can fail
 * because list items or the first frame are not there yet, so this retries for about half a second.
 */
suspend fun FocusRequester.requestFocusWhenReady(attempts: Int = 12, pauseMs: Long = 45): Boolean {
    repeat(attempts) {
        if (tryRequestFocus()) return true
        delay(pauseMs)
    }
    return false
}

/**
 * Requests focus and reports whether it took. A requester that is not attached throws, and newer Compose
 * versions also return false when focus cannot move, so both count as a miss.
 */
fun FocusRequester.tryRequestFocus(): Boolean =
    runCatching { (requestFocus() as Any) != false }.getOrDefault(false)
