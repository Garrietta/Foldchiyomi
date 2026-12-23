package eu.kanade.presentation.library.components

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.design.Corners
import eu.kanade.presentation.design.Motion
import eu.kanade.presentation.scene.SceneColors
import eu.kanade.presentation.scene.SceneWidth
import eu.kanade.presentation.scene.SpineArt
import eu.kanade.presentation.scene.drawCover
import eu.kanade.presentation.scene.drawSceneAt
import eu.kanade.presentation.scene.rememberSceneImage
import eu.kanade.presentation.scene.rememberSpineArt
import eu.kanade.presentation.scene.rememberSpineTitle
import eu.kanade.presentation.theme.AppFontFamily
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.ui.library.LibraryItem
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.manga.model.MangaCover
import tachiyomi.domain.manga.model.asMangaCover
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource

/** A category the way a collector keeps one: a box, with its name and one of the comics in it on the front. */
@Immutable
internal data class ComicBox(
    val category: Category,
    val count: Int,
    /** The one on the front, followed by what else comes into sight when it's opened. */
    val covers: List<MangaCover>,
) {
    val id: Long = category.id

    val name: String
        @Composable
        get() = if (category.isSystemCategory) stringResource(MR.strings.box_unsorted) else category.name
}

internal fun comicBoxOf(category: Category, comics: List<LibraryItem>) = ComicBox(
    category = category,
    count = comics.size,
    // The longest series is the one that the others are known by, and it's still that tomorrow
    covers = comics
        .sortedByDescending { it.libraryManga.totalChapters }
        .take(COVERS_IN_SIGHT)
        .map { it.libraryManga.manga.asMangaCover() },
)

/** The lid of the one box that's being opened or closed. */
@Stable
internal class BoxLid {
    private val lift = Animatable(0f)

    var boxId: Long? by mutableStateOf(null)
        private set

    /** From 0, closed, to 1, off. */
    val openness: Float
        get() = lift.value

    /** Where on the page the box is, for whatever comes out of it. */
    var origin: TransformOrigin by mutableStateOf(TransformOrigin.Center)
        private set

    suspend fun takeOff(boxId: Long, origin: TransformOrigin) {
        this.origin = origin
        this.boxId = boxId
        lift.snapTo(0f)
        lift.animateTo(1f, Motion.pickUp())
    }

    suspend fun putBack() {
        if (boxId == null) return
        lift.snapTo(1f)
        lift.animateTo(0f, Motion.setDown())
        boxId = null
    }
}

/** The library with everything put away: a bookcase full of boxes. */
@Composable
internal fun ComicBoxes(
    boxes: List<ComicBox>,
    lid: BoxLid,
    contentPadding: PaddingValues,
    listState: LazyListState,
    onOpen: (ComicBox) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var page by remember { mutableStateOf(Rect.Zero) }
    val shelves = remember(boxes) { boxes.chunked(BOXES_ON_SHELF) }
    val back = rememberSceneImage(R.drawable.scene_box_back)

    Bookcase(
        shelves = shelves,
        contentPadding = contentPadding,
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { page = it.boundsInRoot() },
        listState = listState,
    ) { shelf, scale ->
        Box(
            modifier = Modifier
                .size(SceneWidth * scale, ShelfHeight * scale)
                // The shadow of one box falls next to it, and not on the front of the next
                .drawBehind {
                    shelf.indices.forEach { place ->
                        drawSceneAt(back, Offset((boxLeft(place) * scale).toPx(), 0f), (PictureWidth * scale).toPx())
                    }
                },
        ) {
            shelf.forEachIndexed { place, box ->
                BoxOnShelf(
                    box = box,
                    lid = lid,
                    scale = scale,
                    tilt = StickerTilts[(shelves.indexOf(shelf) + place) % StickerTilts.size],
                    onClick = { bounds ->
                        scope.launch { lid.takeOff(box.id, bounds.center.within(page)) }
                        scope.launch {
                            // The lid needn't be out of sight for the comics to come
                            delay(OPENS_AFTER)
                            onOpen(box)
                        }
                    },
                    modifier = Modifier.offset(x = boxLeft(place) * scale),
                )
            }
        }
    }
}

