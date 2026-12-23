package eu.kanade.tachiyomi.ui.browse.source.browse

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import dev.zacsweers.metrox.viewmodel.metroViewModel
import eu.kanade.presentation.browse.StoreSearchBar
import eu.kanade.presentation.browse.WallDisplay
import eu.kanade.presentation.browse.WallMenuItem
import eu.kanade.presentation.browse.WireWall
import eu.kanade.presentation.components.NavigatorAdaptiveSheet
import eu.kanade.presentation.components.spineShadow
import eu.kanade.presentation.components.spreadPageWidth
import eu.kanade.presentation.scene.Ledge
import eu.kanade.presentation.scene.NavPillSpace
import eu.kanade.presentation.scene.PaperTheme
import eu.kanade.presentation.scene.SystemBarIconsEffect
import eu.kanade.presentation.util.isTabletUi
import eu.kanade.tachiyomi.source.ConfigurableSource
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.ui.browse.extension.details.SourcePreferencesScreen
import eu.kanade.tachiyomi.ui.browse.source.browse.BrowseSourceViewModel.Listing
import eu.kanade.tachiyomi.ui.browse.source.globalsearch.GlobalSearchScreen
import eu.kanade.tachiyomi.ui.hand.HeldComic
import eu.kanade.tachiyomi.ui.hand.HeldComicPage
import eu.kanade.tachiyomi.ui.hand.HeldComicViewModel
import eu.kanade.tachiyomi.ui.home.HomeNavPill
import eu.kanade.tachiyomi.ui.home.HomePlace
import eu.kanade.tachiyomi.ui.home.HomeScreen
import eu.kanade.tachiyomi.ui.main.MainActivity
import eu.kanade.tachiyomi.ui.manga.MangaScreen
import eu.kanade.tachiyomi.ui.manga.track.TrackInfoDialogHomeScreen
import kotlinx.coroutines.launch
import mihon.presentation.core.util.collectAsLazyPagingItems
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.domain.manga.model.Manga
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.source.local.LocalSource

