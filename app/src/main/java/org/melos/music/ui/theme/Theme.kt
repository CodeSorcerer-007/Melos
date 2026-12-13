package org.melos.music.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val DarkColorScheme = darkColorScheme(
    primary = MelosPurpleWave,
    onPrimary = MelosOledBlack,
    primaryContainer = MelosDarkSurfaceVariant,
    onPrimaryContainer = MelosPurpleWave,
    secondary = MelosPurpleDeep,
    onSecondary = MelosOledBlack,
    background = MelosOledBlack,
    onBackground = MelosTextPrimaryDark,
    surface = MelosDarkSurface,
    onSurface = MelosTextPrimaryDark,
    surfaceVariant = MelosDarkSurfaceVariant,
    onSurfaceVariant = MelosTextSecondaryDark,
    outline = MelosDarkBorder,
    surfaceTint = Color.Transparent
)

private val LightColorScheme = lightColorScheme(
    primary = MelosPurpleLightPrimary,
    onPrimary = MelosLightSurface,
    primaryContainer = MelosLightSurfaceVariant,
    onPrimaryContainer = MelosTextPrimaryLight,
    secondary = MelosPurpleLightPrimary,
    onSecondary = MelosLightSurface,
    background = MelosLightBackground,
    onBackground = MelosTextPrimaryLight,
    surface = MelosLightSurface,
    onSurface = MelosTextPrimaryLight,
    surfaceVariant = MelosLightSurfaceVariant,
    onSurfaceVariant = MelosTextSecondaryLight,
    outline = MelosLightBorder,
    surfaceTint = Color.Transparent
)

@Composable
fun MelosTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = colorScheme.background.toArgb()
            window.navigationBarColor = colorScheme.background.toArgb()
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = MelosTypography,
        shapes = MelosShapes,
        content = content
    )
}
