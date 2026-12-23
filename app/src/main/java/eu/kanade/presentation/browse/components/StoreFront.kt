package eu.kanade.presentation.browse.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import eu.kanade.presentation.manga.components.MangaCover
import eu.kanade.presentation.scene.SceneColors
import eu.kanade.presentation.theme.AppFontFamily
import eu.kanade.tachiyomi.R
import kotlin.math.absoluteValue
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Add
import tachiyomi.domain.manga.model.MangaCover as MangaCoverData
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource

/** How a shop on the street looks: its front, the lettering on its sign and what stands in its window. */
enum class StoreLook(
    @DrawableRes internal val image: Int,
    internal val signFont: FontFamily,
    internal val signSize: Dp,
    internal val signColor: Color,
    internal val signWeight: FontWeight = FontWeight.Normal,
    val windowSize: Int = 3,
) {
    BrickAndAwning(R.drawable.store_splash, FontFamily(Font(R.font.titan_one)), 38.dp, Color(0xFFF6F2E6)),
    PaleStone(R.drawable.store_panel, FontFamily(Font(R.font.alfa_slab_one)), 33.dp, Color(0xFF23262B)),
    GreenTimber(R.drawable.store_ink, FontFamily(Font(R.font.shrikhand)), 36.dp, Color(0xFFF1E8D0)),
    WhiteWithRed(R.drawable.store_longbox, FontFamily(Font(R.font.bebas_neue)), 44.dp, Color(0xFFA3322B)),
    NightViolet(R.drawable.store_midnight, FontFamily(Font(R.font.righteous)), 34.dp, Color(0xFFDCC8FF)),
    TealTile(R.drawable.store_route, FontFamily(Font(R.font.staatliches)), 43.dp, Color(0xFFFFFBEF)),

    /** Comics that are already on the phone. */
    Garage(R.drawable.store_phone, AppFontFamily, 30.dp, Color.White, FontWeight.Bold, windowSize = 2),

    /** Waiting for a source to move in. */
    Vacant(R.drawable.store_add, AppFontFamily, 30.dp, Color(0xFF33383D), FontWeight.Bold, windowSize = 0),
    ;

    companion object {
        private val shops = entries - listOf(Garage, Vacant)

        /**
         * Gives every source a front of its own that stays the same from one visit to the next, except that a shop
         * doesn't look like the one next door or the one across the road. Null stands for the phone itself.
         */
        fun assign(sourceIds: List<Long?>): List<StoreLook> {
            val looks = mutableListOf<StoreLook>()
            sourceIds.forEachIndexed { index, id ->
                if (id == null) {
                    looks += Garage
                    return@forEachIndexed
                }
                val neighbours = listOfNotNull(looks.getOrNull(index - 1), looks.getOrNull(index - 2))
                val first = (id xor (id ushr 32)).toInt().absoluteValue.mod(shops.size)
                looks += List(shops.size) { shops[(first + it) % shops.size] }.first { it !in neighbours }
            }
            return looks
        }
    }
}

/** What the card on the door says. */
enum class DoorSign { Open, Update }

/**
 * A shop front, laid out as it was drawn: [StoreFrontWidth] by [StoreFrontHeight], times [scale]. Whatever holds it
 * decides how much of it can be seen.
 */
@Composable
internal fun StoreFront(
    name: String,
    look: StoreLook,
    window: List<MangaCoverData>,
    door: DoorSign?,
    scale: Float,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .wrapContentSize(align = Alignment.TopStart, unbounded = true)
            .requiredSize(StoreFrontWidth * scale, StoreFrontHeight * scale),
    ) {
        AsyncImage(
            model = look.image,
            contentDescription = null,
            modifier = Modifier.matchParentSize(),
        )
        when (look) {
            StoreLook.Garage -> window.take(look.windowSize).forEachIndexed { index, cover ->
                WindowCover(cover, x = 128.dp + 140.dp * index, y = 222.dp, width = 60.dp, scale = scale)
            }
            StoreLook.Vacant -> VacancyCard(scale)
            else -> {
                window.take(look.windowSize).forEachIndexed { index, cover ->
                    WindowCover(cover, x = 50.dp + 84.dp * index, y = 287.dp, width = 74.dp, scale = scale)
                }
                WindowGlass(scale)
            }
        }
        Sign(name, look, scale)
        if (door != null) DoorCard(door, scale)
    }
}

