package com.k2fsa.sherpa.onnx.dictation.ui.theme

import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.k2fsa.sherpa.onnx.dictation.model.DisplaySettingsRepository

enum class AppThemeMode(val code: Int, val label: String) {
    LIGHT(0, "白天模式"),
    DARK(1, "黑夜模式"),
    SYSTEM(2, "跟随系统");

    companion object {
        fun fromCode(code: Int): AppThemeMode = entries.firstOrNull { it.code == code } ?: SYSTEM
    }
}

data class AppColors(
    val background: Color,
    val cardBackground: Color,
    val cardBorder: Color,
    val cardHighlight: Color,
    val surfaceVariant: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accent: Color,
    val accentLight: Color,
    val accentDark: Color,
    val accentTransparent: Color,
    val stateSuccess: Color,
    val successGreen: Color,
    val stateBlue: Color,
    val statePurple: Color,
    val bottomNavBackground: Color,
    val isDark: Boolean
)

val LightColorPalette = AppColors(
    background = RawLightBackground,
    cardBackground = RawLightCardBackground,
    cardBorder = RawLightCardBorder,
    cardHighlight = RawLightCardHighlight,
    surfaceVariant = RawLightCardHighlight,
    textPrimary = RawLightTextPrimary,
    textSecondary = RawLightTextSecondary,
    textMuted = RawLightTextMuted,
    accent = WarmGold,
    accentLight = WarmGoldLight,
    accentDark = WarmGoldDark,
    accentTransparent = EditorialAccentSoft,
    stateSuccess = EditorialSage,
    successGreen = EditorialSage,
    stateBlue = Color(0xFF3B82F6),
    statePurple = Color(0xFF8B5CF6),
    bottomNavBackground = RawLightBottomNav,
    isDark = false
)

val DarkColorPalette = AppColors(
    background = RawDarkBackground,
    cardBackground = RawDarkCardBackground,
    cardBorder = RawDarkCardBorder,
    cardHighlight = RawDarkCardHighlight,
    surfaceVariant = RawDarkCardHighlight,
    textPrimary = RawDarkTextPrimary,
    textSecondary = RawDarkTextSecondary,
    textMuted = RawDarkTextMuted,
    accent = WarmGold,
    accentLight = WarmGoldLight,
    accentDark = WarmGoldDark,
    accentTransparent = EditorialAccentSoft,
    stateSuccess = Color(0xFF4CAF50),
    successGreen = EditorialSage,
    stateBlue = Color(0xFF2196F3),
    statePurple = Color(0xFF9C27B0),
    bottomNavBackground = RawDarkBottomNav,
    isDark = true
)

val LocalAppColors = staticCompositionLocalOf { DarkColorPalette }

object AppTheme {
    val colors: AppColors
        @Composable
        get() = LocalAppColors.current
}

private val DarkColorScheme = darkColorScheme(
    primary = WarmGold,
    onPrimary = Color.Black,
    primaryContainer = RawDarkCardHighlight,
    onPrimaryContainer = WarmGoldLight,
    secondary = WarmGoldLight,
    onSecondary = Color.Black,
    background = RawDarkBackground,
    onBackground = RawDarkTextPrimary,
    surface = RawDarkCardBackground,
    onSurface = RawDarkTextPrimary,
    surfaceVariant = RawDarkCardHighlight,
    onSurfaceVariant = RawDarkTextSecondary,
    outline = RawDarkCardBorder
)

private val LightColorScheme = lightColorScheme(
    primary = WarmGold,
    onPrimary = Color.White,
    primaryContainer = RawLightCardHighlight,
    onPrimaryContainer = WarmGoldDark,
    secondary = WarmGoldLight,
    onSecondary = Color.White,
    background = RawLightBackground,
    onBackground = RawLightTextPrimary,
    surface = RawLightCardBackground,
    onSurface = RawLightTextPrimary,
    surfaceVariant = RawLightCardHighlight,
    onSurfaceVariant = RawLightTextSecondary,
    outline = RawLightCardBorder
)

@Composable
fun DictationAppTheme(
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    DisplaySettingsRepository.initialize(context)
    val themeMode by DisplaySettingsRepository.appThemeMode.collectAsState()
    val isSystemDark = isSystemInDarkTheme()

    val useDark = when (themeMode) {
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
        AppThemeMode.SYSTEM -> isSystemDark
    }

    val appColors = if (useDark) DarkColorPalette else LightColorPalette
    val materialScheme = if (useDark) DarkColorScheme else LightColorScheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        LaunchedEffect(useDark) {
            val activity = view.context as? ComponentActivity ?: return@LaunchedEffect
            val transparent = android.graphics.Color.TRANSPARENT
            val barStyle = if (useDark) {
                SystemBarStyle.dark(transparent)
            } else {
                SystemBarStyle.light(transparent, transparent)
            }
            activity.enableEdgeToEdge(
                statusBarStyle = barStyle,
                navigationBarStyle = barStyle
            )
            val window = activity.window
            WindowCompat.setDecorFitsSystemWindows(window, false)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                window.isStatusBarContrastEnforced = false
                window.isNavigationBarContrastEnforced = false
            }
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = !useDark
            insetsController.isAppearanceLightNavigationBars = !useDark
        }
    }

    CompositionLocalProvider(LocalAppColors provides appColors) {
        MaterialTheme(
            colorScheme = materialScheme,
            content = content
        )
    }
}
