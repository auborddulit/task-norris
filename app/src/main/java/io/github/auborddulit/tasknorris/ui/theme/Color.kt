package io.github.auborddulit.tasknorris.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/** Rouge karaté de l'identité visuelle. */
val KarateRed = Color(0xFFC62828)

// Palettes de repli pour Android 10 et 11, générées avec l'algorithme Material
// (schéma « fidelity », spécification 2021) à partir du rouge karaté #C62828.

internal val FallbackLightColors = lightColorScheme(
    primary = Color(0xFFA20513),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFC62828),
    onPrimaryContainer = Color(0xFFFFE0DD),
    inversePrimary = Color(0xFFFFB4AC),
    secondary = Color(0xFF9E403A),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFE8A80),
    onSecondaryContainer = Color(0xFF75221E),
    tertiary = Color(0xFF00557A),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFF006E9D),
    onTertiaryContainer = Color(0xFFD1EAFF),
    background = Color(0xFFFFF8F7),
    onBackground = Color(0xFF271816),
    surface = Color(0xFFFFF8F7),
    onSurface = Color(0xFF271816),
    surfaceVariant = Color(0xFFFFDAD6),
    onSurfaceVariant = Color(0xFF5B403D),
    surfaceTint = Color(0xFFB91D20),
    inverseSurface = Color(0xFF3E2C2A),
    inverseOnSurface = Color(0xFFFFEDEA),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF93000A),
    outline = Color(0xFF8F706C),
    outlineVariant = Color(0xFFE4BEBA),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFFFFF8F7),
    surfaceContainer = Color(0xFFFFE9E6),
    surfaceContainerHigh = Color(0xFFFFE2DE),
    surfaceContainerHighest = Color(0xFFF9DCD9),
    surfaceContainerLow = Color(0xFFFFF0EF),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceDim = Color(0xFFF0D4D0),
)

internal val FallbackDarkColors = darkColorScheme(
    primary = Color(0xFFFFB4AC),
    onPrimary = Color(0xFF690007),
    primaryContainer = Color(0xFFC62828),
    onPrimaryContainer = Color(0xFFFFE0DD),
    inversePrimary = Color(0xFFB91D20),
    secondary = Color(0xFFFFB4AC),
    onSecondary = Color(0xFF601211),
    secondaryContainer = Color(0xFF822B27),
    onSecondaryContainer = Color(0xFFFF9E95),
    tertiary = Color(0xFF88CEFF),
    onTertiary = Color(0xFF00344D),
    tertiaryContainer = Color(0xFF006E9D),
    onTertiaryContainer = Color(0xFFD1EAFF),
    background = Color(0xFF1E100E),
    onBackground = Color(0xFFF9DCD9),
    surface = Color(0xFF1E100E),
    onSurface = Color(0xFFF9DCD9),
    surfaceVariant = Color(0xFF5B403D),
    onSurfaceVariant = Color(0xFFE4BEBA),
    surfaceTint = Color(0xFFFFB4AC),
    inverseSurface = Color(0xFFF9DCD9),
    inverseOnSurface = Color(0xFF3E2C2A),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    outline = Color(0xFFAB8985),
    outlineVariant = Color(0xFF5B403D),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF473533),
    surfaceContainer = Color(0xFF2B1C1A),
    surfaceContainerHigh = Color(0xFF372624),
    surfaceContainerHighest = Color(0xFF42302E),
    surfaceContainerLow = Color(0xFF271816),
    surfaceContainerLowest = Color(0xFF180A09),
    surfaceDim = Color(0xFF1E100E),
)
