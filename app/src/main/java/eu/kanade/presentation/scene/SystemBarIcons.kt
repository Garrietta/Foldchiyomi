package eu.kanade.presentation.scene

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateListOf

/**
 * Which way round the status and navigation bar icons go on the screens that don't follow the app's theme. The screen
 * that came last decides, so that one screen can slide over another without the icons flickering.
 */
object SystemBarIcons {

    internal class Request(val dark: Boolean)

    internal val requests = mutableStateListOf<Request>()

    /** Null when the current screen follows the theme. */
    val dark: Boolean?
        get() = requests.lastOrNull()?.dark
}

@Composable
fun SystemBarIconsEffect(dark: Boolean) {
    DisposableEffect(dark) {
        val request = SystemBarIcons.Request(dark)
        SystemBarIcons.requests += request
        onDispose { SystemBarIcons.requests -= request }
    }
}
