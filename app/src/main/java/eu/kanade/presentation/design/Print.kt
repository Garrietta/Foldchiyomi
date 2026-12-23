package eu.kanade.presentation.design

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.theme.AppFontFamily

/** Distances. Everything sits on a grid of four. */
object Space {
    val Hair = 2.dp
    val Small = 4.dp
    val Near = 8.dp
    val Medium = 12.dp
    val Edge = 16.dp
    val Wide = 24.dp
    val Page = 32.dp

    /** The least that a finger can be asked to hit. */
    val Touch = 48.dp
}

/** Things that are printed have corners. Things that are pressed are round. */
object Corners {
    val Print = RoundedCornerShape(2.dp)
    val Card = RoundedCornerShape(4.dp)
    val Sheet = RoundedCornerShape(18.dp)
    val Button = CircleShape
}

/** The six sizes of type. A comic's own cover does the shouting, so none of them is very large. */
object Print {
    val Title = style(28, 34, FontWeight.SemiBold, tracking = -0.01f)
    val Name = style(22, 27, FontWeight.SemiBold, tracking = -0.005f)
    val Heading = style(17, 22, FontWeight.SemiBold)
    val Body = style(16, 23, FontWeight.Normal)
    val Detail = style(15, 20, FontWeight.Normal)
    val Tag = style(13, 16, FontWeight.SemiBold)

    private fun style(size: Int, lineHeight: Int, weight: FontWeight, tracking: Float = 0f) = TextStyle(
        fontFamily = AppFontFamily,
        fontWeight = weight,
        fontSize = size.sp,
        lineHeight = lineHeight.sp,
        letterSpacing = tracking.em,
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
    )
}
