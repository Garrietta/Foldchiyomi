package eu.kanade.presentation.scene

import android.graphics.Matrix
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import eu.kanade.tachiyomi.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import tachiyomi.domain.manga.model.MangaCover
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/** Archivo Condensed (SIL Open Font License), narrow enough for a title to be read down a spine. */
val SpineFontFamily = FontFamily(Font(R.font.archivo_condensed_bold, FontWeight.Bold))

/** A long run makes a thick book. */
fun spineThickness(issues: Long): Dp = (28 + issues * 0.8f).roundToInt().coerceAtMost(60).dp

/** Sets [name] as large as it goes along a spine, over two or three lines when the spine is wide enough for them. */
@Composable
internal fun rememberSpineTitle(name: String, thickness: Dp, length: Dp, largest: Dp): TextLayoutResult {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer(cacheSize = 0)
    return remember(name, thickness, length, largest, density, measurer) {
        measurer.fitSpineTitle(density, name, thickness, length, largest)
    }
}

private fun TextMeasurer.fitSpineTitle(
    density: Density,
    name: String,
    thickness: Dp,
    length: Dp,
    largest: Dp,
): TextLayoutResult {
    var fontSize = largest
    while (fontSize > SmallestSpineTitle) {
        val result = measureSpineTitle(density, name, thickness, length, fontSize)
        if (!result.hasVisualOverflow && !result.breaksWords(name)) return result
        fontSize -= 1.dp
    }
    return measureSpineTitle(density, name, thickness, length, SmallestSpineTitle)
}

private fun TextMeasurer.measureSpineTitle(
    density: Density,
    name: String,
    thickness: Dp,
    length: Dp,
    fontSize: Dp,
): TextLayoutResult = with(density) {
    measure(
        text = name,
        style = TextStyle(
            fontFamily = SpineFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = fontSize.toSp(),
            lineHeight = (fontSize * SPINE_LINE_HEIGHT).toSp(),
        ),
        overflow = TextOverflow.Ellipsis,
        maxLines = ((thickness - 5.dp) / (fontSize * SPINE_LINE_HEIGHT)).toInt().coerceIn(1, 3),
        constraints = Constraints(maxWidth = length.roundToPx().coerceAtLeast(1)),
    )
}

private fun TextLayoutResult.breaksWords(text: String): Boolean {
    return (0 until lineCount - 1).any { line ->
        val last = text.getOrNull(getLineEnd(line) - 1)
        last != null && last.isLetterOrDigit()
    }
}

/** A comic seen edge on, [size] large, with its top left corner at the origin. */
internal fun DrawScope.drawSpine(
    size: Size,
    art: SpineArt,
    title: TextLayoutResult,
    titleTop: Float,
    pictureHeight: Float,
    light: Brush,
) = clipRect(0f, 0f, size.width, size.height) {
    drawRect(art.color, size = size)
    art.cover?.let { cover ->
        // The cover carries on around the spine, faded out before it reaches the title
        val zoomedWidth = max(size.width * 1.7f, pictureHeight * 1.76f)
        val sourcePerPixel = cover.width / zoomedWidth
        val sourceWidth = (size.width * sourcePerPixel).coerceAtMost(cover.width.toFloat())
        val sourceHeight = (pictureHeight * sourcePerPixel).coerceAtMost(cover.height.toFloat())
        val top = size.height - pictureHeight
        drawImage(
            image = cover,
            srcOffset = IntOffset(
                x = ((cover.width - sourceWidth) / 2f).toInt(),
                y = ((cover.height - sourceHeight) * 0.42f).toInt(),
            ),
            srcSize = IntSize(sourceWidth.toInt().coerceAtLeast(1), sourceHeight.toInt().coerceAtLeast(1)),
            dstOffset = IntOffset(0, top.toInt()),
            dstSize = IntSize(ceil(size.width).toInt(), ceil(pictureHeight).toInt() + 1),
            filterQuality = FilterQuality.Medium,
        )
        drawRect(
            brush = Brush.verticalGradient(
                0f to art.color,
                0.5f to art.color.copy(alpha = 0f),
                startY = top - 1f,
                endY = size.height,
            ),
            topLeft = Offset(0f, top - 1f),
            size = Size(size.width, pictureHeight + 1f),
        )
    }
    withTransform(
        {
            translate(size.width, titleTop)
            rotate(90f, Offset.Zero)
        },
    ) {
        drawText(title, color = art.ink, topLeft = Offset(0f, (size.width - title.size.height) / 2f))
    }
    drawRect(light, size = size)
}

