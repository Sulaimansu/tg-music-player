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
    MaterialTheme(
        colorScheme = scheme,
        shapes = Shapes(
            small = RoundedCornerShape(10.dp),
            medium = RoundedCornerShape(14.dp),
            large = RoundedCornerShape(20.dp),
        ),
        content = content,
    )
}
