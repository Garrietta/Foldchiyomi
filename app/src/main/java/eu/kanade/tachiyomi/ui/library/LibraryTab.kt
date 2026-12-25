package eu.kanade.tachiyomi.ui.library

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.graphics.res.animatedVectorResource
import androidx.compose.animation.graphics.res.rememberAnimatedVectorPainter
import androidx.compose.animation.graphics.vector.AnimatedImageVector
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastAll
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.Navigator
import cafe.adriel.voyager.navigator.currentOrThrow
import cafe.adriel.voyager.navigator.tab.LocalTabNavigator
import cafe.adriel.voyager.navigator.tab.TabOptions
import dev.zacsweers.metrox.viewmodel.metroViewModel
import eu.kanade.presentation.category.components.ChangeCategoryDialog
import eu.kanade.presentation.components.LocalOnSpreadPage
import eu.kanade.presentation.components.NavigatorAdaptiveSheet
import eu.kanade.presentation.components.spineShadow
import eu.kanade.presentation.components.spreadPage
import eu.kanade.presentation.library.DeleteLibraryMangaDialog
import eu.kanade.presentation.library.LibrarySettingsDialog
import eu.kanade.presentation.library.components.LibraryBookcase
import eu.kanade.presentation.library.components.LibraryContent
import eu.kanade.presentation.library.components.LibraryToolbar
import eu.kanade.presentation.library.components.LibraryToolbarTitle
import eu.kanade.presentation.library.components.LocalComicsGuide
import eu.kanade.presentation.library.components.OnShelves
import eu.kanade.presentation.library.components.comicBoxOf
import eu.kanade.presentation.manga.components.LibraryBottomActionMenu
import eu.kanade.presentation.more.onboarding.GETTING_STARTED_URL
import eu.kanade.presentation.scene.Ledge
import eu.kanade.presentation.scene.SystemBarIconsEffect
import eu.kanade.presentation.scene.WoodTheme
import eu.kanade.presentation.util.Tab
import eu.kanade.presentation.util.isTabletUi
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.gemini.GeminiLibrarySorter
import eu.kanade.tachiyomi.data.gemini.isAboutKey
import eu.kanade.tachiyomi.data.gemini.message
import eu.kanade.tachiyomi.data.library.LibraryUpdateJob
import eu.kanade.tachiyomi.ui.browse.source.browse.BrowseSourceScreen
import eu.kanade.tachiyomi.ui.browse.source.browse.BrowseSourceViewModel.Listing
import eu.kanade.tachiyomi.ui.browse.source.globalsearch.GlobalSearchScreen
import eu.kanade.tachiyomi.ui.category.CategoryScreen
import eu.kanade.tachiyomi.ui.hand.HeldComic
import eu.kanade.tachiyomi.ui.hand.HeldComicPage
import eu.kanade.tachiyomi.ui.hand.HeldComicViewModel
import eu.kanade.tachiyomi.ui.home.HomeScreen
import eu.kanade.tachiyomi.ui.main.MainActivity
import eu.kanade.tachiyomi.ui.manga.MangaScreen
import eu.kanade.tachiyomi.ui.manga.track.TrackInfoDialogHomeScreen
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import eu.kanade.tachiyomi.ui.setting.SettingsScreen
import eu.kanade.tachiyomi.ui.webview.WebViewActivity
import eu.kanade.tachiyomi.util.system.workManager
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import mihon.app.di.appGraph
import mihon.feature.migration.config.MigrationConfigScreen
import tachiyomi.core.common.i18n.pluralStringResource
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.lang.launchIO
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.domain.manga.model.Manga
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.LocalFloatingBarSpace
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.LoadingScreen
import tachiyomi.presentation.core.util.collectAsState
import tachiyomi.source.local.LocalSource
import tachiyomi.source.local.isLocal

data object LibraryTab : Tab {

    override val options: TabOptions
        @Composable
        get() {
            val isSelected = LocalTabNavigator.current.current.key == key
            val image = AnimatedImageVector.animatedVectorResource(R.drawable.anim_library_enter)
            return TabOptions(
                index = 0u,
                title = stringResource(MR.strings.label_library),
                icon = rememberAnimatedVectorPainter(image, isSelected),
            )
        }

    override suspend fun onReselect(navigator: Navigator) {
        requestOpenSettingsSheet()
    }

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val haptic = LocalHapticFeedback.current