/** Fills [size] with [image], cropped at the edges if it isn't the shape of a comic. */
internal fun DrawScope.drawCover(image: ImageBitmap, size: Size) {
    val scale = max(size.width / image.width, size.height / image.height)
    val sourceWidth = (size.width / scale).coerceAtMost(image.width.toFloat())
    val sourceHeight = (size.height / scale).coerceAtMost(image.height.toFloat())
    drawImage(
        image = image,
        srcOffset = IntOffset(
            ((image.width - sourceWidth) / 2f).toInt(),
            ((image.height - sourceHeight) / 2f).toInt(),
        ),
        srcSize = IntSize(sourceWidth.toInt().coerceAtLeast(1), sourceHeight.toInt().coerceAtLeast(1)),
        dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
        filterQuality = FilterQuality.High,
    )
}

/** Shop light on a glossy cover. */
internal fun DrawScope.drawSheen(size: Size) {
    val across = Offset(0.927f, 0.375f)
    val reach = (size.width * across.x + size.height * across.y) / 2f
    val center = Offset(size.width / 2f, size.height / 2f)
    drawRect(
        brush = Brush.linearGradient(
            0f to Color.White.copy(alpha = 0.26f),
            0.26f to Color.White.copy(alpha = 0.04f),
            0.58f to Color.Transparent,
            0.59f to Color.White.copy(alpha = 0.11f),
            0.80f to Color.Transparent,
            start = center - across * reach,
            end = center + across * reach,
        ),
        size = size,
    )
}

private fun DrawScope.drawSoftShadow(center: Offset, radiusX: Float, radiusY: Float, alpha: Float) {
    withTransform({ scale(1f, radiusY / radiusX, center) }) {
        drawCircle(
            brush = Brush.radialGradient(
                0f to Color.Black.copy(alpha = alpha),
                0.55f to Color.Black.copy(alpha = alpha * 0.62f),
                1f to Color.Transparent,
                center = center,
                radius = radiusX,
            ),
            radius = radiusX,
            center = center,
        )
    }
}

/** What to print on a cover that couldn't be loaded. */
@Composable
private fun rememberPlainTitle(name: String, width: Dp): TextLayoutResult {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer(cacheSize = 0)
    return remember(name, width, density, measurer) {
        with(density) {
            measurer.measure(
                text = name,
                style = TextStyle(
                    fontFamily = SpineFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = (width / 8).toSp(),
                    lineHeight = (width / 7.4f).toSp(),
                ),
                overflow = TextOverflow.Ellipsis,
                maxLines = 5,
                constraints = Constraints(maxWidth = (width * 0.84f).roundToPx()),
            )
        }
    }
}

private fun DrawScope.drawFront(size: Size, cover: CoverImage, art: SpineArt, plainTitle: TextLayoutResult) {
    val image = cover.image
    if (image != null) {
        drawCover(image, size)
    } else {
        drawRect(art.color, size = size)
        if (cover.isMissing) {
            drawText(plainTitle, color = art.ink, topLeft = Offset(size.width * 0.08f, size.width * 0.12f))
        }
    }
}

@Composable
private fun Modifier.comicSurface(name: String, onClickLabel: String, onClick: () -> Unit): Modifier {
    return this
        .clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClickLabel = onClickLabel,
            role = Role.Button,
            onClick = onClick,
        )
        .semantics { contentDescription = name }
}

