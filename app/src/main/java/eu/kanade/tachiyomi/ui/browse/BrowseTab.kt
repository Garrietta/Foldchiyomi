package eu.kanade.tachiyomi.ui.browse

import androidx.compose.animation.graphics.res.animatedVectorResource
import androidx.compose.animation.graphics.res.rememberAnimatedVectorPainter
import androidx.compose.animation.graphics.vector.AnimatedImageVector
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.Navigator
import cafe.adriel.voyager.navigator.currentOrThrow
import cafe.adriel.voyager.navigator.tab.LocalTabNavigator
import cafe.adriel.voyager.navigator.tab.TabOptions
import dev.zacsweers.metrox.viewmodel.metroViewModel
import eu.kanade.presentation.browse.SourceOptionsDialog
import eu.kanade.presentation.browse.StorePage
import eu.kanade.presentation.browse.StoreStreet
import eu.kanade.presentation.browse.StreetSelection
import eu.kanade.presentation.components.spineShadow
import eu.kanade.presentation.components.spreadPageWidth
import eu.kanade.presentation.scene.PaperTheme
import eu.kanade.presentation.scene.SystemBarIconsEffect
import eu.kanade.presentation.scene.navigationBarHeight
import eu.kanade.presentation.util.Tab
import eu.kanade.presentation.util.isTabletUi
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.ui.browse.extension.details.SourcePreferencesScreen
import eu.kanade.tachiyomi.ui.browse.source.SourcesFilterScreen
import eu.kanade.tachiyomi.ui.browse.source.browse.BrowseSourceScreen
import eu.kanade.tachiyomi.ui.browse.source.browse.BrowseSourceViewModel.Listing
import eu.kanade.tachiyomi.ui.browse.source.globalsearch.GlobalSearchScreen
import eu.kanade.tachiyomi.ui.browse.store.Store
import eu.kanade.tachiyomi.ui.browse.store.StoresViewModel
import eu.kanade.tachiyomi.ui.main.MainActivity
import eu.kanade.tachiyomi.ui.webview.WebViewScreen
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.LocalFloatingBarSpace
import tachiyomi.presentation.core.i18n.stringResource

data object BrowseTab : Tab {

    override val options: TabOptions
        @Composable
        get() {
            val isSelected = LocalTabNavigator.current.current.key == key
            val image = AnimatedImageVector.animatedVectorResource(R.drawable.anim_browse_enter)
            return TabOptions(
                index = 3u,
                title = stringResource(MR.strings.label_stores),
                icon = rememberAnimatedVectorPainter(image, isSelected),
            )
        }

    override suspend fun onReselect(navigator: Navigator) {
        navigator.push(GlobalSearchScreen())
    }

    @Composable
    override fun Content() {
        val context = LocalContext.current
        val navigator = LocalNavigator.currentOrThrow
        val viewModel = metroViewModel<StoresViewModel>()
        val loadedStores by viewModel.stores.collectAsStateWithLifecycle()
        val selectedId by viewModel.selectedId.collectAsStateWithLifecycle()
        var isVacantSelected by rememberSaveable { mutableStateOf(false) }
        var optionsFor by remember { mutableStateOf<Store?>(null) }

        val stores = loadedStores.orEmpty()
        val tabletUi = isTabletUi()
        val selected = stores.find { it.source.id == selectedId } ?: stores.firstOrNull()
        val showVacant = isVacantSelected || (loadedStores != null && selected == null)

        val enter: (Store) -> Unit = {
            navigator.push(BrowseSourceScreen(it.source.id, Listing.Popular.query))
        }
        val manageSources: () -> Unit = { navigator.push(SourceManagerScreen()) }

        SystemBarIconsEffect(dark = true)

        PaperTheme {
            Row {
                if (tabletUi) {
                    val pageModifier = Modifier
                        .width(spreadPageWidth())
                        .spineShadow(atEnd = true)
                    if (selected != null || showVacant) {
                        StorePage(
                            store = selected.takeIf { !showVacant },
                            onEnter = enter,
                            onNewArrivals = {
                                navigator.push(BrowseSourceScreen(it.source.id, Listing.Latest.query))
                            },
                            onTogglePin = { viewModel.togglePin(it.source) },
                            onOpenSettings = { navigator.push(SourcePreferencesScreen(it.source.id)) },
                            onOpenWebPage = { store ->
                                store.webUrl?.let { url ->
                                    navigator.push(
                                        WebViewScreen(
                                            url = url,
                                            initialTitle = store.source.name,
                                            sourceId = store.source.id,
                                        ),
                                    )
                                }
                            },
                            onClose = { viewModel.close(it.source) },
                            onFindSource = manageSources,
                            modifier = pageModifier,
                        )
                    } else {
                        Box(modifier = pageModifier)
                    }
                }
                StoreStreet(
                    stores = loadedStores,
                    selected = when {
                        !tabletUi -> null
                        showVacant -> StreetSelection.Vacant
                        else -> selected?.let { StreetSelection.Shop(it.source.id) }
                    },
                    contentPadding = PaddingValues(
                        bottom = navigationBarHeight() +
                            if (tabletUi) 0.dp else LocalFloatingBarSpace.current,
                    ),
                    onClickStore = { store ->
                        if (tabletUi && (showVacant || store.source.id != selected?.source?.id)) {
                            isVacantSelected = false
                            viewModel.select(store.source.id)
                        } else {
                            enter(store)
                        }
                    },
                    onLongClickStore = { optionsFor = it },
                    onClickVacant = { if (tabletUi && !showVacant) isVacantSelected = true else manageSources() },
                    onSearchAll = { navigator.push(GlobalSearchScreen()) },
                    onManageSources = manageSources,
                    onChooseLanguages = { navigator.push(SourcesFilterScreen()) },
                    modifier = Modifier
                        .weight(1f)
                        .then(if (tabletUi) Modifier.spineShadow(atEnd = false) else Modifier),
                )
            }
        }

        optionsFor?.let { store ->
            SourceOptionsDialog(
                source = store.source,
                onClickPin = {
                    viewModel.togglePin(store.source)
                    optionsFor = null
                },
                onClickDisable = {
                    viewModel.close(store.source)
                    optionsFor = null
                },
                onDismiss = { optionsFor = null },
            )
        }

        LaunchedEffect(Unit) {
            (context as? MainActivity)?.ready = true
        }
    }
}
