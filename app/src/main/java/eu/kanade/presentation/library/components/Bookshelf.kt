package eu.kanade.presentation.library.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.manga.components.MangaCover
import eu.kanade.presentation.scene.SceneColors
import eu.kanade.presentation.scene.SceneWidth
import eu.kanade.presentation.scene.drawSceneTiles
import eu.kanade.presentation.scene.drawSpine
import eu.kanade.presentation.scene.orSceneWidth
import eu.kanade.presentation.scene.rememberSceneImage
import eu.kanade.presentation.scene.rememberSpineArt
import eu.kanade.presentation.scene.rememberSpineTitle
import eu.kanade.presentation.scene.sceneCount
import eu.kanade.presentation.scene.shortComicNames
import eu.kanade.presentation.scene.spineThickness
import eu.kanade.presentation.theme.AppFontFamily
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.ui.library.LibraryItem
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Check
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.domain.manga.model.asMangaCover
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days

/**
 * The library as it would stand in a bookcase: what's being read faces out, everything else shows its spine, and a
 * longer series makes a thicker book.
 *
 * @param heldId the comic that is off the shelf at the moment, leaving its place empty.
 */
@Composable
internal fun Bookshelf(
    items: List<LibraryItem>,
    heldId: Long?,
    selection: Set<Long>,
    contentPadding: PaddingValues,
    searchQuery: String?,
    onClick: (LibraryManga) -> Unit,
    onLongClick: (LibraryManga) -> Unit,
    onGlobalSearchClicked: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shelves = remember(items) { arrange(items) }
    Bookcase(
        shelves = shelves,
        contentPadding = contentPadding,
        modifier = modifier,
        header = if (searchQuery.isNullOrEmpty()) {
            null
        } else {
            {
                GlobalSearchItem(
                    modifier = Modifier.fillMaxWidth(),
                    searchQuery = searchQuery,
                    onClick = onGlobalSearchClicked,
                )
            }
        },
    ) { shelf, scale ->
        Shelf(
            books = shelf,
            scale = scale,
            heldId = heldId,
            selection = selection,
            onClick = onClick,
            onLongClick = onLongClick,
            modifier = Modifier.width(SceneWidth * scale),
        )
    }
}

/**
 * As many shelves as it takes for [shelves] and to fill the page.
 *
 * @param shelf puts what belongs there on one, at a scale of what its picture was measured in.
 */
@Composable
internal fun <T> Bookcase(
    shelves: List<T>,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    header: (@Composable () -> Unit)? = null,
    shelf: @Composable (T, Float) -> Unit,
) {
    val shelfImage = rememberSceneImage(R.drawable.scene_shelf)
    val layoutDirection = LocalLayoutDirection.current

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(SceneColors.WoodDeep)
            .padding(
                start = contentPadding.calculateStartPadding(layoutDirection),
                end = contentPadding.calculateEndPadding(layoutDirection),
            ),
    ) {
        // A wide screen has room for a second bookcase rather than for bigger books
        val width = maxWidth.orSceneWidth()
        val bookcases = sceneCount(width.value)
        val scale = width / (SceneWidth * bookcases)
        val shelfHeight = ShelfHeight * scale
        val viewportHeight = maxHeight
        val covered = contentPadding.calculateBottomPadding()

        val rows = remember(shelves, bookcases, viewportHeight, covered, shelfHeight) {
            // The bookcase doesn't end where the comics do: it fills the page, and carries on under what covers it
            val filled = shelves.chunked(bookcases)
            val needed = maxOf(
                ceil(viewportHeight / shelfHeight).toInt(),
                filled.size + ceil(covered / shelfHeight).toInt(),
            )
            filled + List(needed - filled.size) { emptyList() }
        }

        LazyColumn(modifier = Modifier.fillMaxSize(), state = listState) {
            if (header != null) item(key = "header", contentType = "header") { header() }
            itemsIndexed(items = rows, contentType = { _, _ -> "shelf" }) { _, row ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(shelfHeight)
                        .drawBehind {
                            drawSceneTiles(
                                image = shelfImage,
                                tileWidth = size.width / bookcases,
                                height = size.height,
                            )
                        },
                ) {
                    row.forEach { shelf(it, scale) }
                }
            }
        }
    }
}

