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
        accent = BrandCrimson,
        onAccent = Color.White,
        bgBase = Color(0xFF000000),
        bgChrome = Color(0xFF141416),
        bgElevated = Color(0xFF1C1C1E),
        bgCard = Color(0xFF2C2C2E),
        textPrimary = Color(0xFFFFFFFF),
        textSecondary = Color(0xFF98989D),
        divider = Color(0xFF2C2C2E),
        danger = Color(0xFFFF453A)
    )
}

@Composable
fun CloudBeatTheme(
    themeMode: AppThemeMode = AppThemeMode.DARK,
    accentPreset: AccentPreset = AccentPreset.CRIMSON,
    content: @Composable () -> Unit
) {
    val accent = Color(accentPreset.colorHex)
    val onAccent = when (accentPreset) {
        AccentPreset.AMBER, AccentPreset.TEAL -> Color(0xFF0A0A0A)
        else -> Color.White
    }

    val palette = when (themeMode) {
        AppThemeMode.DARK -> CloudBeatColors(
            isDark = true,
            accent = accent,
            onAccent = onAccent,
            bgBase = Color(0xFF000000),
            bgChrome = Color(0xFF141416),
            bgElevated = Color(0xFF1C1C1E),
            bgCard = Color(0xFF2C2C2E),
            textPrimary = Color(0xFFFFFFFF),
            textSecondary = Color(0xFF98989D),
            divider = Color(0xFF2C2C2E),
            danger = Color(0xFFFF453A)
        )
        AppThemeMode.AMOLED -> CloudBeatColors(
            isDark = true,
            accent = accent,
            onAccent = onAccent,
            bgBase = Color(0xFF000000),
            bgChrome = Color(0xFF08080A),
            bgElevated = Color(0xFF121214),
            bgCard = Color(0xFF1E1E21),
            textPrimary = Color(0xFFFFFFFF),
            textSecondary = Color(0xFF98989D),
            divider = Color(0xFF1F1F23),
            danger = Color(0xFFFF453A)
        )
        AppThemeMode.LIGHT -> CloudBeatColors(
            isDark = false,
            accent = accent,
            onAccent = onAccent,
            bgBase = Color(0xFFFFFFFF),
            bgChrome = Color(0xFFF9F9FB),
            bgElevated = Color(0xFFF2F2F7),
            bgCard = Color(0xFFE5E5EA),
            textPrimary = Color(0xFF000000),
            textSecondary = Color(0xFF6C6C70),
            divider = Color(0xFFE5E5EA),
            danger = Color(0xFFFF3B30)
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
