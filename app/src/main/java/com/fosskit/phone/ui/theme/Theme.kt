package com.fosskit.phone.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

enum class FosskitThemeMode {
    OLED, DARK, LIGHT
}

enum class FosskitAccentColor(val label: String, val colorHex: Long) {
    MONOCHROME("Monochrome", 0xFFFFFFFF),
    BLUE("Ocean Blue", 0xFF3B82F6),
    GREEN("Emerald", 0xFF10B981),
    PURPLE("Violet", 0xFF8B5CF6),
    AMBER("Amber", 0xFFF59E0B),
    RED("Crimson", 0xFFEF4444)
}

private val OledColorScheme = darkColorScheme(
    primary = PureWhite,
    onPrimary = OledBlack,
    background = OledBlack,
    onBackground = PureWhite,
    surface = OledBlack,
    onSurface = PureWhite,
    surfaceVariant = OledSurfaceVariant,
    onSurfaceVariant = MutedGray,
    outline = SubtleBorder,
    error = CallEndRed
)

private val DarkColorScheme = darkColorScheme(
    primary = PureWhite,
    onPrimary = DarkBackground,
    background = DarkBackground,
    onBackground = PureWhite,
    surface = DarkBackground,
    onSurface = PureWhite,
    surfaceVariant = DarkSurface,
    onSurfaceVariant = MutedGray,
    outline = SubtleBorder,
    error = CallEndRed
)

private val LightColorScheme = lightColorScheme(
    primary = OledBlack,
    onPrimary = PureWhite,
    background = LightBackground,
    onBackground = OledBlack,
    surface = LightBackground,
    onSurface = OledBlack,
    surfaceVariant = LightSurface,
    onSurfaceVariant = Color(0xFF616161),
    outline = Color(0xFFE0E0E0),
    error = CallEndRed
)

@Composable
fun FosskitPhoneTheme(
    themeMode: FosskitThemeMode = FosskitThemeMode.OLED,
    accentColor: FosskitAccentColor = FosskitAccentColor.MONOCHROME,
    content: @Composable () -> Unit
) {
    val baseScheme = when (themeMode) {
        FosskitThemeMode.OLED -> OledColorScheme
        FosskitThemeMode.DARK -> DarkColorScheme
        FosskitThemeMode.LIGHT -> LightColorScheme
    }

    val colorScheme = if (accentColor == FosskitAccentColor.MONOCHROME) {
        baseScheme.copy(
            secondaryContainer = baseScheme.surfaceVariant,
            onSecondaryContainer = baseScheme.onSurface
        )
    } else {
        val accent = androidx.compose.ui.graphics.Color(accentColor.colorHex)
        val onAccent = if (accentColor == FosskitAccentColor.AMBER) {
            androidx.compose.ui.graphics.Color.Black
        } else {
            androidx.compose.ui.graphics.Color.White
        }
        baseScheme.copy(
            primary = accent,
            onPrimary = onAccent,
            secondaryContainer = accent.copy(alpha = 0.22f),
            onSecondaryContainer = baseScheme.onSurface
        )
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = FosskitTypography,
        content = content
    )
}