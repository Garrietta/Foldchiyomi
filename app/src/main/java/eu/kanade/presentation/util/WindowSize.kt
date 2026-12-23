package eu.kanade.presentation.util

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import eu.kanade.tachiyomi.util.system.hasTwoPages
import mihon.app.di.appGraph

/** True when the phone is open. Follows the phone as it's folded, without the activity having to start again. */
@Composable
@ReadOnlyComposable
fun isTabletUi(): Boolean {
    val mode = LocalContext.current.appGraph.uiPreferences.tabletUiMode.get()
    return LocalConfiguration.current.hasTwoPages(mode)
}
