package com.nasser.mishkat

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Native translation of the Mishkat Stitch/Tailwind design tokens.
 * Keep these values centralized so every screen uses the same visual language.
 */
private object MishkatPalette {
    val lightPrimary = Color(0xFF003626)
    val lightOnPrimary = Color(0xFFFFFFFF)
    val lightPrimaryContainer = Color(0xFF134E3A)
    val lightOnPrimaryContainer = Color(0xFFB5EFD3)
    val lightSecondary = Color(0xFF7A5908)
    val lightOnSecondary = Color(0xFFFFFFFF)
    val lightSecondaryContainer = Color(0xFFFFEFD7)
    val lightOnSecondaryContainer = Color(0xFF5D4200)
    val lightTertiary = Color(0xFF4F1F1D)
    val lightOnTertiary = Color(0xFFFFFFFF)
    val lightTertiaryContainer = Color(0xFFFFEDEB)
    val lightOnTertiaryContainer = Color(0xFF51221F)
    val lightError = Color(0xFFBA1A1A)
    val lightOnError = Color(0xFFFFFFFF)
    val lightErrorContainer = Color(0xFFFFDAD6)
    val lightOnErrorContainer = Color(0xFF93000A)
    val lightBackground = Color(0xFFFAF7F0)
    val lightOnBackground = Color(0xFF181D1B)
    val lightSurface = Color(0xFFFAF7F0)
    val lightSurfaceDim = Color(0xFFE8E3D8)
    val lightSurfaceBright = Color(0xFFFFFDF9)
    val lightSurfaceLowest = Color(0xFFFFFFFF)
    val lightSurfaceLow = Color(0xFFF3EFE6)
    val lightSurfaceContainer = Color(0xFFECE7DC)
    val lightSurfaceHigh = Color(0xFFE5DFD3)
    val lightSurfaceHighest = Color(0xFFDDD6C8)
    val lightOnSurface = Color(0xFF181D1B)
    val lightSurfaceVariant = Color(0xFFE6E1D5)
    val lightOnSurfaceVariant = Color(0xFF434845)
    val lightOutline = Color(0xFF737875)
    val lightOutlineVariant = Color(0xFFD5CEC0)
    val lightMatn = Color(0xFFEFEAE0)
    val lightOnMatn = Color(0xFF131816)

    val darkPrimary = Color(0xFF99D3B8)
    val darkOnPrimary = Color(0xFF003827)
    val darkPrimaryContainer = Color(0xFF134E3A)
    val darkOnPrimaryContainer = Color(0xFFB5EFD3)
    val darkSecondary = Color(0xFFEDC06A)
    val darkOnSecondary = Color(0xFF412D00)
    val darkSecondaryContainer = Color(0xFF3B2B06)
    val darkOnSecondaryContainer = Color(0xFFFFDEA5)
    val darkTertiary = Color(0xFFFFB3AE)
    val darkOnTertiary = Color(0xFF51221F)
    val darkTertiaryContainer = Color(0xFF4A2320)
    val darkOnTertiaryContainer = Color(0xFFFFDAD7)
    val darkError = Color(0xFFFFB4AB)
    val darkOnError = Color(0xFF690005)
    val darkErrorContainer = Color(0xFF93000A)
    val darkOnErrorContainer = Color(0xFFFFDAD6)
    val darkBackground = Color(0xFF101412)
    val darkOnBackground = Color(0xFFE4E8E5)
    val darkSurface = Color(0xFF101412)
    val darkSurfaceDim = Color(0xFF0C100E)
    val darkSurfaceBright = Color(0xFF262C29)
    val darkSurfaceLowest = Color(0xFF0A0F0D)
    val darkSurfaceLow = Color(0xFF161B19)
    val darkSurfaceContainer = Color(0xFF1C221F)
    val darkSurfaceHigh = Color(0xFF232A27)
    val darkSurfaceHighest = Color(0xFF2C3430)
    val darkOnSurface = Color(0xFFE4E8E5)
    val darkSurfaceVariant = Color(0xFF2C3430)
    val darkOnSurfaceVariant = Color(0xFFBCC4BF)
    val darkOutline = Color(0xFF8A938D)
    val darkOutlineVariant = Color(0xFF2E3733)
    val darkMatn = Color(0xFF1F2823)
    val darkOnMatn = Color(0xFFF2EFE9)
}

