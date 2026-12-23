package eu.kanade.presentation.theme.colorscheme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/**
 * Colors for Default theme
 *
 * Neutral on purpose: the covers and the pages bring the colour. One blue marks what is unread,
 * in progress or selected.
 */
internal object TachiyomiColorScheme : BaseColorScheme() {

    override val darkScheme = darkColorScheme(
        primary = Color(0xFF7FB5E6),
        onPrimary = Color(0xFF0B2C4A),
        primaryContainer = Color(0xFF3A3A3D),
        onPrimaryContainer = Color(0xFFF0F0F1),
        inversePrimary = Color(0xFF2F74B5),
        secondary = Color(0xFF2F74B5), // Unread badge
        onSecondary = Color(0xFFFFFFFF), // Unread badge text
        secondaryContainer = Color(0xFF3A3A3D), // Navigation bar selector pill & pro
        onSecondaryContainer = Color(0xFFF0F0F1), // Navigation bar selector icon
        tertiary = Color(0xFFC9C9CD), // Downloaded badge
        onTertiary = Color(0xFF1A1A1C), // Downloaded badge text
        tertiaryContainer = Color(0xFF3A3A3D),
        onTertiaryContainer = Color(0xFFF0F0F1),
        background = Color(0xFF141415),
        onBackground = Color(0xFFF0F0F1),
        surface = Color(0xFF141415),
        onSurface = Color(0xFFF0F0F1),
        surfaceVariant = Color(0xFF212123), // Navigation bar background (ThemePrefWidget)
        onSurfaceVariant = Color(0xFFB9B9BE),
        surfaceTint = Color(0xFFF0F0F1),
        inverseSurface = Color(0xFFF0F0F1),
        inverseOnSurface = Color(0xFF1A1A1C),
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF690005),
        errorContainer = Color(0xFF93000A),
        onErrorContainer = Color(0xFFFFDAD6),
        outline = Color(0xFF8E8E93),
        outlineVariant = Color(0xFF3E3E42),
        surfaceContainerLowest = Color(0xFF101011),
        surfaceContainerLow = Color(0xFF1B1B1D),
        surfaceContainer = Color(0xFF212123), // Navigation bar background
        surfaceContainerHigh = Color(0xFF2A2A2C),
        surfaceContainerHighest = Color(0xFF333336),
    )

    override val lightScheme = lightColorScheme(
        primary = Color(0xFF2F74B5),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFE2E2E4),
        onPrimaryContainer = Color(0xFF1A1A1C),
        inversePrimary = Color(0xFF7FB5E6),
        secondary = Color(0xFF2F74B5), // Unread badge
        onSecondary = Color(0xFFFFFFFF), // Unread badge text
        secondaryContainer = Color(0xFFE2E2E4), // Navigation bar selector pill & progress indicator (remaining)
        onSecondaryContainer = Color(0xFF1A1A1C), // Navigation bar selector icon
        tertiary = Color(0xFF4A4A4E), // Downloaded badge
        onTertiary = Color(0xFFFFFFFF), // Downloaded badge text
        tertiaryContainer = Color(0xFFE2E2E4),
        onTertiaryContainer = Color(0xFF1A1A1C),
        background = Color(0xFFFFFFFF),
        onBackground = Color(0xFF1A1A1C),
        surface = Color(0xFFFFFFFF),
        onSurface = Color(0xFF1A1A1C),
        surfaceVariant = Color(0xFFEFEFF0), // Navigation bar background (ThemePrefWidget)
        onSurfaceVariant = Color(0xFF56565A),
        surfaceTint = Color(0xFF1A1A1C),
        inverseSurface = Color(0xFF1A1A1C),
        inverseOnSurface = Color(0xFFFFFFFF),
        error = Color(0xFFBA1A1A),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFFFDAD6),
        onErrorContainer = Color(0xFF410002),
        outline = Color(0xFF77777C),
        outlineVariant = Color(0xFFD6D6D9),
        surfaceContainerLowest = Color(0xFFFAFAFA),
        surfaceContainerLow = Color(0xFFF6F6F7),
        surfaceContainer = Color(0xFFEFEFF0), // Navigation bar background
        surfaceContainerHigh = Color(0xFFE9E9EB),
        surfaceContainerHighest = Color(0xFFE2E2E4),
    )
}
