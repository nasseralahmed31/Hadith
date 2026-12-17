package com.example.mishkat.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

data class MishkatExtendedColors(
    val matnHighlightBg: Color,
    val queryHighlightBg: Color,
    val queryHighlightText: Color,
    val isnadText: Color,
    val cardBorder: Color,
    val cardElevatedBg: Color,
    val warmGoldAccent: Color,
    val gradeSahihBg: Color,
    val gradeSahihText: Color,
    val gradeHasanBg: Color,
    val gradeHasanText: Color,
    val gradeWeakBg: Color,
    val gradeWeakText: Color
)

private val LightExtendedColors = MishkatExtendedColors(
    matnHighlightBg = Color(0xFFE7EFEA),
    queryHighlightBg = Color(0xFFF3DE9C),
    queryHighlightText = Color(0xFF102D2A),
    isnadText = Color(0xFF5A6B65),
    cardBorder = Color(0xFFD5CEBE),
    cardElevatedBg = Color(0xFFFFFDF8),
    warmGoldAccent = Color(0xFFB38B3F),
    gradeSahihBg = Color(0xFFE1F0E8),
    gradeSahihText = Color(0xFF19573F),
    gradeHasanBg = Color(0xFFF5ECD8),
    gradeHasanText = Color(0xFF7D5A1C),
    gradeWeakBg = Color(0xFFF5E3DF),
    gradeWeakText = Color(0xFF8B3429)
)

private val DarkExtendedColors = MishkatExtendedColors(
    matnHighlightBg = Color(0xFF193C35),
    queryHighlightBg = Color(0xFF6B5624),
    queryHighlightText = Color(0xFFFFF7E0),
    isnadText = Color(0xFF9FB5AD),
    cardBorder = Color(0xFF284B44),
    cardElevatedBg = Color(0xFF122824),
    warmGoldAccent = Color(0xFFD4B77B),
    gradeSahihBg = Color(0xFF1A3D31),
    gradeSahihText = Color(0xFF8CD6B6),
    gradeHasanBg = Color(0xFF3A3019),
    gradeHasanText = Color(0xFFE9CB86),
    gradeWeakBg = Color(0xFF3E2220),
    gradeWeakText = Color(0xFFF2A59B)
)

val LocalMishkatColors = staticCompositionLocalOf { LightExtendedColors }

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF102D2A),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF2C6350),
    onPrimaryContainer = Color(0xFFFFFFFF),
    secondary = Color(0xFFB89246),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF2E7CE),
    onSecondaryContainer = Color(0xFF42310E),
    tertiary = Color(0xFF386B58),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFF4F1E8),
    onBackground = Color(0xFF1A2622),
    surface = Color(0xFFFFFDF8),
    onSurface = Color(0xFF1A2622),
    surfaceVariant = Color(0xFFEAE4D5),
    onSurfaceVariant = Color(0xFF4A5B55),
    outline = Color(0xFFD0C9B9),
    outlineVariant = Color(0xFFE2DCCE),
    error = Color(0xFF9E3328),
    onError = Color(0xFFFFFFFF)
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF4E987E),
    onPrimary = Color(0xFF071A16),
    primaryContainer = Color(0xFF173D36),
    onPrimaryContainer = Color(0xFFEBF5F0),
    secondary = Color(0xFFD4B77B),
    onSecondary = Color(0xFF1C1606),
    secondaryContainer = Color(0xFF362D18),
    onSecondaryContainer = Color(0xFFF5E6C2),
    tertiary = Color(0xFF79BFA4),
    onTertiary = Color(0xFF071A16),
    background = Color(0xFF0B1A18),
    onBackground = Color(0xFFF3EFE4),
    surface = Color(0xFF122824),
    onSurface = Color(0xFFF3EFE4),
    surfaceVariant = Color(0xFF1A3631),
    onSurfaceVariant = Color(0xFFB5C7C0),
    outline = Color(0xFF2B4D46),
    outlineVariant = Color(0xFF1E3B35),
    error = Color(0xFFE07A70),
    onError = Color(0xFF2A0906)
)

private val MishkatShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun MishkatTheme(
    darkTheme: Boolean = false,
    comfortableReading: Boolean = false,
    content: @Composable () -> Unit
) {
    val baseScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val colorScheme = if (comfortableReading) {
        if (darkTheme) {
            baseScheme.copy(
                background = Color(0xFF0E1D1A),
                surface = Color(0xFF152A26)
            )
        } else {
            baseScheme.copy(
                background = Color(0xFFF7F2E4),
                surface = Color(0xFFFBF7EB)
            )
        }
    } else {
        baseScheme
    }
    val extended = if (darkTheme) DarkExtendedColors else LightExtendedColors

    MaterialTheme(
        colorScheme = colorScheme,
        typography = MishkatTypography,
        shapes = MishkatShapes
    ) {
        CompositionLocalProvider(
            LocalLayoutDirection provides LayoutDirection.Rtl,
            LocalMishkatColors provides extended
        ) {
            content()
        }
    }
}
