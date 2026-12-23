package eu.kanade.presentation.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.browse.components.DoorSign
import eu.kanade.presentation.browse.components.StoreFront
import eu.kanade.presentation.browse.components.StoreFrontWidth
import eu.kanade.presentation.browse.components.StoreLook
import eu.kanade.presentation.home.HomeDockSpace
import eu.kanade.presentation.scene.HandButton
import eu.kanade.presentation.scene.HandMenuButton
import eu.kanade.presentation.scene.HandMenuItem
import eu.kanade.presentation.scene.SceneColors
import eu.kanade.presentation.scene.navigationBarHeight
import eu.kanade.presentation.scene.orSceneWidth
import eu.kanade.presentation.scene.sceneCount
import eu.kanade.presentation.scene.statusBarHeight
import eu.kanade.presentation.scene.takenFromShelf
import eu.kanade.tachiyomi.ui.browse.store.Store
import eu.kanade.tachiyomi.util.system.LocaleHelper
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Block
import mihon.icons.materialsymbols.rounded.MoreVert
import mihon.icons.materialsymbols.rounded.Public
import mihon.icons.materialsymbols.rounded.PushPin
import mihon.icons.materialsymbols.rounded.Search
import mihon.icons.materialsymbols.rounded.Settings
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource

/** Every source as a shop on one street, two to a block, with an empty one at the end for the next. */
@Composable
fun StoreStreet(
    /** Null while they're being looked up. */
    stores: List<Store>?,
    /** Outlined on the open phone, where it's also shown on the other page. Null when nothing is. */
    selected: StreetSelection?,
    contentPadding: PaddingValues,
    onClickStore: (Store) -> Unit,
    onLongClickStore: (Store) -> Unit,
    onClickVacant: () -> Unit,
    onSearchAll: () -> Unit,
    onManageSources: () -> Unit,
    onChooseLanguages: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(SceneColors.Road),
    ) {
        val headerHeight = statusBarHeight() + 58.dp
        val width = maxWidth.orSceneWidth()
        val storesInRow = sceneCount(width.value, unit = TileWidth.value, atLeast = 2)
        val scale = width / (TileWidth * storesInRow)
        val doors = remember(stores) {
            if (stores == null) return@remember emptyList()
            buildList<Store?> {
                addAll(stores)
                add(null)
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = headerHeight, bottom = contentPadding.calculateBottomPadding()),
        ) {
            items(items = doors.chunked(storesInRow), contentType = { "block" }) { block ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height((TileHeight + RoadHeight) * scale)
                        .drawBehind {
                            // Kerb, then road
                            val road = (RoadHeight * scale).toPx()
                            val kerb = (3.dp * scale).toPx()
                            drawRect(SceneColors.Pavement, size = Size(size.width, size.height - road + kerb))
                            drawRect(
                                color = SceneColors.Road,
                                topLeft = Offset(0f, size.height - road + kerb),
                                size = Size(size.width, road - kerb),
                            )
                        },
                ) {
                    block.forEach { store ->
                        StoreTile(
                            store = store,
                            isSelected = when (selected) {
                                null -> false
                                is StreetSelection.Shop -> store != null && store.source.id == selected.id
                                StreetSelection.Vacant -> store == null
                            },
                            scale = scale,
                            onClick = { if (store != null) onClickStore(store) else onClickVacant() },
                            onLongClick = { if (store != null) onLongClickStore(store) else onClickVacant() },
                        )
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(4.dp)
                .height(headerHeight)
                .sky(),
            contentAlignment = Alignment.BottomCenter,
        ) {
            StreetSearch(
                onSearchAll = onSearchAll,
                onManageSources = onManageSources,
                onChooseLanguages = onChooseLanguages,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 10.dp),
            )
        }
    }
}

sealed interface StreetSelection {
    data class Shop(val id: Long) : StreetSelection
    data object Vacant : StreetSelection
}

@Composable
private fun StoreTile(
    store: Store?,
    isSelected: Boolean,
    scale: Float,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val name = store.signName()
    val summary = store.summary()
    Box(
        modifier = Modifier
            .size(TileWidth * scale, TileHeight * scale)
            .clipToBounds()
            .combinedClickable(role = Role.Button, onClick = onClick, onLongClick = onLongClick)
            .semantics { contentDescription = "$name, $summary" },
    ) {
        StoreFront(
            name = name,
            look = store?.look ?: StoreLook.Vacant,
            window = store?.window.orEmpty(),
            door = store.doorSign(),
            scale = scale * TILE_ZOOM,
            modifier = Modifier
                .offset(y = TileTop * scale)
                .clearAndSetSemantics {},
        )
        if (isSelected) {
            Box(modifier = Modifier.matchParentSize().border(4.dp, SceneColors.Blue))
        }
    }
}

@Composable
private fun StreetSearch(
    onSearchAll: () -> Unit,
    onManageSources: () -> Unit,
    onChooseLanguages: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showMenu by remember { mutableStateOf(false) }
    Surface(
        onClick = onSearchAll,
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp),
        shape = CircleShape,
        color = Color.White,
        contentColor = SceneColors.InkSoft,
        shadowElevation = 2.dp,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = MaterialSymbols.Rounded.Search,
                contentDescription = null,
                modifier = Modifier.padding(start = 16.dp, end = 12.dp),
            )
            Text(
                text = stringResource(MR.strings.store_search_all),
                modifier = Modifier.weight(1f),
                fontSize = 16.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Box {
                IconButton(onClick = { showMenu = true }) {
                    Icon(
                        imageVector = MaterialSymbols.Rounded.MoreVert,
                        contentDescription = stringResource(MR.strings.action_menu_overflow_description),
                    )
                }
                DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(MR.strings.label_manage_sources)) },
                        onClick = {
                            showMenu = false
                            onManageSources()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(MR.strings.store_languages)) },
                        onClick = {
                            showMenu = false
                            onChooseLanguages()
                        },
                    )
                }
            }
        }
    }
}

