package eu.kanade.tachiyomi.ui.updates

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.graphics.res.animatedVectorResource
import androidx.compose.animation.graphics.res.rememberAnimatedVectorPainter
import androidx.compose.animation.graphics.vector.AnimatedImageVector
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.SnackbarHost
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.Navigator
import cafe.adriel.voyager.navigator.currentOrThrow
import cafe.adriel.voyager.navigator.tab.LocalTabNavigator
import cafe.adriel.voyager.navigator.tab.TabOptions
import dev.zacsweers.metrox.viewmodel.metroViewModel
import eu.kanade.presentation.components.NavigatorAdaptiveSheet
import eu.kanade.presentation.components.spineShadow
import eu.kanade.presentation.components.spreadPage
import eu.kanade.presentation.design.Motion
import eu.kanade.presentation.home.HomeDockSpace
import eu.kanade.presentation.scene.Ledge
import eu.kanade.presentation.scene.PaperTheme
import eu.kanade.presentation.scene.SystemBarIconsEffect
import eu.kanade.presentation.updates.NewIssuesWall
import eu.kanade.presentation.updates.UpdatesDeleteConfirmationDialog
import eu.kanade.presentation.updates.UpdatesFilterDialog
import eu.kanade.presentation.util.Tab
import eu.kanade.presentation.util.isTabletUi
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.ui.download.DownloadQueueScreen
import eu.kanade.tachiyomi.ui.hand.HeldComic
import eu.kanade.tachiyomi.ui.hand.HeldComicPage
import eu.kanade.tachiyomi.ui.hand.HeldComicViewModel
import eu.kanade.tachiyomi.ui.home.HomeScreen
import eu.kanade.tachiyomi.ui.main.MainActivity
import eu.kanade.tachiyomi.ui.manga.MangaScreen
import eu.kanade.tachiyomi.ui.manga.track.TrackInfoDialogHomeScreen
import eu.kanade.tachiyomi.ui.updates.UpdatesViewModel.Event
import kotlinx.coroutines.flow.collectLatest
import mihon.feature.upcoming.UpcomingScreen
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.domain.manga.model.Manga
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource

data object UpdatesTab : Tab {

    override val options: TabOptions
        @Composable
        get() {
            val isSelected = LocalTabNavigator.current.current.key == key
            val image = AnimatedImageVector.animatedVectorResource(R.drawable.anim_updates_enter)
            return TabOptions(
                index = 1u,
                title = stringResource(MR.strings.label_recent_updates),
                icon = rememberAnimatedVectorPainter(image, isSelected),
            )
        }

    override suspend fun onReselect(navigator: Navigator) {
        navigator.push(DownloadQueueScreen)
    }

    @Composable
    override fun Content() {
        val context = LocalContext.current
        val navigator = LocalNavigator.currentOrThrow
        val viewModel = metroViewModel<UpdatesViewModel>()
        val settingsViewModel = metroViewModel<UpdatesSettingsViewModel>()
        val state by viewModel.state.collectAsStateWithLifecycle()

        val tabletUi = isTabletUi()

        val heldViewModel = metroViewModel<HeldComicViewModel>()
        val held by heldViewModel.held.collectAsStateWithLifecycle()
        val pickedId by heldViewModel.pickedId.collectAsStateWithLifecycle()
        var tracking by remember { mutableStateOf<Manga?>(null) }

        // The first page has the newest issue on it that hasn't been read
        LaunchedEffect(state.days) {
            val stacks = state.days.asSequence().flatMap { it.stacks }
            val stack = stacks.firstOrNull { !it.isRead } ?: stacks.firstOrNull()
            heldViewModel.suggest(stack?.mangaId, stack?.next?.chapterId)
        }

        val isHeldUp = !tabletUi && pickedId != null
        BackHandler(enabled = isHeldUp, onBack = heldViewModel::putBack)

        val handPage: @Composable (HeldComic?, Boolean, Modifier) -> Unit = { comic, fillsScreen, modifier ->
            HeldComicPage(
                held = comic,
                viewModel = heldViewModel,
                ledge = Ledge.Store,
                fillsScreen = fillsScreen,
                onOpen = { navigator.push(MangaScreen(it.id, opensFromCover = true)) },
                onTrack = { tracking = it },
                modifier = modifier,
                onBack = heldViewModel::putBack.takeIf { fillsScreen },
                emptyTitle = if (state.isLoading) "" else stringResource(MR.strings.held_nothing),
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
                                .spreadPage()
                                .spineShadow(atEnd = true),
                        )
                    }
                    NewIssuesWall(
                        state = state,
                        lastUpdated = viewModel.lastUpdated,
                        heldId = held?.next?.id.takeIf { tabletUi || pickedId != null },
                        onClick = { heldViewModel.pick(it.mangaId, it.next.chapterId) },
                        onSelect = { stack, selected -> viewModel.setSelection(stack.issues, selected) },
                        onSelectAll = viewModel::toggleAllSelection,
                        onInvertSelection = viewModel::invertSelection,
                        onRefresh = viewModel::updateLibrary,
                        onFilter = viewModel::showFilterDialog,
                        onCalendar = { navigator.push(UpcomingScreen()) },
                        onBookmark = viewModel::bookmarkUpdates,
                        onMarkAsRead = viewModel::markUpdatesRead,
                        onDownload = viewModel::downloadChapters,
                        onDelete = viewModel::showConfirmDeleteChapters,
                        modifier = Modifier
                            .weight(1f)
                            .then(if (tabletUi) Modifier.spineShadow(atEnd = false) else Modifier),
                    )
                }

