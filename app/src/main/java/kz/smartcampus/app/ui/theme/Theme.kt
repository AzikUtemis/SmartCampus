package kz.smartcampus.app.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

// ---------------------------------------------------------------------------
// Dark Theme (Navy Blue Background & Gold Accents)
// ---------------------------------------------------------------------------
private val NavyGoldDarkColorScheme = darkColorScheme(
    primary = Gold400,
    onPrimary = Gold950,
    primaryContainer = Gold800,
    onPrimaryContainer = Gold100,
    inversePrimary = Gold600,

    secondary = Silver,
    onSecondary = Navy900,
    secondaryContainer = Navy800,
    onSecondaryContainer = TextHigh,

    tertiary = Gold200,
    onTertiary = Gold950,
    tertiaryContainer = Gold800,
    onTertiaryContainer = Gold100,

    background = Navy900,
    onBackground = TextHigh,
    surface = Navy900,
    onSurface = TextHigh,
    surfaceVariant = Navy850,
    onSurfaceVariant = TextMedium,
    surfaceTint = Navy500,

    error = StatusUnavailable,
    onError = Color(0xFF3B0A06),
    errorContainer = Color(0xFF6B1D16),
    onErrorContainer = Color(0xFFFFDAD5),

    outline = Navy500,
    outlineVariant = Navy750,
    scrim = Navy950,

    surfaceDim = Navy950,
    surfaceBright = Navy700,
    surfaceContainerLowest = Navy950,
    surfaceContainerLow = Navy925,
    surfaceContainer = Navy875,
    surfaceContainerHigh = Navy850,
    surfaceContainerHighest = Navy800,
)

// ---------------------------------------------------------------------------
// Light Theme (Clean Crisp Light Background & Noble Gold Accents)
// ---------------------------------------------------------------------------
private val NavyGoldLightColorScheme = lightColorScheme(
    primary = Gold500,
    onPrimary = Color.White,
    primaryContainer = Gold100,
    onPrimaryContainer = Gold950,
    inversePrimary = Gold300,

    secondary = Navy800,
    onSecondary = Color.White,
    secondaryContainer = LightSurfaceVariant,
    onSecondaryContainer = LightTextHigh,

    tertiary = Gold600,
    onTertiary = Color.White,
    tertiaryContainer = Gold100,
    onTertiaryContainer = Gold950,

    background = LightBg,
    onBackground = LightTextHigh,
    surface = LightSurface,
    onSurface = LightTextHigh,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightTextMedium,
    surfaceTint = Gold500,

    error = StatusUnavailable,
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF991B1B),

    outline = LightBorder,
    outlineVariant = Color(0xFFE2E8F0),
    scrim = Navy950,

    surfaceDim = Color(0xFFE5E9F0),
    surfaceBright = Color.White,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = LightSurface,
    surfaceContainer = LightSurfaceContainer,
    surfaceContainerHigh = Color(0xFFE8EEF7),
    surfaceContainerHighest = Color(0xFFDFE6F2),
)

private val LocalExtendedColors = staticCompositionLocalOf { DarkExtendedColors }
val LocalThemeIsDark = compositionLocalOf { true }

@Composable
fun SmartCampusTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) NavyGoldDarkColorScheme else NavyGoldLightColorScheme
    val extendedColors = if (darkTheme) DarkExtendedColors else LightExtendedColors

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            window.statusBarColor = colorScheme.background.toArgb()
            window.navigationBarColor = colorScheme.surface.toArgb()
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = !darkTheme
            insetsController.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    CompositionLocalProvider(
        LocalExtendedColors provides extendedColors,
        LocalThemeIsDark provides darkTheme
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = SmartCampusTypography,
            shapes = SmartCampusShapes,
            content = content
        )
    }
}

/** Быстрый доступ к расширенным цветам палитры */
object SmartCampusTheme {
    val extendedColors: ExtendedColors
        @Composable
        @ReadOnlyComposable
        get() = LocalExtendedColors.current

    val isDark: Boolean
        @Composable
        @ReadOnlyComposable
        get() = LocalThemeIsDark.current
}