@Composable
private fun BoxOnShelf(
    box: ComicBox,
    lid: BoxLid,
    scale: Float,
    tilt: Float,
    onClick: (Rect) -> Unit,
    modifier: Modifier = Modifier,
) {
    val front = rememberSceneImage(R.drawable.scene_box_front)
    val lidPicture = rememberSceneImage(R.drawable.scene_box_lid)
    val isMoving = lid.boxId == box.id
    val name = box.name
    val count = pluralStringResource(MR.plurals.box_count, box.count, box.count)
    val description = "$name, $count"

    // Small copies, which are in memory by the time that the box is opened or seen again. These wouldn't be waited for
    val arts = box.covers.map { key(it.mangaId) { rememberSpineArt(it) } }

    Box(modifier = modifier.size(PictureWidth * scale, ShelfHeight * scale)) {
        if (isMoving) RisingComics(arts = arts, openness = { lid.openness }, scale = scale)
        Box(
            modifier = Modifier
                .matchParentSize()
                .drawBehind {
                    drawSceneAt(front, Offset.Zero, size.width)
                    val shade = if (isMoving) 1f - lid.openness.coerceIn(0f, 1f) else 1f
                    drawRect(
                        brush = Brush.verticalGradient(
                            listOf(Color.Black.copy(alpha = 0.36f * shade), Color.Transparent),
                            startY = (LidBottom * scale).toPx(),
                            endY = (LidBottom * scale + 4.dp * scale).toPx(),
                        ),
                        topLeft = Offset((BoxLeft * scale).toPx(), (LidBottom * scale).toPx()),
                        size = Size((BoxWidth * scale).toPx(), (4.dp * scale).toPx()),
                    )
                },
        )
        arts.firstOrNull()?.let { art ->
            Box(
                modifier = Modifier
                    .offset(StickerLeft * scale, LabelTop * scale)
                    .size(StickerWidth * scale, LabelHeight * scale)
                    .graphicsLayer {
                        rotationZ = tilt
                        shadowElevation = 3.dp.toPx()
                        shape = Corners.Print
                        clip = true
                    }
                    .drawBehind { drawSmallCover(art, size) },
            )
        }
        Label(
            name = name,
            count = count,
            edge = arts.firstOrNull()?.color ?: SceneColors.Blue,
            scale = scale,
            modifier = Modifier.offset(
                x = (if (box.covers.isEmpty()) StickerLeft else LabelLeft) * scale,
                y = LabelTop * scale,
            ),
            width = if (box.covers.isEmpty()) LabelLeft + LabelWidth - StickerLeft else LabelWidth,
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer {
                    if (!isMoving) return@graphicsLayer
                    val openness = lid.openness
                    translationY = -(LidLift * scale).toPx() * openness
                    rotationZ = LID_TILT * openness
                    alpha = (1.5f - 1.5f * openness).coerceIn(0f, 1f)
                    transformOrigin = TransformOrigin(0.85f, 0.4f)
                }
                .drawBehind { drawSceneAt(lidPicture, Offset.Zero, size.width) },
        )
        var bounds by remember { mutableStateOf(Rect.Zero) }
        Box(
            modifier = Modifier
                .offset(BoxLeft * scale, BoxTop * scale)
                .size(BoxWidth * scale, BoxHeight * scale)
                .onGloballyPositioned { bounds = it.boundsInRoot() }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    enabled = !isMoving,
                    role = Role.Button,
                    onClick = { onClick(bounds) },
                )
                .semantics { contentDescription = description },
        )
    }
}

