package com.antigravity.mobile.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val BgPrimary = Color(0xFF0D1117)
val BgSurface = Color(0xFF161B22)
val BgElevated = Color(0xFF1F2630)
val BgCodeBlock = Color(0xFF090C10)
val BorderSubtle = Color(0xFF30363D)
val AccentBlue = Color(0xFF58A6FF)
val AccentTeal = Color(0xFF39D353)
val TextPrimary = Color(0xFFE6EDF3)
val TextSecondary = Color(0xFF8B949E)
val UserBubbleBg = Color(0xFF1A365D)
val ErrorRed = Color(0xFFF85149)

private val AntigravityColorScheme = darkColorScheme(
    primary = AccentBlue,
    onPrimary = Color(0xFF061526),
    secondary = AccentTeal,
    onSecondary = Color(0xFF041E0A),
    background = BgPrimary,
    onBackground = TextPrimary,
    surface = BgSurface,
    onSurface = TextPrimary,
    surfaceVariant = BgElevated,
    onSurfaceVariant = TextSecondary,
    outline = BorderSubtle,
    error = ErrorRed,
    onError = Color.White
)

@Composable
fun AntigravityTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AntigravityColorScheme,
        content = content
    )
}