        val viewModel = metroViewModel<LibraryViewModel>()
        val settingsViewModel = metroViewModel<LibrarySettingsViewModel>()
        val state by viewModel.state.collectAsStateWithLifecycle()

        val isBeingSorted by viewModel.isBeingSorted.collectAsStateWithLifecycle()

        val snackbarHostState = remember { SnackbarHostState() }

        val onClickRefresh: (Category?) -> Boolean = { category ->
            val started = LibraryUpdateJob.startNow(context.workManager, category)
            scope.launch {
                val msgRes = when {
                    !started -> MR.strings.update_already_running
                    category != null -> MR.strings.updating_category
                    else -> MR.strings.updating_library
                }
                snackbarHostState.showSnackbar(context.stringResource(msgRes))
            }
            started
        }

        val heldViewModel = metroViewModel<HeldComicViewModel>()
        val held by heldViewModel.held.collectAsStateWithLifecycle()
        val pickedId by heldViewModel.pickedId.collectAsStateWithLifecycle()
        val onPile by heldViewModel.onPile.collectAsStateWithLifecycle()
        var tracking by remember { mutableStateOf<Manga?>(null) }

        val showBookshelf by remember { context.appGraph.libraryPreferences.showBookshelf }.collectAsState()
        val tabletUi = isTabletUi()

        // The first page is never left empty while there's something to put there
        val favorites = state.libraryData.favoritesById
        LaunchedEffect(onPile, favorites, state.searchQuery, state.hasActiveFilters) {
            if (state.isLoading || !state.searchQuery.isNullOrEmpty() || state.hasActiveFilters) return@LaunchedEffect
            heldViewModel.suggest(
                onPile.firstOrNull { it in favorites }
                    ?: favorites.values.maxByOrNull { it.libraryManga.manga.favoriteAt ?: 0L }?.id,
            )
            // Taken out of the library while in hand
            if (pickedId != null && pickedId !in favorites) heldViewModel.putBack()
        }

        // On the bookcase every category is a box, and one of them can be open. A search looks in all of them
        val isSearching = !state.searchQuery.isNullOrEmpty()
        var openBoxId by rememberSaveable { mutableStateOf<Long?>(null) }
        val boxes = remember(state.libraryData, state.displayedCategories, showBookshelf) {
            if (!showBookshelf || state.displayedCategories.all { it.isSystemCategory }) {
                emptyList()
            } else {
                state.displayedCategories
                    // What still has to be sorted comes after everything that has been
                    .sortedBy { it.isSystemCategory }
                    .map { comicBoxOf(it, state.getItemsForCategory(it)) }
            }
        }
        val openBox = boxes.find { it.id == openBoxId }.takeIf { !isSearching }
        val showsBoxes = boxes.isNotEmpty() && openBox == null && !isSearching
        val shownItems = remember(state.libraryData, state.activeCategory, openBox?.id, showBookshelf) {
            when {
                openBox != null -> state.getItemsForCategory(openBox.category)
                showBookshelf -> state.getAllItems()
                else -> state.activeCategory?.let(state::getItemsForCategory).orEmpty()
            }
        }
        val shownCategory = if (showBookshelf) openBox?.category else state.activeCategory

        val hasNothing = !state.isLoading && state.isLibraryEmpty &&
            state.searchQuery.isNullOrEmpty() && !state.hasActiveFilters
        val handPage: @Composable (HeldComic?, Boolean, Modifier) -> Unit = { comic, fillsScreen, modifier ->
            HeldComicPage(
                held = comic,
                viewModel = heldViewModel,
                ledge = Ledge.Bookcase,
                fillsScreen = fillsScreen,
                onOpen = { navigator.push(MangaScreen(it.id, opensFromCover = true)) },
                onTrack = { tracking = it },
                modifier = modifier,
                onBack = heldViewModel::putBack.takeIf { fillsScreen },
                onCategories = { manga: Manga -> viewModel.openChangeCategoryDialog(listOf(manga)) }
                    .takeIf { state.libraryData.categories.any { !it.isSystemCategory } },
                onRemove = { viewModel.openDeleteMangaDialog(listOf(it)) },
                emptyTitle = if (hasNothing) stringResource(MR.strings.held_nothing) else "",
                emptyMessage = if (hasNothing) stringResource(MR.strings.held_nothing_library) else null,
            )
        }

