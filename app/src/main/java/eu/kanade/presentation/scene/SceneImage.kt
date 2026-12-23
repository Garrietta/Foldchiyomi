package eu.kanade.presentation.scene

import android.content.res.Resources
import android.util.LruCache
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.R
import kotlin.math.ceil
import kotlin.math.roundToInt

/** Every scene was rendered for a page this wide; measurements in a scene are in these units. */
val SceneWidth = 475.dp

/** Scenes are few, large and shown on every visit, so they are kept rather than decoded each time. */
private val sceneImages = LruCache<Int, ImageBitmap>(SCENES_KEPT)

@Composable
fun rememberSceneImage(@DrawableRes id: Int): ImageBitmap {
    val resources = LocalResources.current
    return remember(id, resources) { loadSceneImage(resources, id) }
}

// One at a time, so that a page that needs a picture that's being decoded waits for it instead of decoding it as well
private fun loadSceneImage(resources: Resources, @DrawableRes id: Int): ImageBitmap = synchronized(sceneImages) {
    sceneImages.get(id)
        ?: ImageBitmap.imageResource(resources, id).also { sceneImages.put(id, it) }
}

/** Decodes what the first page of the app is drawn with. To be called off the main thread, as early as possible. */
fun preloadFirstScene(resources: Resources) {
    loadSceneImage(resources, R.drawable.scene_shelf)
    loadSceneImage(resources, R.drawable.scene_shelf_ledge)
    loadSceneImage(resources, R.drawable.scene_box_back)
    loadSceneImage(resources, R.drawable.scene_box_front)
    loadSceneImage(resources, R.drawable.scene_box_lid)
}

/**
 * The width to lay a scene out for. A page can have no width for a moment while the window changes size, and anything
 * scaled to that would have no height either, so that no number of shelves could fill the page.
 */
fun Dp.orSceneWidth(): Dp = if (this > 0.dp) this else SceneWidth

/** How many scenes fit side by side in [widthDp] before they'd be stretched out of proportion. */
fun sceneCount(widthDp: Float, unit: Float = SceneWidth.value, atLeast: Int = 1): Int {
    return (widthDp / unit).roundToInt().coerceAtLeast(atLeast)
}

/** Draws [image] [height] pixels tall from [top], repeated every [tileWidth] pixels until the width is full. */
fun DrawScope.drawSceneTiles(
    image: ImageBitmap,
    tileWidth: Float,
    top: Float = 0f,
    height: Float = tileWidth * image.height / image.width,
    alpha: Float = 1f,
) {
    var left = 0f
    while (left < size.width - 1f) {
        val x = left.roundToInt()
        drawImage(
            image = image,
            dstOffset = IntOffset(x, top.roundToInt()),
            dstSize = IntSize(
                width = ceil(left + tileWidth).toInt() - x,
                height = (top + height).roundToInt() - top.roundToInt(),
            ),
            alpha = alpha,
            filterQuality = FilterQuality.Medium,
        )
        left += tileWidth
    }
}

/** Draws the whole of [image] over a box, however small a part of it is on screen. */
fun DrawScope.drawSceneAt(image: ImageBitmap, topLeft: Offset, width: Float) {
    drawImage(
        image = image,
        dstOffset = IntOffset(topLeft.x.roundToInt(), topLeft.y.roundToInt()),
        dstSize = IntSize(width.roundToInt(), (width * image.height / image.width).roundToInt()),
        filterQuality = FilterQuality.Medium,
    )
}

private const val SCENES_KEPT = 11
