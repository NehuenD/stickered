package com.stickered.app.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

val Ink = Color(0xFF171614)
val Paper = Color(0xFFFBF7EF)
val Lime = Color(0xFFD7FF3C)
val Coral = Color(0xFFFF7A59)
val Cobalt = Color(0xFF3D5AFE)
val Mint = Color(0xFF5BE0C8)
val Sand = Color(0xFFEFE8DA)
val Smoke = Color(0xFF6E6A61)

val LightColors = lightColorScheme(
    primary = Ink,
    onPrimary = Paper,
    primaryContainer = Color(0xFF2A2825),
    onPrimaryContainer = Paper,
    secondary = Lime,
    onSecondary = Ink,
    secondaryContainer = Color(0xFFE9FF9E),
    onSecondaryContainer = Ink,
    tertiary = Coral,
    onTertiary = Ink,
    tertiaryContainer = Color(0xFFFFD9CF),
    onTertiaryContainer = Ink,
    background = Paper,
    onBackground = Ink,
    surface = Color(0xFFFFFFFF),
    onSurface = Ink,
    surfaceVariant = Sand,
    onSurfaceVariant = Color(0xFF4A463F),
    outline = Ink,
    outlineVariant = Color(0xFFD8D0BF),
    error = Color(0xFFB3261E),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410E0B),
)

val DarkColors = darkColorScheme(
    primary = Color(0xFFF3EEE2),
    onPrimary = Ink,
    primaryContainer = Color(0xFF34322E),
    onPrimaryContainer = Color(0xFFF3EEE2),
    secondary = Lime,
    onSecondary = Ink,
    secondaryContainer = Color(0xFF3A4413),
    onSecondaryContainer = Color(0xFFE9FF9E),
    tertiary = Color(0xFFFFA48C),
    onTertiary = Ink,
    tertiaryContainer = Color(0xFF5A2A1D),
    onTertiaryContainer = Color(0xFFFFD9CF),
    background = Color(0xFF111110),
    onBackground = Color(0xFFF3EEE2),
    surface = Color(0xFF1B1A18),
    onSurface = Color(0xFFF3EEE2),
    surfaceVariant = Color(0xFF2A2825),
    onSurfaceVariant = Color(0xFFC9C2B4),
    outline = Color(0xFF8C8578),
    outlineVariant = Color(0xFF3A3833),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
)
