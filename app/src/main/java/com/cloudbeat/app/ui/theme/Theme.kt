package com.cloudbeat.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val CloudBeatDarkScheme = darkColorScheme(
    primary = BrandGreen,
    onPrimary = BgBlack,
    secondary = BrandGreenBright,
    onSecondary = BgBlack,
    background = BgBase,
    onBackground = TextPrimary,
    surface = BgElevated,
    onSurface = TextPrimary,
    surfaceVariant = BgCard,
    onSurfaceVariant = TextSecondary,
    error = DangerRed,
    onError = TextPrimary,
    outline = DividerSubtle
)

@Composable
fun CloudBeatTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = CloudBeatDarkScheme,
        typography = CloudBeatTypography,
        content = content
    )
}
