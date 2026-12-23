package eu.kanade.presentation.browse

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.foundation.lazy.LazyListScope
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.design.Corners
import eu.kanade.presentation.design.Motion
import eu.kanade.presentation.design.Print
import eu.kanade.presentation.design.Space
import eu.kanade.presentation.manga.components.MangaCover
import eu.kanade.presentation.scene.SceneColors
import eu.kanade.presentation.scene.SceneWidth
import eu.kanade.presentation.scene.drawSceneTiles
import eu.kanade.presentation.scene.drawSheen
import eu.kanade.presentation.scene.orSceneWidth
import eu.kanade.presentation.scene.rememberSceneImage
import eu.kanade.presentation.scene.sceneCount
import eu.kanade.presentation.scene.statusBarHeight
import eu.kanade.tachiyomi.R
import kotlin.math.ceil
import tachiyomi.domain.manga.model.MangaCover as CoverData

/** How the racks of a comic shop's wall are drawn on a page of a certain width. */
@Immutable
internal class RackStyle(
    val rack: ImageBitmap,
    val lip: ImageBitmap,
    val top: ImageBitmap,
    val floor: ImageBitmap,
    val scale: Float,
    val columns: Int,
) {
    val rackHeight = RackHeight * scale
    val comicWidth = ComicWidth * scale

    /** How many racks it takes to fill [height], not counting the floor. */
    fun racksIn(height: Dp): Int = ceil((height - FloorHeight * scale) / rackHeight).toInt().coerceAtLeast(1)

    fun racksFor(comics: Int): Int = ceil(comics / columns.toFloat()).toInt()
}

@Composable
internal fun rememberRackStyle(pageWidth: Dp): RackStyle {
    val rack = rememberSceneImage(R.drawable.scene_wire_row)
    val lip = rememberSceneImage(R.drawable.scene_wire_lip)
    val top = rememberSceneImage(R.drawable.scene_wire_top)
    val floor = rememberSceneImage(R.drawable.scene_wire_floor)
    return remember(pageWidth, rack, lip, top, floor) {
        val width = pageWidth.orSceneWidth()
        val columns = sceneCount(width.value, unit = PlaceWidth.value, atLeast = 3)
        RackStyle(
            rack = rack,
            lip = lip,
            top = top,
            floor = floor,
            scale = width / (PlaceWidth * columns),
            columns = columns,
        )
    }
}

/** The rack behind whatever is on it, and the wire along its front that keeps the comics in. */
internal fun Modifier.rack(style: RackStyle): Modifier = drawWithContent {
    val tileWidth = (SceneWidth * style.scale).toPx()
    drawSceneTiles(style.rack, tileWidth, height = tileWidth * style.rack.height / style.rack.width)
    drawContent()
    val lipHeight = tileWidth * style.lip.height / style.lip.width
    drawSceneTiles(style.lip, tileWidth, top = style.rackHeight.toPx() - lipHeight)
}

/** The wall above the first rack, which the header is in front of. */
internal fun LazyListScope.wallTop(height: Dp, style: RackStyle) {
    item(key = "top", contentType = "top") {
        Spacer(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .drawBehind {
                    val tileWidth = (SceneWidth * style.scale).toPx()
                    val tileHeight = tileWidth * style.top.height / style.top.width
                    drawSceneTiles(style.top, tileWidth, top = size.height - tileHeight)
                },
        )
    }
}

internal fun LazyListScope.wallFloor(style: RackStyle) {
    item(key = "floor", contentType = "floor") {
        Spacer(
            modifier = Modifier
                .fillMaxWidth()
                .height(FloorHeight * style.scale)
                .drawBehind { drawSceneTiles(style.floor, (SceneWidth * style.scale).toPx(), height = size.height) },
        )
    }
}