@Composable
private fun WindowCover(cover: MangaCoverData, x: Dp, y: Dp, width: Dp, scale: Float) {
    MangaCover.Book(
        data = cover,
        modifier = Modifier
            .offset(x * scale, y * scale)
            .size(width * scale, width * 1.5f * scale)
            .shadow(6.dp * scale, WindowCoverShape),
        shape = WindowCoverShape,
    )
}

/** Daylight in the window, which is what makes it a window. */
@Composable
private fun WindowGlass(scale: Float) {
    Box(
        modifier = Modifier
            .offset(40.dp * scale, 206.dp * scale)
            .size(262.dp * scale, 196.dp * scale)
            .drawBehind {
                drawRect(
                    Brush.linearGradient(
                        0.08f to Color.Transparent,
                        0.09f to Color.White.copy(alpha = 0.24f),
                        0.27f to Color.White.copy(alpha = 0.10f),
                        0.28f to Color.Transparent,
                        0.40f to Color.Transparent,
                        0.41f to Color.White.copy(alpha = 0.13f),
                        0.52f to Color.Transparent,
                        start = Offset(0f, size.height * 0.1f),
                        end = Offset(size.width, size.height * 0.75f),
                    ),
                )
            },
    )
}

@Composable
private fun Sign(name: String, look: StoreLook, scale: Float) {
    // The sign is part of the building, so its lettering ignores the size chosen for reading
    val density = LocalDensity.current
    fun Dp.fixed(): TextUnit = with(density) { toSp() }
    Box(
        modifier = Modifier
            .offset(34.dp * scale, 86.dp * scale)
            .size(407.dp * scale, 60.dp * scale)
            .padding(horizontal = 14.dp * scale),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = name,
            style = TextStyle(
                color = look.signColor,
                fontFamily = look.signFont,
                fontWeight = look.signWeight,
                textAlign = TextAlign.Center,
                shadow = Shadow(
                    color = Color.Black.copy(alpha = 0.28f),
                    offset = Offset(0f, with(density) { (2.dp * scale).toPx() }),
                    blurRadius = with(density) { (2.dp * scale).toPx() },
                ),
            ),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            autoSize = TextAutoSize.StepBased(
                minFontSize = (16.dp * scale).fixed(),
                maxFontSize = (look.signSize * scale).fixed(),
                stepSize = (1.dp * scale).fixed(),
            ),
        )
    }
}

@Composable
private fun DoorCard(sign: DoorSign, scale: Float) {
    val isUpdate = sign == DoorSign.Update
    val density = LocalDensity.current
    Box(
        modifier = Modifier
            .offset(343.dp * scale, 261.dp * scale)
            .size(72.dp * scale, 30.dp * scale)
            .shadow(3.dp * scale, DoorCardShape)
            .background(if (isUpdate) SceneColors.Blue else Color.White, DoorCardShape),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = stringResource(if (isUpdate) MR.strings.store_update else MR.strings.store_open),
            style = TextStyle(
                color = if (isUpdate) Color.White else SceneColors.Ink,
                fontFamily = AppFontFamily,
                fontWeight = FontWeight.Bold,
            ),
            maxLines = 1,
            softWrap = false,
            autoSize = with(density) {
                TextAutoSize.StepBased(
                    minFontSize = (8.dp * scale).toSp(),
                    maxFontSize = (17.dp * scale).toSp(),
                    stepSize = (0.5.dp * scale).toSp(),
                )
            },
        )
    }
}

@Composable
private fun BoxScope.VacancyCard(scale: Float) {
    Box(
        modifier = Modifier
            .align(Alignment.TopStart)
            .offset(111.dp * scale, 232.dp * scale)
            .size(120.dp * scale)
            .rotate(-2f)
            .shadow(5.dp * scale, DoorCardShape)
            .background(Color.White, DoorCardShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = MaterialSymbols.Rounded.Add,
            contentDescription = null,
            modifier = Modifier.size(76.dp * scale),
            tint = SceneColors.Blue,
        )
    }
}

private val WindowCoverShape = RoundedCornerShape(1.5.dp)
private val DoorCardShape = RoundedCornerShape(3.dp)

internal val StoreFrontWidth = 475.dp
internal val StoreFrontHeight = 751.dp