@Composable
private fun Shelf(
    books: List<ShelfBook>,
    scale: Float,
    heldId: Long?,
    selection: Set<Long>,
    onClick: (LibraryManga) -> Unit,
    onLongClick: (LibraryManga) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .height(ShelfHeight * scale)
            .padding(start = ShelfStart * scale, bottom = ShelfBoard * scale),
        horizontalArrangement = Arrangement.spacedBy(BookGap * scale),
        verticalAlignment = Alignment.Bottom,
    ) {
        books.forEach { book ->
            val manga = book.item.libraryManga
            val isHeld = book.item.id == heldId
            val isSelected = book.item.id in selection
            val presence by animateFloatAsState(if (isHeld) 0f else 1f, tween(220), label = "book")
            Box(
                modifier = Modifier
                    .padding(start = book.leanSpace * scale)
                    .graphicsLayer {
                        alpha = presence
                        translationY = -(1f - presence) * 24.dp.toPx() - (if (isSelected) 7.dp.toPx() else 0f)
                        rotationZ = if (book.leanSpace > 0.dp) LEAN_DEGREES else 0f
                        transformOrigin = TransformOrigin(0f, 1f)
                    }
                    .combinedClickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        enabled = !isHeld,
                        role = Role.Button,
                        onClick = { onClick(manga) },
                        onLongClick = { onLongClick(manga) },
                    )
                    .semantics {
                        contentDescription = book.name
                        selected = isSelected
                    },
            ) {
                if (book.facesOut) {
                    FaceOut(book = book, scale = scale)
                } else {
                    Spine(book = book, scale = scale)
                }
                if (isSelected) SelectedMark(modifier = Modifier.matchParentSize())
            }
        }
    }
}

@Composable
private fun FaceOut(book: ShelfBook, scale: Float) {
    Box(modifier = Modifier.width(FaceOutSpace * scale)) {
        MangaCover.Book(
            modifier = Modifier
                .width(FaceOutWidth * scale)
                .shadow(elevation = 7.dp, shape = CoverShape),
            data = book.item.libraryManga.manga.asMangaCover(),
            shape = CoverShape,
        )
        val unread = book.item.badges.unreadCount
        if (unread > 0) {
            UnreadSticker(
                count = unread,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = (-5).dp * scale, y = (-8).dp * scale),
            )
        }
    }
}

@Composable
private fun UnreadSticker(count: Long, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .shadow(2.dp, CircleShape)
            .background(SceneColors.Blue, CircleShape)
            .height(24.dp)
            .padding(horizontal = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = count.toString(),
            color = Color.White,
            fontFamily = AppFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            lineHeight = 14.sp,
            maxLines = 1,
        )
    }
}

@Composable
private fun Spine(book: ShelfBook, scale: Float) {
    val art = rememberSpineArt(remember(book) { book.item.libraryManga.manga.asMangaCover() })
    val width = book.width * scale
    val height = book.height * scale
    val title = rememberSpineTitle(
        name = book.name,
        thickness = width,
        length = height - (SpinePicture + SpineTitleTop) * scale,
        largest = min(width * 0.56f, 21.dp * scale),
    )
    Box(
        modifier = Modifier
            .size(width, height)
            .drawBehind {
                // The dark of the shelf behind, showing at the edge of one book and the next
                val shade = 5.dp.toPx()
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(Color.Black.copy(alpha = 0.42f), Color.Transparent),
                        startX = size.width,
                        endX = size.width + shade,
                    ),
                    topLeft = Offset(size.width, 2.dp.toPx()),
                    size = Size(shade, size.height - 2.dp.toPx()),
                )
                drawSpine(
                    size = size,
                    art = art,
                    title = title,
                    titleTop = (SpineTitleTop * scale).toPx(),
                    pictureHeight = (SpinePicture * scale).toPx(),
                    light = Brush.horizontalGradient(
                        0f to Color.White.copy(alpha = 0.22f),
                        0.16f to Color.Transparent,
                        0.80f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.30f),
                        endX = size.width,
                    ),
                )
                drawRect(Color.Black.copy(alpha = 0.45f), style = Stroke(width = 0.6.dp.toPx()))
            },
    )
}

