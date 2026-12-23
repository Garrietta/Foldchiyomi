package eu.kanade.presentation.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import eu.kanade.presentation.scene.HandButton
import eu.kanade.presentation.scene.SceneColors
import eu.kanade.presentation.scene.statusBarHeight
import eu.kanade.presentation.theme.AppFontFamily
import eu.kanade.presentation.util.formattedMessage
import kotlinx.coroutines.flow.StateFlow
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.automirroredrounded.ArrowBack
import mihon.icons.materialsymbols.rounded.Check
import mihon.icons.materialsymbols.rounded.Close
import mihon.icons.materialsymbols.rounded.FilterList
import mihon.icons.materialsymbols.rounded.MoreVert
import tachiyomi.data.source.NoResultsException
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.asMangaCover
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource

/** Which of a store's comics are on its wall. */
@Immutable
sealed interface WallDisplay {
    data object Popular : WallDisplay
    data object NewArrivals : WallDisplay

    /** @param query null when only filters were chosen. */
    data class Search(val query: String?) : WallDisplay
}

/**
 * The inside of a store: comics facing out on a wall of wire racks, five to a row, with the longboxes on the floor
 * where the wall ends.
 *
 * @param newArrivals shown on the top two racks when it isn't null.
 * @param heldId the comic that is off the wall at the moment, leaving its place empty.
 */
@Composable
fun WireWall(
    storeName: String,
    display: WallDisplay,
    comics: LazyPagingItems<StateFlow<Manga>>,
    newArrivals: LazyPagingItems<StateFlow<Manga>>?,
    heldId: Long?,
    onClick: (Manga) -> Unit,
    onLongClick: (Manga) -> Unit,
    onSearchAll: () -> Unit,
    onOpenWebPage: (() -> Unit)?,
    modifier: Modifier = Modifier,
    searchBar: @Composable () -> Unit,
) {
    val listState = rememberLazyListState()
    // Back to the top for a different set of comics, but not on the way back from looking at one of them
    var lastDisplay by rememberSaveable { mutableStateOf(display.toString()) }
    LaunchedEffect(display) {
        if (display.toString() != lastDisplay) {
            lastDisplay = display.toString()
            listState.scrollToItem(0)
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(SceneColors.Wall),
    ) {
        val statusBar = statusBarHeight()
        val headerHeight = statusBar + WallHeaderHeight
        val rackStyle = rememberRackStyle(maxWidth)
        val racksInView = rackStyle.racksIn(maxHeight - headerHeight)

        val isLoading = comics.loadState.refresh is LoadState.Loading && comics.itemCount == 0
        val arrivals = newArrivals?.itemCount ?: 0
        val arrivalRacks = rackStyle.racksFor(arrivals).coerceAtMost(ARRIVAL_RACKS)
        val comicRacks = rackStyle.racksFor(comics.itemCount)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
        ) {
            wallTop(height = headerHeight, style = rackStyle)

            if (arrivalRacks > 0 && newArrivals != null) {
                racks(
                    key = "new",
                    count = arrivalRacks,
                    style = rackStyle,
                    label = { stringResource(MR.strings.store_new_arrivals) },
                ) { index ->
                    // Peeking, because looking any further along would have the source asked for more
                    Comic(
                        manga = if (index < arrivals) newArrivals.peek(index) else null,
                        heldId = heldId,
                        style = rackStyle,
                        onClick = onClick,
                        onLongClick = onLongClick,
                    )
                }
            }

            if (comicRacks > 0) {
                racks(
                    key = "comics",
                    count = comicRacks,
                    style = rackStyle,
                    label = { display.label(comics) },
                ) { index ->
                    Comic(
                        manga = if (index < comics.itemCount) comics[index] else null,
                        heldId = heldId,
                        style = rackStyle,
                        onClick = onClick,
                        onLongClick = onLongClick,
                    )
                }
            }

            val bareRacks = (racksInView - arrivalRacks - comicRacks).coerceAtLeast(0)
            racks(key = "bare", count = bareRacks, style = rackStyle, label = null) {}

            val append = comics.loadState.append
            if (append is LoadState.Loading && !isLoading) {
                item(key = "more", contentType = "rack") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(rackStyle.rackHeight)
                            .rack(rackStyle),
                        contentAlignment = Alignment.Center,
                    ) {
                        BusyCard()
                    }
                }
            } else if (append is LoadState.Error && comics.itemCount > 0) {
                item(key = "more", contentType = "rack") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .rack(rackStyle)
                            .padding(vertical = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        ErrorCard(append, onRetry = comics::retry, onOpenWebPage = null)
                    }
                }
            }

            wallFloor(style = rackStyle)
        }

        if (comics.itemCount == 0) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .offset(y = headerHeight + rackStyle.rackHeight * (arrivalRacks + 0.7f))
                    .padding(horizontal = 24.dp),
                contentAlignment = Alignment.Center,
            ) {
                val refresh = comics.loadState.refresh
                when {
                    isLoading -> BusyCard()
                    display is WallDisplay.Search && refresh.isNothingFound() -> {
                        NoMatchCard(storeName = storeName, onSearchAll = onSearchAll)
                    }
                    refresh is LoadState.Error -> {
                        ErrorCard(refresh, onRetry = comics::retry, onOpenWebPage = onOpenWebPage)
                    }
                }
            }
        }

        WallHeader(height = headerHeight) {
            searchBar()
        }
    }
}

