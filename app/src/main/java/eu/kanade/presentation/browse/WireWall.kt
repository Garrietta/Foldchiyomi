package eu.kanade.presentation.browse

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import eu.kanade.presentation.manga.components.MangaCover
import eu.kanade.presentation.scene.HandButton
import eu.kanade.presentation.scene.SceneColors
import eu.kanade.presentation.scene.SceneWidth
import eu.kanade.presentation.scene.drawSceneTiles
import eu.kanade.presentation.scene.drawSheen
import eu.kanade.presentation.scene.orSceneWidth
import eu.kanade.presentation.scene.rememberSceneImage
import eu.kanade.presentation.scene.sceneCount
import eu.kanade.presentation.scene.statusBarHeight
import eu.kanade.presentation.theme.AppFontFamily
import eu.kanade.presentation.util.formattedMessage
import eu.kanade.tachiyomi.R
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
import kotlin.math.ceil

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
    val rack = rememberSceneImage(R.drawable.scene_wire_row)
    val lip = rememberSceneImage(R.drawable.scene_wire_lip)
    val wallTop = rememberSceneImage(R.drawable.scene_wire_top)
    val floor = rememberSceneImage(R.drawable.scene_wire_floor)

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
        val headerHeight = statusBar + 60.dp
        val width = maxWidth.orSceneWidth()
        val columns = sceneCount(width.value, unit = PlaceWidth.value, atLeast = 3)
        val scale = width / (PlaceWidth * columns)
        val rackHeight = RackHeight * scale
        val racksInView = ceil((maxHeight - headerHeight - FloorHeight * scale) / rackHeight).toInt().coerceAtLeast(1)

        val isLoading = comics.loadState.refresh is LoadState.Loading && comics.itemCount == 0
        val arrivals = newArrivals?.itemCount ?: 0
        val arrivalRacks = ceil(arrivals / columns.toFloat()).toInt().coerceAtMost(ARRIVAL_RACKS)
        val comicRacks = ceil(comics.itemCount / columns.toFloat()).toInt()

        val rackStyle = RackStyle(rack = rack, lip = lip, scale = scale, columns = columns)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
        ) {
            item(key = "top", contentType = "top") {
                Spacer(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(headerHeight)
                        .drawBehind {
                            val tileWidth = (SceneWidth * scale).toPx()
                            val tileHeight = tileWidth * wallTop.height / wallTop.width
                            drawSceneTiles(wallTop, tileWidth, top = size.height - tileHeight)
                        },
                )
            }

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
                            .height(rackHeight)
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

            item(key = "floor", contentType = "floor") {
                Spacer(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(FloorHeight * scale)
                        .drawBehind { drawSceneTiles(floor, (SceneWidth * scale).toPx(), height = size.height) },
                )
            }
        }

        if (comics.itemCount == 0) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .offset(y = headerHeight + rackHeight * (arrivalRacks + 0.7f))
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

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(headerHeight + 8.dp)
                .background(
                    Brush.verticalGradient(
                        0f to SceneColors.Wall,
                        0.80f to SceneColors.Wall,
                        1f to SceneColors.Wall.copy(alpha = 0f),
                    ),
                )
                .padding(start = 12.dp, top = statusBar + 2.dp, end = 12.dp),
        ) {
            searchBar()
        }
    }
}

@Immutable
private class RackStyle(
    val rack: ImageBitmap,
    val lip: ImageBitmap,
    val scale: Float,
    val columns: Int,
)

/** The rack behind whatever is on it, and the wire along its front that keeps the comics in. */
private fun Modifier.rack(style: RackStyle): Modifier = drawWithContent {
    val tileWidth = (SceneWidth * style.scale).toPx()
    drawSceneTiles(style.rack, tileWidth, height = tileWidth * style.rack.height / style.rack.width)
    drawContent()
    val lipHeight = tileWidth * style.lip.height / style.lip.width
    drawSceneTiles(style.lip, tileWidth, top = (RackHeight * style.scale).toPx() - lipHeight)
}

private fun LazyListScope.racks(
    key: String,
    count: Int,
    style: RackStyle,
    label: (@Composable () -> String)?,
    comic: @Composable RowScope.(index: Int) -> Unit,
) {
    items(count = count, key = { "$key-$it" }, contentType = { "rack" }) { rack ->
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(RackHeight * style.scale),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .rack(style)
                    .padding(horizontal = RackMargin * style.scale)
                    .padding(top = ComicTop * style.scale),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                repeat(style.columns) { column -> comic(rack * style.columns + column) }
            }
            if (rack == 0 && label != null) {
                ShelfCard(
                    text = label(),
                    modifier = Modifier.offset(14.dp * style.scale, 120.dp * style.scale),
                )
            }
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
    val size = Modifier.size(ComicWidth * style.scale, ComicWidth * 1.5f * style.scale)
    if (manga == null) {
        Spacer(modifier = size)
        return
    }
    val comic by manga.collectAsState()
    val isHeld = comic.id == heldId
    val presence by animateFloatAsState(if (isHeld) 0f else 1f, label = "comic")
    val inLibrary = stringResource(MR.strings.in_library)
    Box(
        modifier = size
            .graphicsLayer {
                alpha = presence
                translationY = -(1f - presence) * 20.dp.toPx()
            }
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = !isHeld,
                role = Role.Button,
                onClick = { onClick(comic) },
                onLongClick = { onLongClick(comic) },
            )
            .semantics {
                contentDescription = comic.title
                if (comic.favorite) stateDescription = inLibrary
            },
    ) {
        MangaCover.Book(
            data = remember(comic.id, comic.thumbnailUrl, comic.favorite, comic.coverLastModified) {
                comic.asMangaCover()
            },
            modifier = Modifier
                .fillMaxSize()
                .shadow(5.dp, WallComicShape)
                .drawWithContent {
                    drawContent()
                    drawSheen(this.size)
                },
            shape = WallComicShape,
        )
        if (comic.favorite) {
            Icon(
                imageVector = MaterialSymbols.Rounded.Check,
                contentDescription = null,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 4.dp, y = (-19).dp * style.scale)
                    .size(24.dp)
                    .shadow(2.dp, CircleShape)
                    .background(SceneColors.Blue, CircleShape)
                    .padding(4.dp),
                tint = Color.White,
            )
        }
    }
}

/** The white card a shop clips to the front of a rack. */
@Composable
private fun ShelfCard(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier
            .shadow(2.dp, RoundedCornerShape(2.dp))
            .background(Color.White)
            .padding(horizontal = 9.dp, vertical = 2.5.dp),
        color = SceneColors.Ink,
        fontFamily = AppFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 16.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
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

@Composable
private fun CardMessage(text: String) {
    Text(
        text = text,
        color = SceneColors.Ink,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 23.sp,
        textAlign = TextAlign.Center,
        maxLines = 6,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun WallCard(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .widthIn(max = 355.dp)
            .shadow(6.dp, RoundedCornerShape(4.dp))
            .background(Color.White)
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        content()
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

private val WallComicShape = RoundedCornerShape(2.dp)

// Measured on the rendered wall
private val PlaceWidth: Dp = SceneWidth / 5
private val ComicWidth = 82.dp
private val RackHeight = 140.dp
private val RackMargin = 13.dp
private val ComicTop = 11.dp
private val FloorHeight = 184.dp

private const val ARRIVAL_RACKS = 2
