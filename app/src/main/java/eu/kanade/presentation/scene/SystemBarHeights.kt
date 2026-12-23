package eu.kanade.presentation.scene

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** True while one of the app's banners sits between the status bar and the page. */
val LocalStatusBarCovered = compositionLocalOf { false }

/** How far down a page has to start to stay clear of the status bar. */
@Composable
fun statusBarHeight(): Dp {
    if (LocalStatusBarCovered.current) return 0.dp
    val density = LocalDensity.current
    return with(density) { WindowInsets.statusBars.getTop(density).toDp() }
}

@Composable
fun navigationBarHeight(): Dp {
    val density = LocalDensity.current
    return with(density) { WindowInsets.navigationBars.getBottom(density).toDp() }
}
