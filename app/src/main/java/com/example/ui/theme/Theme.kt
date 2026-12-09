package com.example.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.example.data.AppThemeMode

private val AmoledColorScheme = darkColorScheme(
    primary = PureCrimson,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF3E0A18),
    onPrimaryContainer = Color(0xFFFFD9E0),
    secondary = PureTeal,
    onSecondary = Color(0xFF00241F),
    secondaryContainer = Color(0xFF062C28),
    onSecondaryContainer = Color(0xFFA7F7EC),
    tertiary = PureAmber,
    onTertiary = Color(0xFF1F1200),
    background = AmoledBackground,
    onBackground = AmoledOnSurface,
    surface = AmoledSurface,
    onSurface = AmoledOnSurface,
    surfaceVariant = AmoledSurfaceContainerHigh,
    onSurfaceVariant = AmoledOnSurfaceVariant,
    surfaceContainerLowest = AmoledBackground,
    surfaceContainerLow = AmoledSurface,
    surfaceContainer = AmoledSurfaceContainer,
    surfaceContainerHigh = AmoledSurfaceContainerHigh,
    surfaceContainerHighest = Color(0xFF232735),
    outline = AmoledOutline,
    outlineVariant = Color(0xFF1A1E29)
)

private val DarkSlateColorScheme = darkColorScheme(
    primary = PureCrimson,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF471222),
    onPrimaryContainer = Color(0xFFFFD9E1),
    secondary = PureTeal,
    onSecondary = Color(0xFF002520),
    secondaryContainer = Color(0xFF0D3332),
    onSecondaryContainer = Color(0xFF99F6EA),
    tertiary = PureAmber,
    onTertiary = Color(0xFF1F1200),
    background = SlateBackground,
    onBackground = SlateOnSurface,
    surface = SlateSurface,
    onSurface = SlateOnSurface,
    surfaceVariant = SlateSurfaceContainerHigh,
    onSurfaceVariant = SlateOnSurfaceVariant,
    surfaceContainerLowest = Color(0xFF0B0F16),
    surfaceContainerLow = SlateSurface,
    surfaceContainer = SlateSurfaceContainer,
    surfaceContainerHigh = SlateSurfaceContainerHigh,
    surfaceContainerHighest = Color(0xFF2F3D55),
    outline = SlateOutline,
    outlineVariant = Color(0xFF243044)
)

private val CleanLightColorScheme = lightColorScheme(
    primary = PureCrimsonDark,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE4EA),
    onPrimaryContainer = Color(0xFF5D0019),
    secondary = PureTealDark,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCCFBF1),
    onSecondaryContainer = Color(0xFF042F2E),
    tertiary = Color(0xFFD97706),
    onTertiary = Color.White,
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceContainerHigh,
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFCFDFF),
    surfaceContainer = LightSurfaceContainer,
    surfaceContainerHigh = LightSurfaceContainerHigh,
    surfaceContainerHighest = Color(0xFFD8DEE9),
    outline = LightOutline,
    outlineVariant = Color(0xFFE5E9F0)
)

@Composable
fun StreamPureTheme(
    themeMode: AppThemeMode = AppThemeMode.AMOLED,
    content: @Composable () -> Unit
) {
    val isLight = themeMode == AppThemeMode.CLEAN_LIGHT
    val colorScheme = when (themeMode) {
        AppThemeMode.AMOLED -> AmoledColorScheme
        AppThemeMode.DARK_SLATE -> DarkSlateColorScheme
        AppThemeMode.CLEAN_LIGHT -> CleanLightColorScheme
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = isLight
                    isAppearanceLightNavigationBars = isLight
                }
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = StreamPureTypography,
        content = content
    )
}
