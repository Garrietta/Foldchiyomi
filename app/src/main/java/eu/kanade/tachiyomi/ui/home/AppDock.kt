package eu.kanade.tachiyomi.ui.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dev.icerock.moko.resources.PluralsResource
import dev.icerock.moko.resources.StringResource
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import dev.zacsweers.metrox.viewmodel.metroViewModel
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.presentation.home.DockPlace
import eu.kanade.presentation.home.HomeDock
import eu.kanade.tachiyomi.data.updater.AppUpdateChecker
import eu.kanade.tachiyomi.ui.pile.PileComic
import eu.kanade.tachiyomi.ui.pile.ReadingPile
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.WhileSubscribed
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.FiberNew
import mihon.icons.materialsymbols.rounded.MoreHoriz
import mihon.icons.materialsymbols.rounded.Newsstand
import mihon.icons.materialsymbols.rounded.Storefront
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import kotlin.time.Duration.Companion.seconds

enum class HomePlace(internal val labelRes: StringResource) {
    Library(MR.strings.label_library),
    Stores(MR.strings.label_stores),
    NewIssues(MR.strings.label_recent_updates),
    More(MR.strings.label_more),
}

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
class AppDockViewModel(
    private val readingPile: ReadingPile,
    uiPreferences: UiPreferences,
    libraryPreferences: LibraryPreferences,
    sourcePreferences: SourcePreferences,
    updateChecker: AppUpdateChecker,
) : ViewModel() {

    /** What stands next to the places. Null until that's known. */
    val comics: StateFlow<List<PileComic>?> = uiPreferences.showPileInDock.changes()
        .flatMapLatest { isShown -> if (isShown) readingPile.comics else flowOf(emptyList()) }
        .whileSeen(if (uiPreferences.showPileInDock.get()) null else emptyList())

    val explainsPile: StateFlow<Boolean> = readingPile.hasBeenExplained.changes().map { !it }.whileSeen(false)

    val newIssues: StateFlow<Int> = combine(
        libraryPreferences.newShowUpdatesCount.changes(),
        libraryPreferences.newUpdatesCount.changes(),
    ) { shows, count -> if (shows) count else 0 }
        .whileSeen(0)

    val storeUpdates: StateFlow<Int> = sourcePreferences.extensionUpdatesCount.changes().whileSeen(0)

    val hasNewVersion: StateFlow<Boolean> = updateChecker.available.map { it != null }.whileSeen(false)

    fun onPileExplained() {
        readingPile.hasBeenExplained.set(true)
    }

    private fun <T> Flow<T>.whileSeen(initial: T): StateFlow<T> {
        return stateIn(viewModelScope, SharingStarted.WhileSubscribed(5.seconds), initial)
    }
}

/** The dock with everything in it that the app has to tell. Give it the page it belongs on as its size. */
@Composable
fun AppDock(
    current: HomePlace,
    onSelect: (HomePlace) -> Unit,
    isDark: Boolean,
    modifier: Modifier = Modifier,
    isVisible: Boolean = true,
) {
    val context = LocalContext.current
    val viewModel = metroViewModel<AppDockViewModel>()
    val comics by viewModel.comics.collectAsStateWithLifecycle()
    val explainsPile by viewModel.explainsPile.collectAsStateWithLifecycle()
    val newIssues by viewModel.newIssues.collectAsStateWithLifecycle()
    val storeUpdates by viewModel.storeUpdates.collectAsStateWithLifecycle()
    val hasNewVersion by viewModel.hasNewVersion.collectAsStateWithLifecycle()

    HomeDock(
        places = HomePlace.entries.map { place ->
            val (count, description) = when (place) {
                HomePlace.Library -> 0 to null
                HomePlace.Stores -> {
                    storeUpdates to MR.plurals.update_check_notification_ext_updates.describe(storeUpdates)
                }
                HomePlace.NewIssues -> newIssues to MR.plurals.notification_chapters_generic.describe(newIssues)
                HomePlace.More -> {
                    val newVersion = stringResource(MR.strings.update_check_notification_update_available)
                    0 to newVersion.takeIf { hasNewVersion }
                }
            }
            DockPlace(
                label = stringResource(place.labelRes),
                icon = when (place) {
                    HomePlace.Library -> MaterialSymbols.Rounded.Newsstand
                    HomePlace.Stores -> MaterialSymbols.Rounded.Storefront
                    HomePlace.NewIssues -> MaterialSymbols.Rounded.FiberNew
                    HomePlace.More -> MaterialSymbols.Rounded.MoreHoriz
                },
                isSelected = place == current,
                onClick = { onSelect(place) },
                badge = when {
                    count > MAX_BADGE -> "$MAX_BADGE+"
                    count > 0 -> count.toString()
                    // There's something, but not a number of it
                    description != null -> ""
                    else -> null
                },
                badgeDescription = description,
            )
        },
        comics = comics,
        onRead = { comic ->
            context.startActivity(ReaderActivity.newIntent(context, comic.mangaId, comic.issue.id))
        },
        isDark = isDark,
        modifier = modifier,
        isVisible = isVisible,
        explainsPile = explainsPile,
        onExplained = viewModel::onPileExplained,
    )
}

@Composable
private fun PluralsResource.describe(count: Int): String? {
    return if (count > 0) pluralStringResource(this, count, count) else null
}

private const val MAX_BADGE = 99