        val shelfPage: @Composable () -> Unit = {
            Scaffold(
                topBar = { scrollBehavior ->
                    val title = if (showBookshelf) {
                        LibraryToolbarTitle(
                            text = openBox?.name ?: stringResource(MR.strings.label_library),
                            numberOfManga = shownItems.size.takeIf { state.showMangaCount },
                        )
                    } else {
                        state.getToolbarTitle(
                            defaultTitle = stringResource(MR.strings.label_library),
                            defaultCategoryTitle = stringResource(MR.strings.label_default),
                            page = state.coercedActiveCategoryIndex,
                        )
                    }
                    LibraryToolbar(
                        hasActiveFilters = state.hasActiveFilters,
                        selectedCount = state.selection.size,
                        title = title,
                        onClickUnselectAll = viewModel::clearSelection,
                        onClickSelectAll = { viewModel.selectAll(shownItems) },
                        onClickInvertSelection = { viewModel.invertSelection(shownItems) },
                        onClickFilter = viewModel::showSettingsDialog,
                        onClickRefresh = shownCategory?.let { { onClickRefresh(it) } },
                        onClickGlobalUpdate = { onClickRefresh(null) },
                        onClickOpenRandomManga = {
                            scope.launch {
                                val randomItem = shownItems.randomOrNull()
                                if (randomItem != null) {
                                    navigator.push(MangaScreen(randomItem.libraryManga.manga.id))
                                } else {
                                    snackbarHostState.showSnackbar(
                                        context.stringResource(MR.strings.information_no_entries_found),
                                    )
                                }
                            }
                        },
                        onClickSortWithGemini = {
                            if (viewModel.hasGeminiKey) {
                                viewModel.sortWithGemini()
                            } else {
                                navigator.push(SettingsScreen(SettingsScreen.Destination.Library))
                            }
                        },
                        isBeingSorted = isBeingSorted,
                        searchQuery = state.searchQuery,
                        onSearchQueryChange = viewModel::search,
                        // For scroll overlay when no tab
                        scrollBehavior = scrollBehavior.takeIf { !state.showCategoryTabs && !showBookshelf },
                        isOnBookcase = showBookshelf,
                        navigateUp = { openBoxId = null }.takeIf { openBox != null },
                    )
                },
                bottomBar = {
                    LibraryBottomActionMenu(
                        visible = state.selectionMode,
                        onChangeCategoryClicked = viewModel::openChangeCategoryDialog,
                        onMarkAsReadClicked = { viewModel.markReadSelection(true) },
                        onMarkAsUnreadClicked = { viewModel.markReadSelection(false) },
                        onDownloadClicked = viewModel::performDownloadAction
                            .takeIf { state.selectedManga.fastAll { !it.isLocal() } },
                        onDeleteClicked = viewModel::openDeleteMangaDialog,
                        onMigrateClicked = {
                            val selection = state.selection
                            viewModel.clearSelection()
                            navigator.push(MigrationConfigScreen(selection))
                        },
                    )
                },
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            ) { contentPadding ->
                when {
                    state.isLoading -> {
                        LoadingScreen(Modifier.padding(contentPadding))
                    }
                    state.searchQuery.isNullOrEmpty() && !state.hasActiveFilters && state.isLibraryEmpty -> {
                        val handler = LocalUriHandler.current
                        LocalComicsGuide(
                            onOpenStorageSettings = {
                                navigator.push(SettingsScreen(SettingsScreen.Destination.DataAndStorage))
                            },
                            onOpenLocalSource = {
                                navigator.push(BrowseSourceScreen(LocalSource.ID, Listing.Popular.query))
                            },
                            onOpenGettingStarted = { handler.openUri(GETTING_STARTED_URL) },
                            modifier = Modifier.padding(contentPadding),
                        )
                    }
                    showBookshelf -> {
                        LibraryBookcase(
                            onShelves = if (showsBoxes) {
                                // One that nothing in it gets through the filters is no use here
                                OnShelves.Boxes(boxes.filter { !state.hasActiveFilters || it.count > 0 })
                            } else {
                                OnShelves.Comics(shownItems, boxId = openBox?.id)
                            },
                            // Only a comic that can be seen in hand is missing from its place
                            heldId = held?.manga?.id.takeIf { tabletUi || pickedId != null },
                            selection = state.selection,
                            searchQuery = state.searchQuery,
                            hasActiveFilters = state.hasActiveFilters,
                            contentPadding = contentPadding,
                            onOpenBox = { box ->
                                viewModel.updateActiveCategoryIndex(state.displayedCategories.indexOf(box.category))
                                openBoxId = box.id
                            },
                            onClickManga = { manga ->
                                if (state.selectionMode) {
                                    viewModel.toggleSelection(openBox?.category ?: state.categoryOf(manga), manga)
                                } else {
                                    heldViewModel.pick(manga.id)
                                }
                            },
                            onLongClickManga = { manga ->
                                viewModel.toggleRangeSelection(openBox?.category ?: state.categoryOf(manga), manga)
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            },
                            onRefresh = { onClickRefresh(shownCategory) },
                            onGlobalSearchClicked = {
                                navigator.push(GlobalSearchScreen(viewModel.state.value.searchQuery ?: ""))
                            },
                        )
                    }
                    else -> {
                        LibraryContent(
                            categories = state.displayedCategories,
                            searchQuery = state.searchQuery,
                            selection = state.selection,
                            contentPadding = contentPadding,
                            currentPage = state.coercedActiveCategoryIndex,
                            hasActiveFilters = state.hasActiveFilters,
                            showPageTabs = state.showCategoryTabs || !state.searchQuery.isNullOrEmpty(),
                            onChangeCurrentPage = viewModel::updateActiveCategoryIndex,
                            onClickManga = heldViewModel::pick,
                            onContinueReadingClicked = { it: LibraryManga ->
                                scope.launchIO {
                                    val chapter = viewModel.getNextUnreadChapter(it.manga)
                                    if (chapter != null) {
                                        context.startActivity(
                                            ReaderActivity.newIntent(context, chapter.mangaId, chapter.id),
                                        )
                                    } else {
                                        snackbarHostState.showSnackbar(
                                            context.stringResource(MR.strings.no_next_chapter),
                                        )
                                    }
                                }
                                Unit
                            }.takeIf { state.showMangaContinueButton },
                            onToggleSelection = viewModel::toggleSelection,
                            onToggleRangeSelection = { category, manga ->
                                viewModel.toggleRangeSelection(category, manga)
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            },
                            onRefresh = { onClickRefresh(state.activeCategory) },
                            onGlobalSearchClicked = {
                                navigator.push(GlobalSearchScreen(viewModel.state.value.searchQuery ?: ""))
                            },
                            getItemCountForCategory = { state.getItemCountForCategory(it) },
                            getDisplayMode = { viewModel.getDisplayMode() },
                            getColumnsForOrientation = { viewModel.getColumnsForOrientation(it) },
                            getItemsForCategory = { state.getItemsForCategory(it) },
                        )
                    }
                }
            }
        }

