package eu.kanade.presentation.scene

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.edit
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import tachiyomi.domain.manga.model.MangaCover
import kotlin.math.max
import kotlin.math.min

/** What a comic looks like edge on: the main colour of its cover, and a small copy of the cover itself. */
@Immutable
data class SpineArt(
    val color: Color,
    val cover: ImageBitmap?,
) {
    val ink: Color = if (color.luminance() > LIGHT_SPINE) SceneColors.Ink else Color.White

    private companion object {
        const val LIGHT_SPINE = 0.36f
    }
}

@Composable
fun rememberSpineArt(cover: MangaCover): SpineArt {
    val context = LocalContext.current
    val key = cover.spineKey()
    var art by remember(cover.mangaId) {
        mutableStateOf(SpineArtStore.get(key) ?: SpineArt(SpineArtStore.knownColor(context, cover), null))
    }
    LaunchedEffect(key) {
        (SpineArtStore.get(key) ?: SpineArtStore.load(context, key, cover))?.let { art = it }
    }
    return art
}

@Immutable
data class CoverImage(
    val image: ImageBitmap?,
    /** True once it's clear that there is no cover to wait for. */
    val isMissing: Boolean = false,
)

/**
 * A cover as large as it is about to be drawn.
 *
 * @param forScreen false when it's going to be drawn into another picture first.
 */
@Composable
fun rememberCoverImage(cover: MangaCover, widthPx: Int, forScreen: Boolean = true): CoverImage {
    val context = LocalContext.current
    // Kept while the same comic's cover is loaded again, as it is when the comic joins the library
    var state by remember(cover.mangaId) { mutableStateOf(CoverImage(null)) }
    LaunchedEffect(cover, widthPx, forScreen) {
        val image = loadCover(context, cover, widthPx, forScreen)?.asImageBitmap() ?: state.image
        state = CoverImage(image, isMissing = image == null)
    }
    return state
}

private suspend fun loadCover(context: Context, cover: MangaCover, width: Int, forScreen: Boolean): Bitmap? {
    val request = ImageRequest.Builder(context)
        .data(cover)
        .size(width, width * 3 / 2)
        .allowHardware(forScreen)
        .build()
    return withContext(Dispatchers.IO) { context.imageLoader.execute(request).image?.toBitmap() }
}

private fun MangaCover.spineKey() = "$mangaId;$lastModified;${url.hashCode()}"

private object SpineArtStore {

    private val arts = LruCache<String, SpineArt>(ARTS_KEPT)

    // Kept between runs, so that the shelves don't change colour while the covers load
    private var colors: SharedPreferences? = null

    private fun colors(context: Context): SharedPreferences {
        return colors ?: context.applicationContext
            .getSharedPreferences("spine_colors", Context.MODE_PRIVATE)
            .also { colors = it }
    }

    fun get(key: String): SpineArt? = arts.get(key)

    fun knownColor(context: Context, cover: MangaCover): Color {
        val stored = colors(context).getInt(cover.mangaId.toString(), 0)
        return if (stored != 0) Color(stored) else plainColors[cover.mangaId.mod(plainColors.size)]
    }

    suspend fun load(context: Context, key: String, cover: MangaCover): SpineArt? {
        val bitmap = loadCover(context, cover, COVER_WIDTH, forScreen = false) ?: return null
        return withContext(Dispatchers.Default) {
            val color = mainColor(bitmap) ?: plainColors.first()
            val known = colors(context)
            // The whole file is written every time, so not for a colour that's in there already
            if (known.getInt(cover.mangaId.toString(), 0) != color.toArgb()) {
                known.edit { putInt(cover.mangaId.toString(), color.toArgb()) }
            }
            SpineArt(color, bitmap.asImageBitmap()).also { arts.put(key, it) }
        }
    }

    private const val ARTS_KEPT = 240
    private const val COVER_WIDTH = 120

    private val plainColors = listOf(
        Color(0xFF2F3E4E),
        Color(0xFF6B3A34),
        Color(0xFF3B5545),
        Color(0xFF594A6B),
        Color(0xFF7A6340),
    )
}

/**
 * The colour a printer would pick for the spine: the one the cover has most of, with some preference for actual
 * colours over the black, white and grey that nearly every cover is full of.
 */
internal fun mainColor(bitmap: Bitmap): Color? {
    val step = max(1, min(bitmap.width, bitmap.height) / 60)
    val weight = FloatArray(BUCKETS)
    val count = IntArray(BUCKETS)
    val red = LongArray(BUCKETS)
    val green = LongArray(BUCKETS)
    val blue = LongArray(BUCKETS)
    val row = IntArray(bitmap.width)
    for (y in 0 until bitmap.height step step) {
        bitmap.getPixels(row, 0, bitmap.width, 0, y, bitmap.width, 1)
        for (x in 0 until bitmap.width step step) {
            val pixel = row[x]
            val r = pixel shr 16 and 0xFF
            val g = pixel shr 8 and 0xFF
            val b = pixel and 0xFF
            val high = max(r, max(g, b))
            val low = min(r, min(g, b))
            val bucket = (r shr 5 shl 6) or (g shr 5 shl 3) or (b shr 5)
            val colorfulness = (high - low) / 255f
            weight[bucket] += when {
                high < NEAR_BLACK || low > NEAR_WHITE -> 0.12f
                else -> 0.35f + colorfulness
            }
            count[bucket]++
            red[bucket] += r.toLong()
            green[bucket] += g.toLong()
            blue[bucket] += b.toLong()
        }
    }
    val best = weight.indices.maxBy { weight[it] }
    if (count[best] == 0) return null

    val hsv = FloatArray(3)
    android.graphics.Color.RGBToHSV(
        (red[best] / count[best]).toInt(),
        (green[best] / count[best]).toInt(),
        (blue[best] / count[best]).toInt(),
        hsv,
    )
    hsv[1] = hsv[1].coerceAtMost(0.74f)
    hsv[2] = hsv[2].coerceIn(0.16f, 0.90f)
    return Color(android.graphics.Color.HSVToColor(hsv))
}

private const val BUCKETS = 512
private const val NEAR_BLACK = 34
private const val NEAR_WHITE = 222
