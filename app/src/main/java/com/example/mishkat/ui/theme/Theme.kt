package com.example.mishkat.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.mishkat.ui.components.LocalReducedMotion
import com.example.mishkat.ui.components.animateThemeColor
import com.example.mishkat.ui.components.rememberEffectiveReduceMotion

data class MishkatExtendedColors(
    val matnSurface: Color,
    val onMatnSurface: Color,
    val matnHighlightBg: Color,
    val queryHighlightBg: Color,
    val queryHighlightText: Color,
    val isnadText: Color,
    val cardBorder: Color,
    val cardElevatedBg: Color,
    val surfaceBright: Color,
    val surfaceContainerLow: Color,
    val surfaceContainer: Color,
    val surfaceContainerHigh: Color,
    val warmGoldAccent: Color,
    val favoriteActive: Color,
    val gradeSahihBg: Color,
    val gradeSahihText: Color,
    val gradeHasanBg: Color,
    val gradeHasanText: Color,
    val gradeWeakBg: Color,
    val gradeWeakText: Color,
    val readStateBg: Color,
    val readStateText: Color,
    val unreadIndicator: Color,
    val isDark: Boolean
)

private val LightExtendedColors = MishkatExtendedColors(
    matnSurface = Color(0xFFEFEAE0),
    onMatnSurface = Color(0xFF131816),
    matnHighlightBg = Color(0xFFE3ECE6),
    queryHighlightBg = Color(0xFFFFE7B0),
    queryHighlightText = Color(0xFF4A3200),
    isnadText = Color(0xFF434845),
    cardBorder = Color(0xFFD5CEC0),
    cardElevatedBg = Color(0xFFF3EFE6),
    surfaceBright = Color(0xFFFFFDF9),
    surfaceContainerLow = Color(0xFFF3EFE6),
    surfaceContainer = Color(0xFFECE7DC),
    surfaceContainerHigh = Color(0xFFE5DFD3),
    warmGoldAccent = Color(0xFF7A5908),
    favoriteActive = Color(0xFFC94A4A),
    gradeSahihBg = Color(0xFFE1F0E8),
    gradeSahihText = Color(0xFF003626),
    gradeHasanBg = Color(0xFFFFEFD7),
    gradeHasanText = Color(0xFF5D4200),
    gradeWeakBg = Color(0xFFFFEDEB),
    gradeWeakText = Color(0xFF51221F),
    readStateBg = Color(0xFFE0F1E8),
    readStateText = Color(0xFF0A4D36),
    unreadIndicator = Color(0xFFB5A992),
    isDark = false
)

private val DarkExtendedColors = MishkatExtendedColors(
    matnSurface = Color(0xFF1F2823),
    onMatnSurface = Color(0xFFF2EFE9),
    matnHighlightBg = Color(0xFF23392F),
    queryHighlightBg = Color(0xFF59400B),
    queryHighlightText = Color(0xFFFFE9B8),
    isnadText = Color(0xFFBCC4BF),
    cardBorder = Color(0xFF2E3733),
    cardElevatedBg = Color(0xFF161B19),
    surfaceBright = Color(0xFF262C29),
    surfaceContainerLow = Color(0xFF161B19),
    surfaceContainer = Color(0xFF1C221F),
    surfaceContainerHigh = Color(0xFF232A27),
    warmGoldAccent = Color(0xFFEDC06A),
    favoriteActive = Color(0xFFEB6F6F),
    gradeSahihBg = Color(0xFF134E3A),
    gradeSahihText = Color(0xFFB5EFD3),
    gradeHasanBg = Color(0xFF3B2B06),
    gradeHasanText = Color(0xFFFFDEA5),
    gradeWeakBg = Color(0xFF4A2320),
    gradeWeakText = Color(0xFFFFDAD7),
    readStateBg = Color(0xFF173D2E),
    readStateText = Color(0xFF9EE4C2),
    unreadIndicator = Color(0xFF5A655F),
    isDark = true
)

val LocalMishkatColors = staticCompositionLocalOf { LightExtendedColors }
val LocalReadingFontFamily = staticCompositionLocalOf<FontFamily> { CairoFontFamily }

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF003626),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF134E3A),
    onPrimaryContainer = Color(0xFFB5EFD3),
    secondary = Color(0xFF7A5908),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFFEFD7),
    onSecondaryContainer = Color(0xFF5D4200),
    tertiary = Color(0xFF4F1F1D),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFEDEB),
    onTertiaryContainer = Color(0xFF51221F),
    background = Color(0xFFFAF7F0),
    onBackground = Color(0xFF181D1B),
    surface = Color(0xFFFAF7F0),
    onSurface = Color(0xFF181D1B),
    surfaceVariant = Color(0xFFE6E1D5),
    onSurfaceVariant = Color(0xFF434845),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF3EFE6),
    surfaceContainer = Color(0xFFECE7DC),
    surfaceContainerHigh = Color(0xFFE5DFD3),
    surfaceContainerHighest = Color(0xFFDDD6C8),
    outline = Color(0xFF737875),
    outlineVariant = Color(0xFFD5CEC0),
    inverseSurface = Color(0xFF2C312F),
    inverseOnSurface = Color(0xFFEDF2EE),
    inversePrimary = Color(0xFF99D3B8),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF93000A)
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF99D3B8),
    onPrimary = Color(0xFF003827),
    primaryContainer = Color(0xFF134E3A),
    onPrimaryContainer = Color(0xFFB5EFD3),
    secondary = Color(0xFFEDC06A),
    onSecondary = Color(0xFF412D00),
    secondaryContainer = Color(0xFF3B2B06),
    onSecondaryContainer = Color(0xFFFFDEA5),
    tertiary = Color(0xFFFFB3AE),
    onTertiary = Color(0xFF51221F),
    tertiaryContainer = Color(0xFF4A2320),
    onTertiaryContainer = Color(0xFFFFDAD7),
    background = Color(0xFF101412),
    onBackground = Color(0xFFE4E8E5),
    surface = Color(0xFF101412),
    onSurface = Color(0xFFE4E8E5),
    surfaceVariant = Color(0xFF2C3430),
    onSurfaceVariant = Color(0xFFBCC4BF),
    surfaceContainerLowest = Color(0xFF0A0F0D),
    surfaceContainerLow = Color(0xFF161B19),
    surfaceContainer = Color(0xFF1C221F),
    surfaceContainerHigh = Color(0xFF232A27),
    surfaceContainerHighest = Color(0xFF2C3430),
    outline = Color(0xFF8A938D),
    outlineVariant = Color(0xFF2E3733),
    inverseSurface = Color(0xFFDFE4E0),
    inverseOnSurface = Color(0xFF2C312F),
    inversePrimary = Color(0xFF134E3A),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6)
)

