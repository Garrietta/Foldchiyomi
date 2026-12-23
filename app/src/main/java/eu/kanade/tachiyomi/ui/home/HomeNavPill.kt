package eu.kanade.tachiyomi.ui.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import dev.icerock.moko.resources.PluralsResource
import dev.icerock.moko.resources.StringResource
import eu.kanade.presentation.scene.NavPill
import eu.kanade.presentation.scene.NavPillItem
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import mihon.app.di.appGraph
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.MoreHoriz
import mihon.icons.materialsymbols.rounded.NewReleases
import mihon.icons.materialsymbols.rounded.Newsstand
import mihon.icons.materialsymbols.rounded.Storefront
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource

enum class HomePlace(internal val labelRes: StringResource) {
    Library(MR.strings.label_library),
    Stores(MR.strings.label_stores),
    NewIssues(MR.strings.label_recent_updates),
    More(MR.strings.label_more),
}

@Composable
fun HomeNavPill(
    current: HomePlace,
    onSelect: (HomePlace) -> Unit,
    isDark: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val graph = context.appGraph
    val newIssues by produceState(initialValue = 0, graph) {
        combine(
            graph.libraryPreferences.newShowUpdatesCount.changes(),
            graph.libraryPreferences.newUpdatesCount.changes(),
        ) { show, count -> if (show) count else 0 }
            .collectLatest { value = it }
    }
    val storeUpdates by produceState(initialValue = 0, graph) {
        graph.sourcePreferences.extensionUpdatesCount.changes().collectLatest { value = it }
    }

    NavPill(
        items = HomePlace.entries.map { place ->
            val (count, description) = when (place) {
                HomePlace.NewIssues -> newIssues to MR.plurals.notification_chapters_generic
                HomePlace.Stores -> storeUpdates to MR.plurals.update_check_notification_ext_updates
                else -> 0 to null
            }
            NavPillItem(
                label = stringResource(place.labelRes),
                icon = when (place) {
                    HomePlace.Library -> MaterialSymbols.Rounded.Newsstand
                    HomePlace.Stores -> MaterialSymbols.Rounded.Storefront
                    HomePlace.NewIssues -> MaterialSymbols.Rounded.NewReleases
                    HomePlace.More -> MaterialSymbols.Rounded.MoreHoriz
                },
                isSelected = place == current,
                onClick = { onSelect(place) },
                badge = count.takeIf { it > 0 }?.let { if (it > MAX_BADGE) "$MAX_BADGE+" else it.toString() },
                badgeDescription = description.describe(count),
            )
        },
        isDark = isDark,
        modifier = modifier,
    )
}

@Composable
private fun PluralsResource?.describe(count: Int): String? {
    if (this == null || count <= 0) return null
    return pluralStringResource(this, count, count)
}

private const val MAX_BADGE = 99