/** A thin comic held flat to the front. */
@Composable
fun ComicInHand(
    cover: MangaCover,
    name: String,
    width: Dp,
    onClickLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val coverImage = rememberCoverImage(cover, with(LocalDensity.current) { width.roundToPx() })
    val art = rememberSpineArt(cover)
    val plainTitle = rememberPlainTitle(name, width)
    Box(
        modifier = modifier
            .size(width, width * COMIC_RATIO)
            .comicSurface(name, onClickLabel, onClick)
            .drawBehind {
                drawSoftShadow(
                    center = Offset(size.width / 2f + 8.dp.toPx(), size.height + 1.dp.toPx()),
                    radiusX = size.width / 2f + 34.dp.toPx(),
                    radiusY = 14.dp.toPx(),
                    alpha = 0.5f,
                )
                for (step in 1..6) {
                    val spread = (step * 2.6f).dp.toPx()
                    drawRoundRect(
                        color = Color.Black.copy(alpha = 0.045f),
                        topLeft = Offset(6.dp.toPx() - spread / 2f, 9.dp.toPx() - spread / 2f),
                        size = Size(size.width + spread, size.height - 7.dp.toPx() + spread / 2f),
                        cornerRadius = CornerRadius(spread),
                    )
                }
                drawFront(size, coverImage, art, plainTitle)
                drawSheen(size)
            },
    )
}

/** The whole run of a series bound as one book, turned a little so that its spine shows. */
@Composable
fun BookInHand(
    cover: MangaCover,
    name: String,
    issues: Long,
    width: Dp,
    onClickLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val height = width * COMIC_RATIO
    val thickness = spineThickness(issues)
    val pictureHeight = height / 4
    val titleTop = 20.dp
    val coverImage = rememberCoverImage(
        cover = cover,
        widthPx = with(LocalDensity.current) { width.roundToPx() },
        forScreen = false,
    )
    val art = rememberSpineArt(cover)
    val plainTitle = rememberPlainTitle(name, width)
    val spineTitle = rememberSpineTitle(
        name = name,
        thickness = thickness,
        length = height - pictureHeight - titleTop - 10.dp,
        largest = min(thickness * 0.56f, 27.dp),
    )
    // Drawn once and off screen: turned and tapered pictures are the kind of thing that not every graphics chip gets
    // right, and there's no need to work it all out again for every frame that the book is moved in
    val density = LocalDensity.current
    val picture by produceState<BookPicture?>(null, coverImage, art, plainTitle, spineTitle, density) {
        if (coverImage.image == null && !coverImage.isMissing) return@produceState
        value = withContext(Dispatchers.Default) {
            drawBook(
                density = density,
                bookSize = with(density) { Size(width.toPx(), height.toPx()) },
                thickness = with(density) { thickness.toPx() },
                spine = { spineSize ->
                    drawSpine(
                        size = spineSize,
                        art = art,
                        title = spineTitle,
                        titleTop = titleTop.toPx(),
                        pictureHeight = pictureHeight.toPx(),
                        light = Brush.horizontalGradient(
                            listOf(Color.Black.copy(alpha = 0.42f), Color.Black.copy(alpha = 0.12f)),
                            endX = spineSize.width,
                        ),
                    )
                },
                front = { frontSize ->
                    drawFront(frontSize, coverImage, art, plainTitle)
                    drawSheen(frontSize)
                },
            )
        }
    }
    Box(
        modifier = modifier
            .size(width, height)
            .comicSurface(name, onClickLabel, onClick)
            .drawBehind {
                val book = picture ?: return@drawBehind
                drawSoftShadow(
                    center = Offset(size.width * 0.46f, size.height - 2.dp.toPx()),
                    radiusX = size.width / 2f + 30.dp.toPx(),
                    radiusY = 17.dp.toPx(),
                    alpha = 0.72f,
                )
                drawImage(book.image, topLeft = book.topLeft)
            },
    )
}

@Immutable
private class BookPicture(val image: ImageBitmap, val topLeft: Offset)