internal fun LazyListScope.racks(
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
                .height(style.rackHeight),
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

/**
 * A comic in a rack, facing out.
 *
 * @param isHeld leaves its place empty.
 * @param copies draws the edges of others behind it.
 * @param extras goes on top of its cover.
 */
@Composable
internal fun RackComic(
    cover: CoverData,
    name: String,
    isHeld: Boolean,
    style: RackStyle,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    state: String? = null,
    copies: Int = 1,
    extras: @Composable BoxScope.() -> Unit = {},
) {
    val presence by animateFloatAsState(if (isHeld) 0f else 1f, Motion.pickUp(), label = "comic")
    Box(
        modifier = modifier
            .size(style.comicWidth, style.comicWidth * 1.5f)
            .graphicsLayer {
                alpha = presence.coerceIn(0f, 1f)
                translationY = -(1f - presence) * 20.dp.toPx()
            }
            .drawBehind {
                for (copy in (copies.coerceAtMost(MOST_COPIES) - 1) downTo 1) {
                    val shift = (copy * 3f).dp.toPx()
                    translate(left = shift, top = -shift / 2f) {
                        drawRect(CopyColor)
                        drawRect(CopyEdge, style = Stroke(1.dp.toPx() / 2f))
                    }
                }
            }
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = !isHeld,
                role = Role.Button,
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .semantics {
                contentDescription = name
                if (state != null) stateDescription = state
            },
    ) {
        MangaCover.Book(
            data = cover,
            modifier = Modifier
                .fillMaxSize()
                .shadow(5.dp, Corners.Print)
                .drawWithContent {
                    drawContent()
                    drawSheen(size)
                },
            shape = Corners.Print,
        )
        extras()
    }
}

/**
 * A round sticker, clear of the wire along the front of the rack.
 *
 * @param isOnTop puts it in the top corner, for comics that have something in the bottom one.
 */
@Composable
internal fun BoxScope.RackBadge(
    icon: ImageVector,
    style: RackStyle,
    color: Color = SceneColors.Blue,
    isOnTop: Boolean = false,
) {
    Icon(
        imageVector = icon,
        contentDescription = null,
        modifier = Modifier
            .align(if (isOnTop) Alignment.TopEnd else Alignment.BottomEnd)
            .offset(x = 4.dp, y = if (isOnTop) (-4).dp else (-19).dp * style.scale)
            .size(Space.Wide)
            .shadow(2.dp, Corners.Button)
            .background(color, Corners.Button)
            .padding(Space.Small),
        tint = Color.White,
    )
}

/** The white card a shop clips to the front of a rack. */
@Composable
private fun ShelfCard(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier
            .shadow(2.dp, Corners.Print)
            .background(Color.White)
            .padding(horizontal = 9.dp, vertical = 2.5.dp),
        color = SceneColors.Ink,
        style = Print.Tag,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** What stays at the top of a wall while its racks scroll by underneath. */
@Composable
internal fun BoxScope.WallHeader(height: Dp, content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier = Modifier
            .align(Alignment.TopStart)
            .fillMaxWidth()
            .height(height + 8.dp)
            .background(
                Brush.verticalGradient(
                    0f to SceneColors.Wall,
                    0.80f to SceneColors.Wall,
                    1f to SceneColors.Wall.copy(alpha = 0f),
                ),
            )
            .padding(start = Space.Medium, top = statusBarHeight() + 2.dp, end = Space.Medium),
        content = content,
    )
}

/** A notice pinned to the wall. */
@Composable
internal fun WallCard(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .widthIn(max = 355.dp)
            .shadow(6.dp, Corners.Card)
            .background(Color.White)
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.Medium),
    ) {
        content()
    }
}

@Composable
internal fun CardMessage(text: String) {
    Text(
        text = text,
        color = SceneColors.Ink,
        style = Print.Body,
        fontWeight = FontWeight.Medium,
        textAlign = TextAlign.Center,
        maxLines = 6,
        overflow = TextOverflow.Ellipsis,
    )
}

/** The room a [WallHeader] needs, below the status bar. */
internal val WallHeaderHeight = 60.dp

private val CopyColor = Color(0xFFF3F1EB)
private val CopyEdge = Color(0x66000000)
private const val MOST_COPIES = 3

// Measured on the rendered wall
private val PlaceWidth: Dp = SceneWidth / 5
private val ComicWidth = 82.dp
private val RackHeight = 140.dp
private val RackMargin = 13.dp
private val ComicTop = 11.dp
private val FloorHeight = 184.dp
