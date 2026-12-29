package com.cloudbeat.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.cloudbeat.app.data.model.AccentPreset
import com.cloudbeat.app.data.model.AppThemeMode

@Immutable
data class CloudBeatColors(
    val isDark: Boolean,
    val accent: Color,
    val onAccent: Color,
    val bgBase: Color,
    val bgChrome: Color,
    val bgElevated: Color,
    val bgCard: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val divider: Color,
    val danger: Color
)

val LocalCloudBeatColors = staticCompositionLocalOf {
    CloudBeatColors(
        isDark = true,
        accent = BrandGreen,
        onAccent = BgBlack,
        bgBase = BgBase,
        bgChrome = BgBlack,
        bgElevated = BgElevated,
        bgCard = BgCard,
        textPrimary = TextPrimary,
        textSecondary = TextSecondary,
        divider = DividerSubtle,
        danger = DangerRed
    )
}

@Composable
fun CloudBeatTheme(
    themeMode: AppThemeMode = AppThemeMode.DARK,
    accentPreset: AccentPreset = AccentPreset.EMERALD,
    content: @Composable () -> Unit
) {
    val accent = Color(accentPreset.colorHex)
    val onAccent = Color(0xFF0A0A0A)

    val palette = when (themeMode) {
        AppThemeMode.DARK -> CloudBeatColors(
            isDark = true,
            accent = accent,
            onAccent = onAccent,
            bgBase = BgBase,
            bgChrome = BgBlack,
            bgElevated = BgElevated,
            bgCard = BgCard,
            textPrimary = TextPrimary,
            textSecondary = TextSecondary,
            divider = DividerSubtle,
            danger = DangerRed
        )
        AppThemeMode.AMOLED -> CloudBeatColors(
            isDark = true,
            accent = accent,
            onAccent = onAccent,
            bgBase = Color(0xFF000000),
            bgChrome = Color(0xFF000000),
            bgElevated = Color(0xFF0E0E0E),
            bgCard = Color(0xFF171717),
            textPrimary = Color(0xFFFFFFFF),
            textSecondary = Color(0xFFA8A8A8),
            divider = Color(0xFF222222),
            danger = DangerRed
        )
        AppThemeMode.LIGHT -> CloudBeatColors(
            isDark = false,
            accent = accent,
            onAccent = Color(0xFF0A0A0A),
            bgBase = Color(0xFFF6F7F9),
            bgChrome = Color(0xFFFFFFFF),
            bgElevated = Color(0xFFFFFFFF),
            bgCard = Color(0xFFECEEF2),
            textPrimary = Color(0xFF111318),
            textSecondary = Color(0xFF5A6270),
            divider = Color(0xFFDDE1E7),
            danger = Color(0xFFD32F2F)
        )
    }

    val colorScheme = if (palette.isDark) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            secondary = palette.accent,
            onSecondary = palette.onAccent,
            background = palette.bgBase,
            onBackground = palette.textPrimary,
            surface = palette.bgElevated,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.bgCard,
            onSurfaceVariant = palette.textSecondary,
            error = palette.danger,
            onError = Color.White,
            outline = palette.divider
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            secondary = palette.accent,
            onSecondary = palette.onAccent,
            background = palette.bgBase,
            onBackground = palette.textPrimary,
            surface = palette.bgElevated,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.bgCard,
            onSurfaceVariant = palette.textSecondary,
            error = palette.danger,
            onError = Color.White,
            outline = palette.divider
        )
    }

    CompositionLocalProvider(LocalCloudBeatColors provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = CloudBeatTypography,
            content = content
        )
    }
}
