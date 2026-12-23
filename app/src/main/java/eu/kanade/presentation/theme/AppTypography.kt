package eu.kanade.presentation.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import eu.kanade.tachiyomi.R

/** Google Sans Flex (SIL Open Font License). Anything it lacks falls back to the system font. */
val AppFontFamily = FontFamily(
    Font(R.font.google_sans_flex_regular, FontWeight.Normal),
    Font(R.font.google_sans_flex_medium, FontWeight.Medium),
    Font(R.font.google_sans_flex_semibold, FontWeight.SemiBold),
    Font(R.font.google_sans_flex_bold, FontWeight.Bold),
)

private fun TextStyle.inAppFont() = copy(fontFamily = AppFontFamily)

internal val AppTypography: Typography = Typography().run {
    copy(
        displayLarge = displayLarge.inAppFont(),
        displayMedium = displayMedium.inAppFont(),
        displaySmall = displaySmall.inAppFont(),
        headlineLarge = headlineLarge.inAppFont(),
        headlineMedium = headlineMedium.inAppFont(),
        headlineSmall = headlineSmall.inAppFont(),
        titleLarge = titleLarge.inAppFont(),
        titleMedium = titleMedium.inAppFont(),
        titleSmall = titleSmall.inAppFont(),
        bodyLarge = bodyLarge.inAppFont(),
        bodyMedium = bodyMedium.inAppFont(),
        bodySmall = bodySmall.inAppFont(),
        labelLarge = labelLarge.inAppFont(),
        labelMedium = labelMedium.inAppFont(),
        labelSmall = labelSmall.inAppFont(),
    )
}
