package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.data.ThemeMode

private val NovaDarkColorScheme = darkColorScheme(
    primary = NovaSkyAccent,
    onPrimary = Color(0xFF062033),
    primaryContainer = NovaPrimaryContainerDark,
    onPrimaryContainer = NovaOnPrimaryContainerDark,
    secondary = NovaCobaltPrimary,
    onSecondary = Color(0xFF0B1F3A),
    secondaryContainer = NovaSecondaryContainerDark,
    onSecondaryContainer = NovaOnSecondaryContainerDark,
    tertiary = NovaTealTertiary,
    onTertiary = Color(0xFF062926),
    tertiaryContainer = NovaTertiaryContainerDark,
    onTertiaryContainer = NovaOnTertiaryContainerDark,
    background = NovaBgDark,
    onBackground = NovaOnDark,
    surface = NovaSurfaceDark,
    onSurface = NovaOnDark,
    surfaceVariant = NovaSurfaceContainerDark,
    onSurfaceVariant = NovaOnVariantDark,
    surfaceContainerLowest = NovaBgDark,
    surfaceContainerLow = NovaSurfaceLowDark,
    surfaceContainer = NovaSurfaceContainerDark,
    surfaceContainerHigh = NovaSurfaceHighDark,
    surfaceContainerHighest = NovaSurfaceHighestDark,
    outline = NovaOutlineDark,
    outlineVariant = NovaOutlineVariantDark,
    error = NovaErrorDark,
    onError = Color(0xFF450A0A),
    errorContainer = NovaErrorContainerDark,
    onErrorContainer = NovaOnErrorContainerDark
)

private val NovaLightColorScheme = lightColorScheme(
    primary = NovaCobaltLight,
    onPrimary = Color.White,
    primaryContainer = NovaPrimaryContainerLight,
    onPrimaryContainer = NovaOnPrimaryContainerLight,
    secondary = NovaCyanLight,
    onSecondary = Color.White,
    secondaryContainer = NovaSecondaryContainerLight,
    onSecondaryContainer = NovaOnSecondaryContainerLight,
    tertiary = NovaTealLight,
    onTertiary = Color.White,
    tertiaryContainer = NovaTertiaryContainerLight,
    onTertiaryContainer = NovaOnTertiaryContainerLight,
    background = NovaBgLight,
    onBackground = NovaOnLight,
    surface = NovaSurfaceLight,
    onSurface = NovaOnLight,
    surfaceVariant = NovaSurfaceContainerLight,
    onSurfaceVariant = NovaOnVariantLight,
    surfaceContainerLowest = NovaSurfaceLight,
    surfaceContainerLow = NovaSurfaceLowLight,
    surfaceContainer = NovaSurfaceContainerLight,
    surfaceContainerHigh = NovaSurfaceHighLight,
    surfaceContainerHighest = NovaSurfaceHighestLight,
    outline = NovaOutlineLight,
    outlineVariant = NovaOutlineVariantLight,
    error = NovaErrorLight,
    onError = Color.White,
    errorContainer = NovaErrorContainerLight,
    onErrorContainer = NovaOnErrorContainerLight
)

val NovaShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun NovaTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val colorScheme = if (darkTheme) NovaDarkColorScheme else NovaLightColorScheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = NovaTypography,
        shapes = NovaShapes,
        content = content
    )
}