private val MishkatLightColors = lightColorScheme(
    primary = MishkatPalette.lightPrimary,
    onPrimary = MishkatPalette.lightOnPrimary,
    primaryContainer = MishkatPalette.lightPrimaryContainer,
    onPrimaryContainer = MishkatPalette.lightOnPrimaryContainer,
    secondary = MishkatPalette.lightSecondary,
    onSecondary = MishkatPalette.lightOnSecondary,
    secondaryContainer = MishkatPalette.lightSecondaryContainer,
    onSecondaryContainer = MishkatPalette.lightOnSecondaryContainer,
    tertiary = MishkatPalette.lightTertiary,
    onTertiary = MishkatPalette.lightOnTertiary,
    tertiaryContainer = MishkatPalette.lightTertiaryContainer,
    onTertiaryContainer = MishkatPalette.lightOnTertiaryContainer,
    error = MishkatPalette.lightError,
    onError = MishkatPalette.lightOnError,
    errorContainer = MishkatPalette.lightErrorContainer,
    onErrorContainer = MishkatPalette.lightOnErrorContainer,
    background = MishkatPalette.lightBackground,
    onBackground = MishkatPalette.lightOnBackground,
    surface = MishkatPalette.lightSurface,
    onSurface = MishkatPalette.lightOnSurface,
    surfaceVariant = MishkatPalette.lightSurfaceVariant,
    onSurfaceVariant = MishkatPalette.lightOnSurfaceVariant,
    outline = MishkatPalette.lightOutline,
    outlineVariant = MishkatPalette.lightOutlineVariant,
    inverseSurface = Color(0xFF2C312F),
    inverseOnSurface = Color(0xFFEDF2EE),
    inversePrimary = Color(0xFF99D3B8)
)

private val MishkatDarkColors = darkColorScheme(
    primary = MishkatPalette.darkPrimary,
    onPrimary = MishkatPalette.darkOnPrimary,
    primaryContainer = MishkatPalette.darkPrimaryContainer,
    onPrimaryContainer = MishkatPalette.darkOnPrimaryContainer,
    secondary = MishkatPalette.darkSecondary,
    onSecondary = MishkatPalette.darkOnSecondary,
    secondaryContainer = MishkatPalette.darkSecondaryContainer,
    onSecondaryContainer = MishkatPalette.darkOnSecondaryContainer,
    tertiary = MishkatPalette.darkTertiary,
    onTertiary = MishkatPalette.darkOnTertiary,
    tertiaryContainer = MishkatPalette.darkTertiaryContainer,
    onTertiaryContainer = MishkatPalette.darkOnTertiaryContainer,
    error = MishkatPalette.darkError,
    onError = MishkatPalette.darkOnError,
    errorContainer = MishkatPalette.darkErrorContainer,
    onErrorContainer = MishkatPalette.darkOnErrorContainer,
    background = MishkatPalette.darkBackground,
    onBackground = MishkatPalette.darkOnBackground,
    surface = MishkatPalette.darkSurface,
    onSurface = MishkatPalette.darkOnSurface,
    surfaceVariant = MishkatPalette.darkSurfaceVariant,
    onSurfaceVariant = MishkatPalette.darkOnSurfaceVariant,
    outline = MishkatPalette.darkOutline,
    outlineVariant = MishkatPalette.darkOutlineVariant,
    inverseSurface = Color(0xFFDFE4E0),
    inverseOnSurface = Color(0xFF2C312F),
    inversePrimary = Color(0xFF134E3A)
)

private val MishkatTypography = Typography(
    displayLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 34.sp, lineHeight = 46.sp),
    headlineLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 34.sp),
    headlineMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 30.sp),
    titleLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 18.sp, lineHeight = 28.sp),
    titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 24.sp),
    bodyLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 15.sp, lineHeight = 25.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 22.sp),
    labelLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 18.sp),
    labelSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, lineHeight = 16.sp)
)

@Composable
fun MishkatTheme(darkTheme: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) MishkatDarkColors else MishkatLightColors,
        typography = MishkatTypography,
        content = content
    )
}

@Composable
fun MishkatCard(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(contentPadding),
            content = content
        )
    }
}

@Composable
fun MishkatSectionTitle(title: String, modifier: Modifier = Modifier) {
    Text(
        text = title,
        modifier = modifier.padding(top = 8.dp, bottom = 8.dp),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface
    )
}

@Composable
fun MishkatPageHeader(title: String, subtitle: String? = null, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 12.dp)) {
        Text(title, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface)
        if (!subtitle.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun MishkatMatnSurface(content: @Composable ColumnScope.() -> Unit) {
    val dark = MaterialTheme.colorScheme.background == MishkatPalette.darkBackground
    Column(
        modifier = Modifier.fillMaxWidth()
            .background(if (dark) MishkatPalette.darkMatn else MishkatPalette.lightMatn, RoundedCornerShape(12.dp))
            .padding(16.dp),
        content = content
    )
}