/** One shop seen from across the street, on the first page of the open phone. */
@Composable
fun StorePage(
    /** Null for the empty shop. */
    store: Store?,
    onEnter: (Store) -> Unit,
    onNewArrivals: (Store) -> Unit,
    onTogglePin: (Store) -> Unit,
    onOpenSettings: (Store) -> Unit,
    onOpenWebPage: (Store) -> Unit,
    onClose: (Store) -> Unit,
    onFindSource: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(SceneColors.Pavement)
            .clipToBounds(),
    ) {
        val statusBar = statusBarHeight()
        val navigationBar = navigationBarHeight()
        val scale = maxOf(maxWidth / StoreFrontWidth, 1f)
        val pavementTop = min(492.dp * scale, maxHeight - navigationBar - HomeDockSpace - 130.dp)
        // When the page is short, it's the wall above the sign that can go
        val shift: Dp = pavementTop - 492.dp * scale

        key(store?.source?.id) {
            StoreFront(
                name = store.signName(),
                look = store?.look ?: StoreLook.Vacant,
                window = store?.window.orEmpty(),
                door = store.doorSign(),
                scale = scale,
                modifier = Modifier
                    .offset(x = (maxWidth - StoreFrontWidth * scale) / 2, y = shift)
                    .takenFromShelf(store?.source?.id, isLoose = false)
                    .clearAndSetSemantics {},
            )
        }
        Spacer(
            modifier = Modifier
                .fillMaxWidth()
                .height(statusBar)
                .sky(),
        )

        Column(
            modifier = Modifier
                .offset(y = pavementTop)
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = store.signName(),
                color = SceneColors.Ink,
                fontWeight = FontWeight.SemiBold,
                fontSize = 28.sp,
                lineHeight = 34.sp,
                letterSpacing = (-0.3).sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = store.summary(),
                modifier = Modifier.padding(top = 2.dp),
                color = SceneColors.InkSoft,
                fontSize = 15.5.sp,
                lineHeight = 21.sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(13.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (store == null) {
                    HandButton(
                        text = stringResource(MR.strings.store_add_find),
                        onClick = onFindSource,
                        onDark = false,
                        isMain = true,
                    )
                    return@FlowRow
                }
                HandButton(
                    text = stringResource(MR.strings.store_enter),
                    onClick = { onEnter(store) },
                    onDark = false,
                    isMain = true,
                )
                if (store.source.supportsLatest) {
                    HandButton(
                        text = stringResource(MR.strings.store_new_arrivals),
                        onClick = { onNewArrivals(store) },
                        onDark = false,
                    )
                }
                HandMenuButton(
                    items = buildList {
                        add(
                            HandMenuItem(
                                stringResource(if (store.isPinned) MR.strings.action_unpin else MR.strings.action_pin),
                                MaterialSymbols.Rounded.PushPin,
                            ) { onTogglePin(store) },
                        )
                        if (store.hasSettings) {
                            add(
                                HandMenuItem(
                                    stringResource(MR.strings.action_settings),
                                    MaterialSymbols.Rounded.Settings,
                                ) { onOpenSettings(store) },
                            )
                        }
                        if (store.webUrl != null) {
                            add(
                                HandMenuItem(
                                    stringResource(MR.strings.store_web_page),
                                    MaterialSymbols.Rounded.Public,
                                ) { onOpenWebPage(store) },
                            )
                        }
                        if (!store.isLocal) {
                            add(
                                HandMenuItem(
                                    stringResource(MR.strings.store_close),
                                    MaterialSymbols.Rounded.Block,
                                ) { onClose(store) },
                            )
                        }
                    },
                    onDark = false,
                )
            }
        }
    }
}

@Composable
private fun Store?.signName(): String = when {
    this == null -> stringResource(MR.strings.store_add)
    isLocal -> stringResource(MR.strings.store_on_phone)
    else -> source.name
}

@Composable
private fun Store?.summary(): String {
    if (this == null) return stringResource(MR.strings.store_add_summary)
    if (isLocal) return stringResource(MR.strings.store_on_phone_summary)
    val language = LocaleHelper.getSourceDisplayName(source.lang, LocalContext.current)
    return if (countOnShelf > 0) {
        "$language, ${pluralStringResource(MR.plurals.store_comics_on_shelf, countOnShelf, countOnShelf)}"
    } else {
        language
    }
}

private fun Store?.doorSign(): DoorSign? = when {
    this == null || isLocal -> null
    hasUpdate -> DoorSign.Update
    else -> DoorSign.Open
}

private fun Modifier.sky(): Modifier {
    return background(Brush.verticalGradient(listOf(SceneColors.SkyTop, SceneColors.SkyBottom)))
}

// Half the size of the shop front they are cut from
private val TileWidth = 237.5.dp
private val TileHeight = 230.dp
private val TileTop = (-22).dp
private val RoadHeight = 14.dp
private const val TILE_ZOOM = 0.5f