private val MishkatShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun MishkatTheme(
    darkTheme: Boolean = false,
    comfortableReading: Boolean = false,
    readingFontKey: String = "cairo",
    reduceMotion: Boolean = false,
    content: @Composable () -> Unit
) {
    val effectiveReduceMotion = rememberEffectiveReduceMotion(reduceMotion)
    val selectedReadingFont = readingFontFamilyForKey(readingFontKey)
    val uiFont = if (readingFontKey == "almarai") AlmaraiFontFamily else CairoFontFamily
    val appTypography = androidx.compose.runtime.remember(uiFont) { buildMishkatTypography(uiFont) }
    val baseScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val baseExtended = if (darkTheme) DarkExtendedColors else LightExtendedColors
    val targetScheme = if (comfortableReading) {
        if (darkTheme) {
            baseScheme.copy(
                background = Color(0xFF131816),
                surface = Color(0xFF131816),
                surfaceContainerLow = Color(0xFF1A201D),
                onSurface = Color(0xFFE8ECE9)
            )
        } else {
            baseScheme.copy(
                background = Color(0xFFF6F1E4),
                surface = Color(0xFFF6F1E4),
                surfaceContainerLow = Color(0xFFEFE9DA)
            )
        }
    } else {
        baseScheme
    }

    val targetExtended = if (comfortableReading) {
        if (darkTheme) {
            baseExtended.copy(
                matnSurface = Color(0xFF232C27),
                surfaceContainerLow = Color(0xFF1A201D),
                cardElevatedBg = Color(0xFF1A201D)
            )
        } else {
            baseExtended.copy(
                matnSurface = Color(0xFFEBE4D6),
                surfaceContainerLow = Color(0xFFEFE9DA),
                cardElevatedBg = Color(0xFFEFE9DA)
            )
        }
    } else {
        baseExtended
    }

    val animBg by animateThemeColor(targetScheme.background, effectiveReduceMotion, "ThemeBg")
    val animOnBg by animateThemeColor(targetScheme.onBackground, effectiveReduceMotion, "ThemeOnBg")
    val animSurface by animateThemeColor(targetScheme.surface, effectiveReduceMotion, "ThemeSurface")
    val animOnSurface by animateThemeColor(targetScheme.onSurface, effectiveReduceMotion, "ThemeOnSurface")
    val animSurfaceLow by animateThemeColor(targetScheme.surfaceContainerLow, effectiveReduceMotion, "ThemeSurfaceLow")
    val animSurfaceContainer by animateThemeColor(targetScheme.surfaceContainer, effectiveReduceMotion, "ThemeSurfaceContainer")
    val animMatnSurface by animateThemeColor(targetExtended.matnSurface, effectiveReduceMotion, "ExtMatnSurface")
    val animOnMatnSurface by animateThemeColor(targetExtended.onMatnSurface, effectiveReduceMotion, "ExtOnMatnSurface")
    val animCardBorder by animateThemeColor(targetExtended.cardBorder, effectiveReduceMotion, "ExtCardBorder")
    val animSurfaceBright by animateThemeColor(targetExtended.surfaceBright, effectiveReduceMotion, "ExtSurfaceBright")

    val colorScheme = targetScheme.copy(
        background = animBg,
        onBackground = animOnBg,
        surface = animSurface,
        onSurface = animOnSurface,
        surfaceContainerLow = animSurfaceLow,
        surfaceContainer = animSurfaceContainer
    )
    val extended = targetExtended.copy(
        matnSurface = animMatnSurface,
        onMatnSurface = animOnMatnSurface,
        cardBorder = animCardBorder,
        surfaceBright = animSurfaceBright,
        surfaceContainerLow = animSurfaceLow,
        surfaceContainer = animSurfaceContainer
    )

    MaterialTheme(
        colorScheme = colorScheme,
        typography = appTypography,
        shapes = MishkatShapes
    ) {
        CompositionLocalProvider(
            LocalLayoutDirection provides LayoutDirection.Rtl,
            LocalMishkatColors provides extended,
            LocalReadingFontFamily provides selectedReadingFont,
            LocalReducedMotion provides effectiveReduceMotion
        ) {
            content()
        }
    }
}