                // On the cover screen the comic is held up in front of the wall
                var lastHeld by remember { mutableStateOf<HeldComic?>(null) }
                LaunchedEffect(held, pickedId) {
                    if (pickedId != null && held?.manga?.id == pickedId) lastHeld = held
                }
                AnimatedVisibility(
                    visible = isHeldUp && lastHeld != null,
                    enter = fadeIn(Motion.fade()),
                    exit = fadeOut(Motion.fade()),
                ) {
                    handPage(lastHeld, true, Modifier.pointerInput(Unit) {})
                }

                SnackbarHost(
                    hostState = viewModel.snackbarHostState,
                    modifier = if (tabletUi || isHeldUp) {
                        // Clear of the buttons under the comic
                        Modifier
                            .align(Alignment.TopStart)
                            .then(if (tabletUi) Modifier.spreadPage() else Modifier.fillMaxWidth())
                            .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Top))
                    } else {
                        Modifier
                            .align(Alignment.BottomCenter)
                            .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Bottom))
                            .padding(bottom = HomeDockSpace)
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

        val onDismissDialog = { viewModel.setDialog(null) }
        when (val dialog = state.dialog) {
            is UpdatesViewModel.Dialog.DeleteConfirmation -> {
                UpdatesDeleteConfirmationDialog(
                    onDismissRequest = onDismissDialog,
                    onConfirm = { viewModel.deleteChapters(dialog.toDelete) },
                )
            }
            is UpdatesViewModel.Dialog.FilterSheet -> {
                UpdatesFilterDialog(
                    onDismissRequest = onDismissDialog,
                    viewModel = settingsViewModel,
                )
            }
            null -> {}
        }

        LaunchedEffect(Unit) {
            viewModel.events.collectLatest { event ->
                when (event) {
                    Event.InternalError -> viewModel.snackbarHostState.showSnackbar(
                        context.stringResource(MR.strings.internal_error),
                    )
                    is Event.LibraryUpdateTriggered -> {
                        val msg = if (event.started) {
                            MR.strings.updating_library
                        } else {
                            MR.strings.update_already_running
                        }
                        viewModel.snackbarHostState.showSnackbar(context.stringResource(msg))
                    }
                }
            }
        }

        LaunchedEffect(state.selectionMode, isHeldUp) {
            HomeScreen.showBottomNav(!state.selectionMode && !isHeldUp)
        }

        LaunchedEffect(state.isLoading) {
            if (!state.isLoading) {
                (context as? MainActivity)?.ready = true
            }
        }
        DisposableEffect(Unit) {
            viewModel.resetNewUpdatesCount()

            onDispose {
                viewModel.resetNewUpdatesCount()
            }
        }
    }
}
