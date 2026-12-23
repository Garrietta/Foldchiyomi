package eu.kanade.presentation.scene

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color

/**
 * Colours that belong to the places the app is set in: a bookcase at home, a row of shops and the inside of a comic.
 * They are photographs of sorts, so they look the same whatever theme is chosen for the plain pages around them.
 */
object SceneColors {
    val Blue = Color(0xFF1E6FB8)
    val Ink = Color(0xFF17181B)
    val InkSoft = Color(0xFF43464D)
    val InkMuted = Color(0xFF55585F)
    val Paper = Color(0xFFF9F8F5)
    val PaperRule = Color(0xFFE2E1DC)
    val Wood = Color(0xFF3B2519)
    val WoodDeep = Color(0xFF2A1910)
    val OnWoodSoft = Color(0xFFE3DAD2)
    val Wall = Color(0xFFEDECE8)
    val Floor = Color(0xFFA7A39C)
    val Road = Color(0xFF7E8184)
    val Pavement = Color(0xFFB9B8B3)
    val SkyTop = Color(0xFFCFE0EC)
    val SkyBottom = Color(0xFFE4EDF2)
    val Slate = Color(0xFF26282D)
}

private val WoodColorScheme = darkColorScheme(
    primary = Color(0xFF9CCBF5),
    onPrimary = Color(0xFF0B2F4D),
    primaryContainer = SceneColors.Blue,
    onPrimaryContainer = Color.White,
    secondary = Color(0xFFBFD2E4),
    onSecondary = Color(0xFF1C2C3B),
    secondaryContainer = Color(0xFF3F5F80),
    onSecondaryContainer = Color.White,
    tertiary = Color(0xFFBFD2E4),
    onTertiary = Color(0xFF1C2C3B),
    background = SceneColors.WoodDeep,
    onBackground = Color.White,
    surface = SceneColors.Wood,
    onSurface = Color.White,
    surfaceVariant = Color(0xFF4F3728),
    onSurfaceVariant = SceneColors.OnWoodSoft,
    surfaceTint = Color.White,
    surfaceContainerLowest = Color(0xFF1C1E22),
    surfaceContainerLow = SceneColors.Slate,
    surfaceContainer = Color(0xFF2B2D32),
    surfaceContainerHigh = Color(0xFF34363C),
    surfaceContainerHighest = Color(0xFF3D4047),
    inverseSurface = SceneColors.Paper,
    inverseOnSurface = SceneColors.Ink,
    inversePrimary = SceneColors.Blue,
    outline = Color(0xFFA8988B),
    outlineVariant = Color(0xFF6A5344),
)

private val PaperColorScheme = lightColorScheme(
    primary = SceneColors.Blue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD6E6F5),
    onPrimaryContainer = Color(0xFF0E3F6D),
    secondary = Color(0xFF3F5F80),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDDE7F0),
    onSecondaryContainer = Color(0xFF17324C),
    tertiary = Color(0xFF3F5F80),
    onTertiary = Color.White,
    background = SceneColors.Paper,
    onBackground = SceneColors.Ink,
    surface = SceneColors.Paper,
    onSurface = SceneColors.Ink,
    surfaceVariant = Color(0xFFE9E7E1),
    onSurfaceVariant = SceneColors.InkMuted,
    surfaceTint = SceneColors.Ink,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFCFBF9),
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color(0xFFF1F0EC),
    surfaceContainerHighest = Color(0xFFE9E7E1),
    inverseSurface = SceneColors.Slate,
    inverseOnSurface = Color.White,
    inversePrimary = Color(0xFF9CCBF5),
    outline = Color(0xFF8B8D92),
    outlineVariant = SceneColors.PaperRule,
)

/** For whatever sits on the bookcase. */
@Composable
fun WoodTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = WoodColorScheme) {
        CompositionLocalProvider(LocalContentColor provides Color.White, content = content)
    }
}

/** For the pages of an opened comic, and for the shops, which are always seen by day. */
@Composable
fun PaperTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = PaperColorScheme) {
        CompositionLocalProvider(LocalContentColor provides SceneColors.Ink, content = content)
    }
}
