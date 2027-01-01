package com.seif.cam.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val AmoledBlack = Color(0xFF000000)
val SurfaceDark = Color(0xFF101316)
val SurfaceElevated = Color(0xFF191D22)
val SeifTeal = Color(0xFF2EE59D)
val LeicaAmber = Color(0xFFFF9F0A)
val RecordRed = Color(0xFFFF3B30)
val TextPrimary = Color(0xFFF5F7FA)
val TextSecondary = Color(0xFF8E96A0)
val DividerSubtle = Color(0x22FFFFFF)

private val SeifCamColorScheme = darkColorScheme(
    primary = SeifTeal,
    onPrimary = AmoledBlack,
    secondary = LeicaAmber,
    onSecondary = AmoledBlack,
    background = AmoledBlack,
    onBackground = TextPrimary,
    surface = SurfaceDark,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceElevated,
    onSurfaceVariant = TextSecondary,
    error = RecordRed,
    onError = Color.White
)

@Composable
fun SeifCamTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = SeifCamColorScheme,
        content = content
    )
}
