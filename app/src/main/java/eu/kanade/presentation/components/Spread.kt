package eu.kanade.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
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
    val shadowWidth = 24.dp.toPx()
    val onRight = atEnd == (layoutDirection == LayoutDirection.Ltr)
    val left = if (onRight) size.width - shadowWidth else 0f
    val colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.12f))
    drawRect(
        brush = Brush.horizontalGradient(
            colors = if (onRight) colors else colors.reversed(),
            startX = left,
            endX = left + shadowWidth,
        ),
        topLeft = Offset(left, 0f),
        size = Size(shadowWidth, size.height),
    )
}