@Composable
private fun SelectedMark(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.drawWithContent {
            drawRect(SceneColors.Blue.copy(alpha = 0.34f))
            drawRect(Color.White, style = Stroke(width = 2.dp.toPx()))
            drawContent()
        },
        contentAlignment = Alignment.TopCenter,
    ) {
        Icon(
            imageVector = MaterialSymbols.Rounded.Check,
            contentDescription = null,
            modifier = Modifier
                .padding(top = 6.dp)
                .background(SceneColors.Blue, CircleShape)
                .requiredHeight(22.dp)
                .width(22.dp)
                .padding(3.dp),
            tint = Color.White,
        )
    }
}

@Immutable
private data class ShelfBook(
    val item: LibraryItem,
    val name: String,
    val facesOut: Boolean,
    val width: Dp,
    val height: Dp,
    /** Room to the left of a book that has nothing to stand against and leans on its neighbour instead. */
    val leanSpace: Dp = 0.dp,
)

/** Stands [items] on shelves in the order they come, moving on to the next shelf when one is full. */
private fun arrange(items: List<LibraryItem>): List<List<ShelfBook>> {
    val facingOut = pickFacesOut(items)
    val names = shortComicNames(items.map { it.libraryManga.manga.title })

    val shelves = mutableListOf<List<ShelfBook>>()
    var shelf = mutableListOf<ShelfBook>()
    var used = 0.dp
    fun finishShelf() {
        val last = shelf.lastOrNull() ?: return
        val roomLeft = ShelfRoom - used
        if (!last.facesOut && shelf.size > 2 && roomLeft > RoomToLean) {
            shelf[shelf.lastIndex] = last.copy(leanSpace = last.height * LEAN_REACH)
        }
        shelves += shelf
        shelf = mutableListOf()
        used = 0.dp
    }

    items.forEachIndexed { index, item ->
        val facesOut = item.id in facingOut
        val book = ShelfBook(
            item = item,
            name = names[index],
            facesOut = facesOut,
            width = if (facesOut) FaceOutSpace else spineThickness(item.libraryManga.totalChapters),
            height = SpineHeights[index % SpineHeights.size],
        )
        if (used + book.width + BookGap > ShelfRoom) finishShelf()
        shelf += book
        used += book.width + BookGap
    }
    finishShelf()
    return shelves
}

/** What a shop would face out: what you're in the middle of, then what's new, then anything else left to read. */
private fun pickFacesOut(items: List<LibraryItem>): Set<Long> {
    val places = (items.size * SHARE_FACING_OUT).roundToInt().coerceIn(1, MOST_FACING_OUT)
    val recently = (Clock.System.now() - 14.days).toEpochMilliseconds()
    val unread = items.filter { it.unreadCount > 0 }
    val inProgress = unread
        .filter { it.libraryManga.lastRead > 0 }
        .sortedByDescending { it.libraryManga.lastRead }
        .take(ceil(places * 0.6f).toInt())
    val new = unread
        .filter { (it.libraryManga.manga.favoriteAt ?: 0L) > recently }
        .sortedByDescending { it.libraryManga.manga.favoriteAt }
    val rest = unread.sortedByDescending { it.libraryManga.latestUpload }
    return (inProgress + new + rest + items)
        .asSequence()
        .map { it.id }
        .distinct()
        .take(places)
        .toSet()
}

private val CoverShape = RoundedCornerShape(2.dp)

// Measured on the rendered shelf
internal val ShelfHeight = 198.dp
private val ShelfBoard = 17.dp
private val ShelfStart = 20.dp
private val ShelfRoom = 433.dp

private val BookGap = 1.dp
private val FaceOutWidth = 104.dp
private val FaceOutSpace = 114.dp
private val SpinePicture = 42.dp
private val SpineTitleTop = 10.dp
private val SpineHeights = listOf(162.dp, 156.dp, 165.dp, 158.dp, 160.dp, 154.dp, 163.dp)

private val RoomToLean = 26.dp
private const val LEAN_DEGREES = -6f
private const val LEAN_REACH = 0.105f

private const val SHARE_FACING_OUT = 0.34f
private const val MOST_FACING_OUT = 24