/** What's glued on the front. Its edge has the colour of the comic next to it. */
@Composable
private fun Label(
    name: String,
    count: String,
    edge: Color,
    scale: Float,
    width: Dp,
    modifier: Modifier = Modifier,
) {
    val title = rememberSpineTitle(
        name = name,
        thickness = NameHeight * scale,
        length = (width - LabelMargin * 2) * scale,
        largest = LargestName * scale,
    )
    Box(
        modifier = modifier
            .size(width * scale, LabelHeight * scale)
            .shadow(elevation = 1.5.dp, shape = RectangleShape)
            .background(LabelPaper)
            .drawBehind {
                drawRect(edge, size = Size(size.width, (LabelEdge * scale).toPx()))
                drawText(
                    textLayoutResult = title,
                    color = SceneColors.Ink,
                    topLeft = Offset((LabelMargin * scale).toPx(), (NameTop * scale).toPx()),
                )
            }
            .clearAndSetSemantics {},
        contentAlignment = Alignment.BottomStart,
    ) {
        val size = with(LocalDensity.current) { (CountSize * scale).toSp() }
        Text(
            text = count,
            modifier = Modifier.padding(start = LabelMargin * scale, bottom = 4.dp * scale),
            color = SceneColors.InkMuted,
            style = TextStyle(fontFamily = AppFontFamily, fontWeight = FontWeight.Medium, fontSize = size),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The first few comics in a box coming up out of it. Whatever is below its edge is behind the front. */
@Composable
private fun RisingComics(arts: List<SpineArt>, openness: () -> Float, scale: Float) {
    arts.withIndex().reversed().forEach { (depth, art) ->
        Box(
            modifier = Modifier
                .offset(
                    x = (if (depth % 2 == 0) ComicLeft else ComicLeft + 4.dp) * scale,
                    y = (ComicTop - 6.dp * depth) * scale,
                )
                .size(ComicWidth * scale, ComicInSight * scale)
                .graphicsLayer {
                    translationY = -(ComicRise * scale).toPx() * openness()
                    shadowElevation = 4.dp.toPx()
                    shape = Corners.Print
                    clip = true
                }
                .drawBehind {
                    drawSmallCover(art, Size(size.width, size.width * COVER_RATIO))
                    drawRect(Color.Black.copy(alpha = 0.04f + 0.14f * depth))
                },
        )
    }
}

private fun DrawScope.drawSmallCover(art: SpineArt, size: Size) {
    val cover = art.cover
    if (cover != null) drawCover(cover, size) else drawRect(art.color)
}

private fun Offset.within(page: Rect): TransformOrigin {
    if (page.isEmpty) return TransformOrigin.Center
    return TransformOrigin((x - page.left) / page.width, (y - page.top) / page.height)
}

/** Where the picture of the box in this [place] on a shelf starts. */
private fun boxLeft(place: Int): Dp = BoxDistance * place - 0.5.dp

private const val OPENS_AFTER = 190L

private const val BOXES_ON_SHELF = 3
private const val COVERS_IN_SIGHT = 3
private const val COVER_RATIO = 1.5f

// Measured on the rendered box, which was looked at in the same way as the shelf. The picture is as tall as a shelf,
// and wider than the box for the shadow next to it
private val PictureWidth = 184.dp
private val BoxDistance = 146.dp
private val BoxLeft = 24.dp
private val BoxTop = 16.dp
private val BoxWidth = 136.dp
private val BoxHeight = 167.dp
private val LidBottom = 74.dp

private val LidLift = 30.dp
private const val LID_TILT = -5f

private val StickerLeft = 31.dp
private val StickerWidth = 46.dp
private val StickerTilts = listOf(1.6f, -1.2f, 0.8f, -0.6f)

private val LabelLeft = 82.dp
private val LabelTop = 100.dp
private val LabelWidth = 72.dp
private val LabelHeight = 69.dp
private val LabelMargin = 5.dp
private val LabelEdge = 5.dp
private val LabelPaper = Color(0xFFFCFBF8)
private val NameTop = 8.dp
private val NameHeight = 46.dp
private val LargestName = 17.dp
private val CountSize = 10.5.dp

private val ComicLeft = 36.dp
private val ComicTop = 64.dp
private val ComicWidth = 112.dp
private val ComicInSight = 90.dp
private val ComicRise = 44.dp
