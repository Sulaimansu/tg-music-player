@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package org.sulaimansu.tgmusic

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.Typography
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight

private val CairoFamily = FontFamily(
    Font(R.font.cairo, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
    Font(R.font.cairo, FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))),
    Font(R.font.cairo, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700))),
)
private val TajawalFamily = FontFamily(
    Font(R.font.tajawal_regular, FontWeight.Normal),
    Font(R.font.tajawal_medium, FontWeight.Medium),
    Font(R.font.tajawal_bold, FontWeight.Bold),
)

private fun Typography.withFamily(f: FontFamily): Typography {
    fun TextStyle.w() = copy(fontFamily = f)
    return copy(
        displayLarge = displayLarge.w(), displayMedium = displayMedium.w(), displaySmall = displaySmall.w(),
        headlineLarge = headlineLarge.w(), headlineMedium = headlineMedium.w(), headlineSmall = headlineSmall.w(),
        titleLarge = titleLarge.w(), titleMedium = titleMedium.w(), titleSmall = titleSmall.w(),
        bodyLarge = bodyLarge.w(), bodyMedium = bodyMedium.w(), bodySmall = bodySmall.w(),
        labelLarge = labelLarge.w(), labelMedium = labelMedium.w(), labelSmall = labelSmall.w(),
    )
}

private val TgDark = darkColorScheme(
    primary = Color(0xFF5EB5F7),
    onPrimary = Color(0xFF00243D),
    primaryContainer = Color(0xFF2B5278),
    onPrimaryContainer = Color.White,
    secondary = Color(0xFF6AB2F2),
    secondaryContainer = Color(0xFF24394D),
    onSecondaryContainer = Color.White,
    background = Color(0xFF0E1621),
    onBackground = Color.White,
    surface = Color(0xFF17212B),
    onSurface = Color.White,
    surfaceVariant = Color(0xFF1F2C3A),
    onSurfaceVariant = Color(0xFF8A9BAC),
    surfaceTint = Color(0xFF5EB5F7),
    outlineVariant = Color(0xFF243242),
)

private val TgLight = lightColorScheme(
    primary = Color(0xFF2AABEE),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD7EEFB),
    onPrimaryContainer = Color(0xFF0B3A57),
    secondary = Color(0xFF3390EC),
    secondaryContainer = Color(0xFFE3F1FC),
    onSecondaryContainer = Color(0xFF0B3A57),
    background = Color.White,
    onBackground = Color(0xFF000000),
    surface = Color.White,
    onSurface = Color(0xFF000000),
    surfaceVariant = Color(0xFFF1F3F5),
    onSurfaceVariant = Color(0xFF707579),
    outlineVariant = Color(0xFFE6E9EC),
)

@Composable
fun TgTheme(content: @Composable () -> Unit) {
    val mode by Settings.themeMode.collectAsState()
    val dynamic by Settings.dynamicColor.collectAsState()
    val amoled by Settings.amoled.collectAsState()
    val dark = when (mode) {
        "light" -> false
        "dark" -> true
        else -> isSystemInDarkTheme()
    }
    val ctx = LocalContext.current
    var scheme = when {
        dynamic && Build.VERSION.SDK_INT >= 31 ->
            if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        dark -> TgDark
        else -> TgLight
    }
    if (dark && amoled) {
        scheme = scheme.copy(background = Color.Black, surface = Color.Black, surfaceVariant = Color(0xFF121212))
    }
    val font by Settings.font.collectAsState()
    val fontScale by Settings.fontScale.collectAsState()
    val typo = when (font) {
        "cairo" -> Typography().withFamily(CairoFamily)
        "tajawal" -> Typography().withFamily(TajawalFamily)
        else -> Typography()
    }
    val mult = when (fontScale) { "small" -> 0.9f; "large" -> 1.15f; "xl" -> 1.3f; else -> 1f }
    val base = LocalDensity.current
    val dir = if (Lang.isArabic()) LayoutDirection.Rtl else LayoutDirection.Ltr
    CompositionLocalProvider(
        LocalDensity provides Density(base.density, base.fontScale * mult),
        LocalLayoutDirection provides dir,
    ) {
    MaterialTheme(
        colorScheme = scheme,
        typography = typo,
        shapes = Shapes(
            extraSmall = RoundedCornerShape(12.dp),
            small = RoundedCornerShape(16.dp),
            medium = RoundedCornerShape(20.dp),
            large = RoundedCornerShape(26.dp),
            extraLarge = RoundedCornerShape(32.dp),
        ),
        content = content,
    )
    }
}
