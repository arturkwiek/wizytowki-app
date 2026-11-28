package com.wizytowki.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

/** Brand blue of the app and its icon (docs/UI_REDESIGN.md, section 1). */
val BrandBlue = Color(0xFF2F5BEA)

private val DarkColors = darkColorScheme(
    primary = BrandBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF223A86),
    onPrimaryContainer = Color(0xFFDCE4FF),
    inversePrimary = BrandBlue,
    secondary = Color(0xFFAFC6FF),
    onSecondary = Color(0xFF0E1A3D),
    secondaryContainer = Color(0xFF232A3A),
    onSecondaryContainer = Color(0xFFDCE4FF),
    tertiary = Color(0xFFF6C86A),
    onTertiary = Color(0xFF2E2412),
    tertiaryContainer = Color(0xFF3A2E14),
    onTertiaryContainer = Color(0xFFFBE3B0),
    background = Color(0xFF0E121B),
    onBackground = Color(0xFFE6E9F2),
    surface = Color(0xFF0E121B),
    onSurface = Color(0xFFE6E9F2),
    surfaceVariant = Color(0xFF1A2030),
    onSurfaceVariant = Color(0xFFA9B0C2),
    surfaceTint = Color(0xFF0E121B),
    surfaceBright = Color(0xFF232A3A),
    surfaceDim = Color(0xFF0E121B),
    surfaceContainerLowest = Color(0xFF0A0D14),
    surfaceContainerLow = Color(0xFF121722),
    surfaceContainer = Color(0xFF161B27),
    surfaceContainerHigh = Color(0xFF1A2030),
    surfaceContainerHighest = Color(0xFF202738),
    outline = Color(0xFF5A6276),
    outlineVariant = Color(0xFF232A3A),
    inverseSurface = Color(0xFFE6E9F2),
    inverseOnSurface = Color(0xFF161B27),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
)

/** Light theme: the same brand blue and amber warning, light backgrounds (Material 3, seed #2F5BEA). */
private val LightColors = lightColorScheme(
    primary = BrandBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE1FF),
    onPrimaryContainer = Color(0xFF00164F),
    inversePrimary = Color(0xFFB6C4FF),
    secondary = Color(0xFF2449C4),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDDE1F9),
    onSecondaryContainer = Color(0xFF151B2C),
    tertiary = Color(0xFF8A5A00),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFDF0D5),
    onTertiaryContainer = Color(0xFF4A3200),
    background = Color(0xFFFAF8FF),
    onBackground = Color(0xFF1A1B22),
    surface = Color(0xFFFAF8FF),
    onSurface = Color(0xFF1A1B22),
    surfaceVariant = Color(0xFFE8E7F1),
    onSurfaceVariant = Color(0xFF45464F),
    surfaceTint = Color(0xFFFAF8FF),
    surfaceBright = Color(0xFFFAF8FF),
    surfaceDim = Color(0xFFDAD9E2),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF4F3FC),
    surfaceContainer = Color(0xFFEEEDF6),
    surfaceContainerHigh = Color(0xFFE8E7F1),
    surfaceContainerHighest = Color(0xFFE3E1EB),
    outline = Color(0xFF767680),
    outlineVariant = Color(0xFFC6C6D0),
    inverseSurface = Color(0xFF2F3038),
    inverseOnSurface = Color(0xFFF1F0F9),
)

/**
 * Colours outside the Material roles (docs/UI_REDESIGN.md, section 1): light blue for links, icons
 * and section headings, muted text for dates, the bottom bar, the amber warning and the avatars.
 */
@Immutable
data class WizytowkiColors(
    val link: Color,
    val sectionHeader: Color,
    val muted: Color,
    val bottomBar: Color,
    val bottomBarLine: Color,
    val warningContainer: Color,
    val warningContainerStrong: Color,
    val warningOutline: Color,
    val onWarningContainer: Color,
    val avatars: List<Pair<Color, Color>>,
)

private val Avatars = listOf(
    Color(0xFF2B3A6B) to Color(0xFFD9E2FF),
    Color(0xFF4A3A1F) to Color(0xFFFBDFA6),
    Color(0xFF1F4A43) to Color(0xFFB8EFE3),
    Color(0xFF46284A) to Color(0xFFF3C8F0),
)

private val DarkExtra = WizytowkiColors(
    link = Color(0xFFAFC6FF),
    sectionHeader = Color(0xFF8FA9F5),
    muted = Color(0xFF8A92A6),
    bottomBar = Color(0xFF121722),
    bottomBarLine = Color(0xFF232A3A),
    warningContainer = Color(0xFF2E2412),
    warningContainerStrong = Color(0xFF3A2E14),
    warningOutline = Color(0xFFF6C86A),
    onWarningContainer = Color(0xFFFBE3B0),
    avatars = Avatars,
)

private val LightExtra = WizytowkiColors(
    link = BrandBlue,
    sectionHeader = Color(0xFF2449C4),
    muted = Color(0xFF6B7080),
    bottomBar = Color(0xFFF4F3FC),
    bottomBarLine = Color(0xFFDDDCE6),
    warningContainer = Color(0xFFFDF0D5),
    warningContainerStrong = Color(0xFFFBE6BA),
    warningOutline = Color(0xFFC98A12),
    onWarningContainer = Color(0xFF4A3200),
    avatars = Avatars,
)

private val LocalWizytowkiColors = staticCompositionLocalOf { DarkExtra }

/** Shapes of section 1: fields 14 dp, cards and sections 20 dp, large tiles and pills 28 dp. */
private val WizytowkiShapes = Shapes(
    extraSmall = RoundedCornerShape(14.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/** Main buttons (18 dp). */
val MainButtonShape = RoundedCornerShape(18.dp)

/** Extra colours of the app theme, next to [MaterialTheme.colorScheme]. */
object WizytowkiTheme {
    val colors: WizytowkiColors
        @Composable @ReadOnlyComposable get() = LocalWizytowkiColors.current
}

/**
 * Fixed colours, the same on every phone: dynamic (wallpaper) colours are off (`dynamicColor = false`
 * in the design, docs/UI_REDESIGN.md), so the app looks as designed.
 */
@Composable
fun WizytowkiAppTheme(
    useDarkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (useDarkTheme) DarkColors else LightColors
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = colorScheme.background.toArgb()
            window.navigationBarColor = colorScheme.background.toArgb()
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !useDarkTheme
                isAppearanceLightNavigationBars = !useDarkTheme
            }
        }
    }
    CompositionLocalProvider(LocalWizytowkiColors provides if (useDarkTheme) DarkExtra else LightExtra) {
        MaterialTheme(colorScheme = colorScheme, shapes = WizytowkiShapes, content = content)
    }
}