        if (showBookshelf) SystemBarIconsEffect(dark = false)

        Box {
            Row {
                if (tabletUi) {
                    handPage(held, false, Modifier.spreadPage().spineShadow(atEnd = true))
                }
                CompositionLocalProvider(
                    LocalOnSpreadPage provides tabletUi,
                    // The pill is on the other page
                    LocalFloatingBarSpace provides if (tabletUi) 0.dp else LocalFloatingBarSpace.current,
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .then(if (tabletUi) Modifier.spineShadow(atEnd = false) else Modifier),
                    ) {
                        if (showBookshelf) WoodTheme { shelfPage() } else shelfPage()
                    }
                }
            }

            // On the cover screen the comic is held up in front of the shelf
            var lastHeld by remember { mutableStateOf<HeldComic?>(null) }
            LaunchedEffect(held, pickedId) {
                if (pickedId != null && held?.manga?.id == pickedId) lastHeld = held
            }
            AnimatedVisibility(
                visible = !tabletUi && pickedId != null && lastHeld != null && !state.selectionMode,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(180)),
            ) {
                SystemBarIconsEffect(dark = false)
                handPage(lastHeld, true, Modifier.pointerInput(Unit) {})
            }
        }

        val onDismissRequest = viewModel::closeDialog
        when (val dialog = state.dialog) {
            is LibraryViewModel.Dialog.SettingsSheet -> run {
                LibrarySettingsDialog(
                    onDismissRequest = onDismissRequest,
                    viewModel = settingsViewModel,
                    category = shownCategory,
                )
            }
            is LibraryViewModel.Dialog.ChangeCategory -> {
                ChangeCategoryDialog(
                    initialSelection = dialog.initialSelection,
                    onDismissRequest = onDismissRequest,
                    onEditCategories = {
                        viewModel.clearSelection()
                        navigator.push(CategoryScreen())
                    },
                    onConfirm = { include, exclude ->
                        viewModel.clearSelection()
                        viewModel.setMangaCategories(dialog.manga, include, exclude)
                    },
                )
            }
            is LibraryViewModel.Dialog.DeleteManga -> {
                DeleteLibraryMangaDialog(
                    containsLocalManga = dialog.manga.any(Manga::isLocal),
                    onDismissRequest = onDismissRequest,
                    onConfirm = { deleteManga, deleteChapter ->
                        viewModel.removeMangas(dialog.manga, deleteManga, deleteChapter)
                        viewModel.clearSelection()
                    },
                )
            }
            null -> {}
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

        val isHeldUp = !tabletUi && pickedId != null
        BackHandler(enabled = state.selectionMode || isHeldUp || state.searchQuery != null || openBox != null) {
            when {
                state.selectionMode -> viewModel.clearSelection()
                isHeldUp -> heldViewModel.putBack()
                state.searchQuery != null -> viewModel.search(null)
                openBox != null -> openBoxId = null
            }
        }

        LaunchedEffect(state.selectionMode, state.dialog, isHeldUp) {
            HomeScreen.showBottomNav(!state.selectionMode && !isHeldUp)
        }

        LaunchedEffect(state.isLoading) {
            if (!state.isLoading) {
                (context as? MainActivity)?.ready = true
            }
        }

        LaunchedEffect(Unit) {
            viewModel.siteCheckNews.filterNotNull().collect { check ->
                viewModel.acknowledge(check)
                val result = snackbarHostState.showSnackbar(
                    message = context.stringResource(MR.strings.site_check_title, check.sourceName) + ". " +
                        context.pluralStringResource(
                            MR.plurals.site_check_waiting,
                            check.comics.size,
                            check.comics.size,
                        ),
                    actionLabel = context.stringResource(MR.strings.site_check_open),
                    withDismissAction = true,
                    duration = SnackbarDuration.Long,
                )
                if (result == SnackbarResult.ActionPerformed) {
                    context.startActivity(WebViewActivity.newSiteCheckIntent(context, check))
                }
            }
        }

        LaunchedEffect(Unit) {
            viewModel.sortingNews.filterNotNull().collect { news ->
                viewModel.acknowledge(news)
                val result = snackbarHostState.showSnackbar(
                    message = news.message(context),
                    actionLabel = when (news) {
                        is GeminiLibrarySorter.News.Sorted -> context.stringResource(MR.strings.action_undo)
                        is GeminiLibrarySorter.News.Failed -> {
                            if (news.isAboutKey) {
                                context.stringResource(MR.strings.action_settings)
                            } else {
                                context.stringResource(MR.strings.action_retry)
                                    .takeIf { news.isAboutWholeLibrary && !news.goesOn }
                            }
                        }
                        GeminiLibrarySorter.News.Undone -> null
                    },
                    withDismissAction = news is GeminiLibrarySorter.News.Failed,
                    duration = if (news is GeminiLibrarySorter.News.Undone) {
                        SnackbarDuration.Short
                    } else {
                        SnackbarDuration.Long
                    },
                )
                if (result != SnackbarResult.ActionPerformed) return@collect
                when (news) {
                    is GeminiLibrarySorter.News.Sorted -> viewModel.undoSorting()
                    is GeminiLibrarySorter.News.Failed -> {
                        if (news.isAboutKey) {
                            navigator.push(SettingsScreen(SettingsScreen.Destination.Library))
                        } else {
                            viewModel.sortWithGemini()
                        }
                    }
                    GeminiLibrarySorter.News.Undone -> {}
                }
            }
        }

        LaunchedEffect(Unit) {
            launch { queryEvent.receiveAsFlow().collect(viewModel::search) }
            launch {
                // Back to the boxes first, like the back button
                requestSettingsSheetEvent.receiveAsFlow().collectLatest {
                    if (openBoxId != null) openBoxId = null else viewModel.showSettingsDialog()
                }
            }
        }
    }

    // For invoking search from other screen
    private val queryEvent = Channel<String>()
    suspend fun search(query: String) = queryEvent.send(query)

    // For opening settings sheet in LibraryController
    private val requestSettingsSheetEvent = Channel<Unit>()
    private suspend fun requestOpenSettingsSheet() = requestSettingsSheetEvent.send(Unit)
}
