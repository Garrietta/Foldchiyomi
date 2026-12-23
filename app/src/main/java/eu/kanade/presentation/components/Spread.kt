package eu.kanade.presentation.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.min

/** True for a screen laid out on one page of the open phone, with half the width of the window. */
val LocalOnSpreadPage = compositionLocalOf { false }

/** The width of one page of the open phone, so that two pages meet at the fold. */
@Composable
fun spreadPageWidth(): Dp {
    val containerWidth = LocalWindowInfo.current.containerSize.width
    return with(LocalDensity.current) { (containerWidth / 2f).toDp() }
}

/** The page falling away into the fold, on its inner edge. */
fun Modifier.spineShadow(atEnd: Boolean): Modifier = drawWithContent {
    drawContent()
    val shadowWidth = SpineShadowWidth.toPx()
    val onRight = atEnd == (layoutDirection == LayoutDirection.Ltr)
    val left = if (onRight) size.width - shadowWidth else 0f
    drawRect(
        brush = spineBrush(left = left, width = shadowWidth, towardsRight = onRight),
        topLeft = Offset(left, 0f),
        size = Size(shadowWidth, size.height),
    )
}

/** Both pages behind a toolbar that runs across them, so that it doesn't read as a band over the fold. */
@Composable
fun Modifier.spreadBackground(): Modifier {
    val firstPage = MaterialTheme.colorScheme.surfaceContainer
    val secondPage = MaterialTheme.colorScheme.background
    return drawBehind {
        val pageWidth = min(size.width / 2f, SpreadMaxFirstPageWidth.toPx())
        val shadowWidth = SpineShadowWidth.toPx()
        val ltr = layoutDirection == LayoutDirection.Ltr
        val fold = if (ltr) pageWidth else size.width - pageWidth
        val firstLeft = if (ltr) 0f else fold
        val shadowLeft = if (ltr) fold - shadowWidth else fold
        drawRect(secondPage)
        drawRect(firstPage, topLeft = Offset(firstLeft, 0f), size = Size(pageWidth, size.height))
        drawRect(
            brush = spineBrush(left = shadowLeft, width = shadowWidth, towardsRight = ltr),
            topLeft = Offset(shadowLeft, 0f),
            size = Size(shadowWidth, size.height),
        )
    }
}

private fun spineBrush(left: Float, width: Float, towardsRight: Boolean): Brush {
    val colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.12f))
    return Brush.horizontalGradient(
        colors = if (towardsRight) colors else colors.reversed(),
        startX = left,
        endX = left + width,
    )
}

private val SpineShadowWidth = 24.dp

/** As in TwoPanelBox. */
private val SpreadMaxFirstPageWidth = 600.dp
