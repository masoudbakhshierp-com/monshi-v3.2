package com.example.ui.theme

import android.app.Activity
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.view.WindowCompat

val LocalIsDarkTheme = staticCompositionLocalOf { true }

private val ModernDarkColorScheme = darkColorScheme(
    primary = Color(0xFFA78BFA),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF3B1E6D),
    onPrimaryContainer = Color(0xFFEDE9FE),
    secondary = Color(0xFFC084FC),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF4A2075),
    onSecondaryContainer = Color(0xFFF3E8FF),
    tertiary = Color(0xFFFB923C),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFF3E220D),
    onTertiaryContainer = Color(0xFFFDBA74),
    background = DarkColorCanvasStart,
    onBackground = DarkColorOnSurface,
    surface = DarkColorSurfaceBase,
    onSurface = DarkColorOnSurface,
    surfaceVariant = DarkColorSurfaceVariant,
    onSurfaceVariant = DarkColorOnSurfaceMuted,
    outline = DarkColorOutline,
    outlineVariant = DarkColorOutlineVariant,
    error = CleanRedError,
    onError = Color.White,
    errorContainer = Color(0xFF3E1924),
    onErrorContainer = Color(0xFFFCA5A5)
)

private val ModernLightColorScheme = lightColorScheme(
    primary = Color(0xFF7C3AED),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEDE9FE),
    onPrimaryContainer = Color(0xFF4C1D95),
    secondary = Color(0xFF9333EA),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF3E8FF),
    onSecondaryContainer = Color(0xFF581C87),
    tertiary = Color(0xFFEA580C),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFEDD5),
    onTertiaryContainer = Color(0xFF9A3412),
    background = LightColorCanvasStart,
    onBackground = LightColorOnSurface,
    surface = LightColorSurfaceBase,
    onSurface = LightColorOnSurface,
    surfaceVariant = LightColorSurfaceVariant,
    onSurfaceVariant = LightColorOnSurfaceMuted,
    outline = LightColorOutline,
    outlineVariant = LightColorOutlineVariant,
    error = Color(0xFFDC2626),
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF991B1B)
)

@Composable
fun ZomorrodManagerTheme(
    darkTheme: Boolean = true,
    lightStatusBar: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) ModernDarkColorScheme else ModernLightColorScheme
    val context = LocalContext.current

    LaunchedEffect(context, lightStatusBar, darkTheme) {
        val activity = context as? Activity ?: return@LaunchedEffect
        val window = activity.window
        val insetsController = WindowCompat.getInsetsController(window, window.decorView)
        insetsController.isAppearanceLightStatusBars = lightStatusBar
        insetsController.isAppearanceLightNavigationBars = !darkTheme
    }

    CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Rtl,
        LocalIsDarkTheme provides darkTheme,
        LocalContentColor provides colorScheme.onSurface
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