@Composable
private fun Comic(
    manga: StateFlow<Manga>?,
    heldId: Long?,
    style: RackStyle,
    onClick: (Manga) -> Unit,
    onLongClick: (Manga) -> Unit,
) {
    if (manga == null) {
        Spacer(modifier = Modifier.width(style.comicWidth))
        return
    }
    val comic by manga.collectAsState()
    RackComic(
        cover = remember(comic.id, comic.thumbnailUrl, comic.favorite, comic.coverLastModified) {
            comic.asMangaCover()
        },
        name = comic.title,
        isHeld = comic.id == heldId,
        style = style,
        onClick = { onClick(comic) },
        onLongClick = { onLongClick(comic) },
        state = stringResource(MR.strings.in_library).takeIf { comic.favorite },
    ) {
        if (comic.favorite) RackBadge(icon = MaterialSymbols.Rounded.Check, style = style)
    }
}

@Composable
private fun WallDisplay.label(comics: LazyPagingItems<*>): String = when (this) {
    WallDisplay.Popular -> stringResource(MR.strings.store_popular)
    WallDisplay.NewArrivals -> stringResource(MR.strings.store_new_arrivals)
    is WallDisplay.Search -> when {
        query.isNullOrBlank() -> stringResource(MR.strings.store_filtered)
        comics.loadState.append.endOfPaginationReached -> {
            pluralStringResource(MR.plurals.store_matches, comics.itemCount, comics.itemCount, query)
        }
        else -> stringResource(MR.strings.store_matches_so_far, query)
    }
}

@Composable
private fun BusyCard() {
    WallCard {
        CircularProgressIndicator(
            modifier = Modifier.size(28.dp),
            color = SceneColors.Blue,
            strokeWidth = 3.dp,
        )
    }
}

@Composable
private fun NoMatchCard(storeName: String, onSearchAll: () -> Unit) {
    WallCard {
        CardMessage(stringResource(MR.strings.store_no_match, storeName))
        HandButton(
            text = stringResource(MR.strings.store_search_all),
            onClick = onSearchAll,
            onDark = false,
            isMain = true,
        )
    }
}

@Composable
private fun ErrorCard(error: LoadState.Error, onRetry: () -> Unit, onOpenWebPage: (() -> Unit)?) {
    val context = LocalContext.current
    WallCard {
        CardMessage(with(context) { error.error.formattedMessage })
        HandButton(
            text = stringResource(MR.strings.action_retry),
            onClick = onRetry,
            onDark = false,
            isMain = true,
        )
        if (onOpenWebPage != null) {
            HandButton(
                text = stringResource(MR.strings.store_web_page),
                onClick = onOpenWebPage,
                onDark = false,
            )
        }
    }
}

/** A source answers a search it has nothing for with an error of its own. */
private fun LoadState.isNothingFound(): Boolean {
    return this is LoadState.NotLoading || (this is LoadState.Error && error is NoResultsException)
}

@Immutable
data class WallMenuItem(val text: String, val onClick: () -> Unit)

/** The search field over the wall, with the way out of the store on one side and its filters on the other. */
@Composable
fun StoreSearchBar(
    storeName: String,
    query: String?,
    onSearch: (String) -> Unit,
    onClear: () -> Unit,
    onBack: () -> Unit,
    onFilter: (() -> Unit)?,
    isFiltered: Boolean,
    menu: List<WallMenuItem>,
    modifier: Modifier = Modifier,
) {
    val field = remember(query) { TextFieldState(query.orEmpty()) }
    val text = field.text.toString()
    var showMenu by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp),
        shape = CircleShape,
        color = Color.White,
        contentColor = SceneColors.Ink,
        shadowElevation = 3.dp,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BarButton(
                icon = MaterialSymbols.AutoMirroredRounded.ArrowBack,
                description = stringResource(MR.strings.action_webview_back),
                onClick = onBack,
            )
            BasicTextField(
                state = field,
                modifier = Modifier.weight(1f),
                textStyle = TextStyle(color = SceneColors.Ink, fontFamily = AppFontFamily, fontSize = 16.sp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                onKeyboardAction = {
                    focusManager.clearFocus()
                    if (text.isBlank()) onClear() else onSearch(text.trim())
                },
                lineLimits = TextFieldLineLimits.SingleLine,
                cursorBrush = SolidColor(SceneColors.Blue),
                decorator = { innerField ->
                    Box {
                        if (text.isEmpty()) {
                            Text(
                                text = stringResource(MR.strings.store_search, storeName),
                                color = SceneColors.InkMuted,
                                fontSize = 16.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        innerField()
                    }
                },
            )
            if (text.isNotEmpty()) {
                BarButton(
                    icon = MaterialSymbols.Rounded.Close,
                    description = stringResource(MR.strings.action_reset),
                    onClick = {
                        field.clearText()
                        focusManager.clearFocus()
                        onClear()
                    },
                )
            }
            if (onFilter != null) {
                BarButton(
                    icon = MaterialSymbols.Rounded.FilterList,
                    description = stringResource(MR.strings.action_filter),
                    onClick = onFilter,
                    tint = if (isFiltered) SceneColors.Blue else SceneColors.Ink,
                )
            }
            Box {
                BarButton(
                    icon = MaterialSymbols.Rounded.MoreVert,
                    description = stringResource(MR.strings.action_menu_overflow_description),
                    onClick = { showMenu = true },
                )
                DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                    menu.forEach { item ->
                        DropdownMenuItem(
                            text = { Text(item.text) },
                            onClick = {
                                showMenu = false
                                item.onClick()
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BarButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    tint: Color = SceneColors.Ink,
) {
    IconButton(onClick = onClick, modifier = Modifier.size(width = 44.dp, height = 48.dp)) {
        Icon(imageVector = icon, contentDescription = description, tint = tint)
    }
}

private const val ARRIVAL_RACKS = 2