/** The inside of a store: its comics on the wall, and the one that was taken down to look at. */
@Composable
internal fun StoreWall(
    source: Source,
    state: BrowseSourceViewModel.State,
    /** What was on the wall on the way in, and is again once a search is over. */
    home: Listing,
    viewModel: BrowseSourceViewModel,
    snackbarHostState: SnackbarHostState,
    onAdd: (Manga) -> Unit,
    onLongClick: (Manga) -> Unit,
    onOpenWebPage: () -> Unit,
    onOpenHelp: () -> Unit,
    onShowGrid: () -> Unit,
) {
    val navigator = LocalNavigator.currentOrThrow
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val tabletUi = isTabletUi()

    val heldViewModel = metroViewModel<HeldComicViewModel>()
    val held by heldViewModel.held.collectAsStateWithLifecycle()
    val pickedId by heldViewModel.pickedId.collectAsStateWithLifecycle()
    var tracking by remember { mutableStateOf<Manga?>(null) }
    var adding by remember { mutableStateOf<Long?>(null) }

    val comics = viewModel.mangaPagerFlowFlow.collectAsLazyPagingItems()
    val newArrivals = viewModel.newArrivalsFlowFlow.collectAsLazyPagingItems()

    val listing = state.listing
    val isLocal = source is LocalSource
    val storeName = if (isLocal) stringResource(MR.strings.store_on_phone) else source.name

    // Something from this store is always in hand on the open phone
    LaunchedEffect(listing.query, comics.itemCount > 0) {
        if (comics.itemCount > 0) heldViewModel.suggest(comics.peek(0)?.value?.id)
    }

    val isHeldUp = !tabletUi && pickedId != null
    val isSearching = listing is Listing.Search && home !is Listing.Search
    val goBack: () -> Unit = {
        when {
            isHeldUp -> heldViewModel.putBack()
            isSearching -> {
                viewModel.resetFilters()
                viewModel.setListing(home)
            }
            else -> navigator.pop()
        }
    }
    BackHandler(enabled = isHeldUp || isSearching, onBack = goBack)

    // Adding can take a detour through a dialog, so the news waits for the comic itself to change
    val addedMessage = stringResource(MR.strings.added_to_bookshelf)
    LaunchedEffect(held?.manga?.favorite, adding) {
        val manga = held?.manga ?: return@LaunchedEffect
        if (manga.id != adding || !manga.favorite) return@LaunchedEffect
        adding = null
        scope.launch {
            val result = snackbarHostState.showSnackbar(
                message = addedMessage,
                actionLabel = context.stringResource(MR.strings.action_undo),
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) viewModel.changeMangaFavorite(manga)
        }
    }

    val handPage: @Composable (HeldComic?, Boolean, Modifier) -> Unit = { comic, fillsScreen, modifier ->
        HeldComicPage(
            held = comic,
            viewModel = heldViewModel,
            ledge = Ledge.Store,
            fillsScreen = fillsScreen,
            onOpen = { navigator.push(MangaScreen(it.id, fromSource = true, opensFromCover = true)) },
            onTrack = { tracking = it },
            modifier = modifier,
            onBack = heldViewModel::putBack.takeIf { fillsScreen },
            onAdd = {
                adding = it.id
                onAdd(it)
            },
            onRemove = { viewModel.setDialog(BrowseSourceViewModel.Dialog.RemoveManga(it)) },
        )
    }

    SystemBarIconsEffect(dark = true)

    PaperTheme {
        Box(modifier = Modifier.fillMaxSize()) {
            Row {
                if (tabletUi) {
                    handPage(
                        held,
                        false,
                        Modifier
                            .width(spreadPageWidth())
                            .spineShadow(atEnd = true),
                    )
                }
                WireWall(
                    storeName = storeName,
                    display = when (listing) {
                        Listing.Popular -> WallDisplay.Popular
                        Listing.Latest -> WallDisplay.NewArrivals
                        is Listing.Search -> WallDisplay.Search(listing.query)
                    },
                    comics = comics,
                    newArrivals = newArrivals.takeIf { listing is Listing.Popular },
                    heldId = held?.manga?.id.takeIf { tabletUi || pickedId != null },
                    onClick = {
                        heldViewModel.pick(it.id)
                        heldViewModel.fetchIfNew(it)
                    },
                    onLongClick = onLongClick,
                    onSearchAll = {
                        navigator.push(GlobalSearchScreen((listing as? Listing.Search)?.query.orEmpty()))
                    },
                    onOpenWebPage = onOpenWebPage.takeIf { !isLocal },
                    modifier = Modifier
                        .weight(1f)
                        .then(if (tabletUi) Modifier.spineShadow(atEnd = false) else Modifier),
                ) {
                    StoreSearchBar(
                        storeName = storeName,
                        query = (listing as? Listing.Search)?.query,
                        onSearch = { viewModel.search(it) },
                        onClear = {
                            if (listing is Listing.Search) {
                                viewModel.resetFilters()
                                viewModel.setListing(if (home is Listing.Search) Listing.Popular else home)
                            }
                        },
                        onBack = goBack,
                        onFilter = viewModel::openFilterSheet.takeIf { state.filters.isNotEmpty() },
                        isFiltered = listing is Listing.Search && listing.filters.isNotEmpty() &&
                            listing.query.isNullOrBlank(),
                        menu = buildList {
                            if (listing != Listing.Popular) {
                                add(
                                    WallMenuItem(stringResource(MR.strings.store_popular)) {
                                        viewModel.resetFilters()
                                        viewModel.setListing(Listing.Popular)
                                    },
                                )
                            }
                            if (source.supportsLatest && listing != Listing.Latest) {
                                add(
                                    WallMenuItem(stringResource(MR.strings.store_new_arrivals)) {
                                        viewModel.resetFilters()
                                        viewModel.setListing(Listing.Latest)
                                    },
                                )
                            }
                            add(WallMenuItem(stringResource(MR.strings.store_show_grid), onShowGrid))
                            if (isLocal) {
                                add(WallMenuItem(stringResource(MR.strings.label_help), onOpenHelp))
                            } else {
                                add(WallMenuItem(stringResource(MR.strings.store_web_page), onOpenWebPage))
                            }
                            if (source is ConfigurableSource) {
                                add(
                                    WallMenuItem(stringResource(MR.strings.action_settings)) {
                                        navigator.push(SourcePreferencesScreen(source.id))
                                    },
                                )
                            }
                        },
                    )
                }
            }

            // On the cover screen the comic is held up in front of the wall
            var lastHeld by remember { mutableStateOf<HeldComic?>(null) }
            LaunchedEffect(held, pickedId) {
                if (pickedId != null && held?.manga?.id == pickedId) lastHeld = held
            }
            AnimatedVisibility(
                visible = isHeldUp && lastHeld != null,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(180)),
            ) {
                handPage(lastHeld, true, Modifier.pointerInput(Unit) {})
            }

            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .then(if (tabletUi) Modifier.width(spreadPageWidth()) else Modifier.fillMaxWidth())
                    .windowInsetsPadding(
                        WindowInsets.systemBars.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
                    )
                    .padding(bottom = 4.dp),
                contentAlignment = Alignment.BottomCenter,
            ) {
                AnimatedVisibility(visible = !isHeldUp, enter = fadeIn(), exit = fadeOut()) {
                    HomeNavPill(
                        current = HomePlace.Stores,
                        onSelect = { place ->
                            navigator.popUntilRoot()
                            // This screen is gone by the time the tab can be opened
                            (context as? MainActivity)?.lifecycleScope?.launch { HomeScreen.openTab(place.toTab()) }
                        },
                        isDark = false,
                    )
                }
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = if (tabletUi || isHeldUp) {
                    // Clear of the buttons under the comic
                    Modifier
                        .align(Alignment.TopStart)
                        .then(if (tabletUi) Modifier.width(spreadPageWidth()) else Modifier.fillMaxWidth())
                        .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Top))
                } else {
                    Modifier
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Bottom))
                        .padding(bottom = NavPillSpace)
                },
            )
        }
    }

    tracking?.let { manga ->
        NavigatorAdaptiveSheet(
            screen = TrackInfoDialogHomeScreen(
                mangaId = manga.id,
                mangaTitle = manga.title,
                sourceId = manga.source,
            ),
            enableSwipeDismiss = { it.lastItem is TrackInfoDialogHomeScreen },
            onDismissRequest = { tracking = null },
        )
    }
}

private fun HomePlace.toTab(): HomeScreen.Tab = when (this) {
    HomePlace.Library -> HomeScreen.Tab.Library()
    HomePlace.Stores -> HomeScreen.Tab.Browse()
    HomePlace.NewIssues -> HomeScreen.Tab.Updates
    HomePlace.More -> HomeScreen.Tab.More(toDownloads = false)
}
