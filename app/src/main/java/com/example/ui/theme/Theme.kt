package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class RuBloxExtendedColors(
    val isDark: Boolean,
    val success: Color,
    val successContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val errorContainer: Color,
    val verifiedBadge: Color,
    val presenceOnline: Color,
    val presenceInGame: Color,
    val presenceInStudio: Color,
    val presenceOffline: Color,
    val textMuted: Color,
    val cardBorder: Color,
)

private val DarkExtendedColors = RuBloxExtendedColors(
    isDark = true,
    success = RuBloxSuccess,
    successContainer = RuBloxSuccessContainerDark,
    warning = RuBloxWarning,
    warningContainer = RuBloxWarningContainerDark,
    errorContainer = RuBloxErrorContainerDark,
    verifiedBadge = RuBloxVerifiedBlue,
    presenceOnline = PresenceOnline,
    presenceInGame = PresenceInGame,
    presenceInStudio = PresenceInStudio,
    presenceOffline = PresenceOffline,
    textMuted = DarkTextMuted,
    cardBorder = DarkBorder,
)

private val LightExtendedColors = RuBloxExtendedColors(
    isDark = false,
    success = RuBloxSuccess,
    successContainer = RuBloxSuccessContainerLight,
    warning = Color(0xFFB45309),
    warningContainer = RuBloxWarningContainerLight,
    errorContainer = RuBloxErrorContainerLight,
    verifiedBadge = RuBloxVerifiedBlue,
    presenceOnline = PresenceOnline,
    presenceInGame = PresenceInGame,
    presenceInStudio = PresenceInStudio,
    presenceOffline = PresenceOffline,
    textMuted = LightTextMuted,
    cardBorder = LightBorder,
)

val LocalRuBloxColors = staticCompositionLocalOf { DarkExtendedColors }

val RuBloxDarkColorScheme = darkColorScheme(
    primary = RuBloxOrange,
    onPrimary = RuBloxWhite,
    primaryContainer = RuBloxOrangeContainerDark,
    onPrimaryContainer = RuBloxOrangeBright,
    secondary = DarkTextPrimary,
    onSecondary = DarkBackground,
    secondaryContainer = DarkSurfaceElevated,
    onSecondaryContainer = DarkTextPrimary,
    tertiary = RuBloxOrangeBright,
    onTertiary = RuBloxPureBlack,
    background = DarkBackground,
    onBackground = DarkTextPrimary,
    surface = DarkSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkSurfaceCard,
    onSurfaceVariant = DarkTextSecondary,
    surfaceContainerLowest = RuBloxPureBlack,
    surfaceContainerLow = DarkSurface,
    surfaceContainer = DarkSurfaceCard,
    surfaceContainerHigh = DarkSurfaceElevated,
    surfaceContainerHighest = DarkSurfaceHighest,
    outline = DarkBorder,
    outlineVariant = DarkBorderSubtle,
    error = RuBloxError,
    onError = RuBloxWhite,
    errorContainer = RuBloxErrorContainerDark,
    onErrorContainer = DarkTextPrimary,
)

val RuBloxLightColorScheme = lightColorScheme(
    primary = RuBloxOrange,
    onPrimary = RuBloxWhite,
    primaryContainer = RuBloxOrangeContainerLight,
    onPrimaryContainer = RuBloxOrangeDeep,
    secondary = LightTextPrimary,
    onSecondary = RuBloxWhite,
    secondaryContainer = LightSurfaceElevated,
    onSecondaryContainer = LightTextPrimary,
    tertiary = RuBloxOrangeDeep,
    onTertiary = RuBloxWhite,
    background = LightBackground,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceCard,
    onSurfaceVariant = LightTextSecondary,
    surfaceContainerLowest = RuBloxWhite,
    surfaceContainerLow = LightBackground,
    surfaceContainer = LightSurfaceCard,
    surfaceContainerHigh = LightSurfaceElevated,
    surfaceContainerHighest = LightSurfaceHighest,
    outline = LightBorder,
    outlineVariant = LightBorderSubtle,
    error = RuBloxError,
    onError = RuBloxWhite,
    errorContainer = RuBloxErrorContainerLight,
    onErrorContainer = LightTextPrimary,
)

@Composable
fun RuBloxTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) RuBloxDarkColorScheme else RuBloxLightColorScheme
    val extendedColors = if (darkTheme) DarkExtendedColors else LightExtendedColors

    CompositionLocalProvider(LocalRuBloxColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = RuBloxTypography,
            shapes = RuBloxShapes,
            content = content,
        )
    }
}
