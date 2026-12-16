package com.example.mishkat.ui.theme

import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF102D2A), // Dark Green
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF386B58), // Emerald Green
    onPrimaryContainer = Color(0xFFFFFFFF),
    secondary = Color(0xFFD4B77B), // Antique Gold
    onSecondary = Color(0xFF1D2925),
    background = Color(0xFFF4F1E8), // Ivory
    onBackground = Color(0xFF1D2925), // Dark Text
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1D2925),
    surfaceVariant = Color(0xFFEBE6D8),
    onSurfaceVariant = Color(0xFF386B58),
    outline = Color(0xFFC8C2B4)
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF386B58),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF102D2A),
    onPrimaryContainer = Color(0xFFF4F1E8),
    secondary = Color(0xFFD4B77B),
    onSecondary = Color(0xFF1D2925),
    background = Color(0xFF0A1C1A),
    onBackground = Color(0xFFF4F1E8),
    surface = Color(0xFF102D2A),
    onSurface = Color(0xFFF4F1E8),
    surfaceVariant = Color(0xFF1A3834),
    onSurfaceVariant = Color(0xFFD4B77B),
    outline = Color(0xFF386B58)
)

@Composable
fun MishkatTheme(darkTheme: Boolean = false, content: @Composable () -> Unit) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography()
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            content()
        }
    }
}