private fun drawBook(
    density: Density,
    bookSize: Size,
    thickness: Float,
    spine: DrawScope.(Size) -> Unit,
    front: DrawScope.(Size) -> Unit,
): BookPicture {
    val pose = with(density) { BookPose(bookSize, thickness, BookViewingDistance.toPx()) }
    val left = floor(pose.corners.minOf { it.x }) - 1f
    val top = floor(pose.corners.minOf { it.y }) - 1f
    val image = ImageBitmap(
        width = ceil(pose.corners.maxOf { it.x } - left).toInt() + 1,
        height = ceil(pose.corners.maxOf { it.y } - top).toInt() + 1,
    )
    CanvasDrawScope().draw(
        density = density,
        layoutDirection = LayoutDirection.Ltr,
        canvas = Canvas(image),
        size = Size(image.width.toFloat(), image.height.toFloat()),
    ) {
        translate(-left, -top) {
            val spineSize = Size(thickness, bookSize.height)
            drawOnto(spineSize, pose.spine) { spine(spineSize) }
            val topSize = Size(bookSize.width, thickness)
            drawOnto(topSize, pose.top) { drawPages(topSize) }
            drawOnto(bookSize, pose.front) { front(bookSize) }
        }
    }
    return BookPicture(image, Offset(left, top))
}

private fun DrawScope.drawPages(area: Size) {
    drawRect(Color(0xFFEFEBE2), size = area)
    val gap = 2.dp.toPx()
    var y = gap
    while (y < area.height) {
        drawLine(Color(0xFFCFC9BC), Offset(0f, y), Offset(area.width, y), strokeWidth = gap / 2.4f)
        y += gap
    }
}

/** Corners from the top left, clockwise as seen from outside. */
@Immutable
private class Corners(val topLeft: Offset, val topRight: Offset, val bottomRight: Offset, val bottomLeft: Offset)

/** Where the corners of a book end up once it's turned to show its spine and tipped to show its top. */
private class BookPose(size: Size, thickness: Float, private val distance: Float) {
    private val center = Offset(size.width / 2f, size.height / 2f)

    // Seen from a little above and to the left of its middle
    private val eye = Offset(size.width * -0.1f, size.height * -0.2f)

    private val x = size.width / 2f
    private val y = size.height / 2f
    private val z = thickness / 2f

    val front = Corners(project(-x, -y, z), project(x, -y, z), project(x, y, z), project(-x, y, z))
    val spine = Corners(project(-x, -y, -z), project(-x, -y, z), project(-x, y, z), project(-x, y, -z))
    val top = Corners(project(-x, -y, -z), project(x, -y, -z), project(x, -y, z), project(-x, -y, z))

    val corners: List<Offset> = listOf(front, spine, top)
        .flatMap { listOf(it.topLeft, it.topRight, it.bottomRight, it.bottomLeft) }

    private fun project(x: Float, y: Float, z: Float): Offset {
        val turnedX = x * turnCos + z * turnSin
        val turnedZ = z * turnCos - x * turnSin
        val tippedY = y * tipCos - turnedZ * tipSin
        val tippedZ = y * tipSin + turnedZ * tipCos
        val nearness = distance / (distance - tippedZ)
        return center + eye + Offset(turnedX - eye.x, tippedY - eye.y) * nearness
    }

    private companion object {
        private val turn = Math.toRadians(27.0)
        private val tip = Math.toRadians(-3.0)
        val turnCos = cos(turn).toFloat()
        val turnSin = sin(turn).toFloat()
        val tipCos = cos(tip).toFloat()
        val tipSin = sin(tip).toFloat()
    }
}

/** Draws a flat picture of size [source] on to a face of a turned object. */
private inline fun DrawScope.drawOnto(source: Size, face: Corners, draw: DrawScope.() -> Unit) {
    val matrix = Matrix()
    matrix.setPolyToPoly(
        floatArrayOf(0f, 0f, source.width, 0f, source.width, source.height, 0f, source.height),
        0,
        floatArrayOf(
            face.topLeft.x,
            face.topLeft.y,
            face.topRight.x,
            face.topRight.y,
            face.bottomRight.x,
            face.bottomRight.y,
            face.bottomLeft.x,
            face.bottomLeft.y,
        ),
        0,
        4,
    )
    val canvas = drawContext.canvas.nativeCanvas
    canvas.save()
    canvas.concat(matrix)
    draw()
    canvas.restore()
}

const val COMIC_RATIO = 1.5f

private const val SPINE_LINE_HEIGHT = 1.04f
private val SmallestSpineTitle = 9.dp
private val BookViewingDistance = 1500.dp
