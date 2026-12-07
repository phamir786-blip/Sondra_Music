package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.example.data.model.AccentPalette
import com.example.data.model.ThemeMode

@Composable
fun SondraTheme(
    themeMode: ThemeMode = ThemeMode.OBSIDIAN_DARK,
    accentPalette: AccentPalette = AccentPalette.AMBER_GOLD,
    content: @Composable () -> Unit,
) {
    val (primary, secondary, tertiary) = when (accentPalette) {
        AccentPalette.AMBER_GOLD -> Triple(AmberPrimary, AmberSecondary, AmberTertiary)
        AccentPalette.ACOUSTIC_CYAN -> Triple(CyanPrimary, CyanSecondary, CyanTertiary)
        AccentPalette.STUDIO_CRIMSON -> Triple(CrimsonPrimary, CrimsonSecondary, CrimsonTertiary)
        AccentPalette.VIOLET_PRO -> Triple(VioletPrimary, VioletSecondary, VioletTertiary)
        AccentPalette.EMERALD -> Triple(EmeraldPrimary, EmeraldSecondary, EmeraldTertiary)
    }

    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()

    val colorScheme = when (themeMode) {
        ThemeMode.MATERIAL_YOU -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (systemDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            } else {
                obsidianScheme(primary, secondary, tertiary)
            }
        }
        ThemeMode.AMOLED_BLACK -> darkColorScheme(
            primary = primary,
            onPrimary = Color(0xFF0A0C11),
            primaryContainer = primary.copy(alpha = 0.16f),
            onPrimaryContainer = primary,
            secondary = secondary,
            onSecondary = Color(0xFF0A0C11),
            secondaryContainer = secondary.copy(alpha = 0.14f),
            onSecondaryContainer = secondary,
            tertiary = tertiary,
            background = AmoledBg,
            onBackground = ObsidianTextPrimary,
            surface = AmoledSurface,
            onSurface = ObsidianTextPrimary,
            surfaceVariant = AmoledSurfaceHigh,
            onSurfaceVariant = ObsidianTextSecondary,
            outline = ObsidianOutline,
            outlineVariant = ObsidianOutline.copy(alpha = 0.35f),
        )
        ThemeMode.MIDNIGHT_SLATE -> darkColorScheme(
            primary = primary,
            onPrimary = Color(0xFF0A0C11),
            primaryContainer = primary.copy(alpha = 0.18f),
            onPrimaryContainer = primary,
            secondary = secondary,
            onSecondary = Color(0xFF0A0C11),
            secondaryContainer = secondary.copy(alpha = 0.16f),
            onSecondaryContainer = secondary,
            tertiary = tertiary,
            background = SlateBg,
            onBackground = ObsidianTextPrimary,
            surface = SlateSurface,
            onSurface = ObsidianTextPrimary,
            surfaceVariant = SlateSurfaceHigh,
            onSurfaceVariant = ObsidianTextSecondary,
            outline = ObsidianOutline,
            outlineVariant = ObsidianOutline.copy(alpha = 0.4f),
        )
        ThemeMode.STUDIO_LIGHT -> lightColorScheme(
            primary = primary,
            onPrimary = Color.White,
            primaryContainer = primary.copy(alpha = 0.15f),
            onPrimaryContainer = Color(0xFF1D1B16),
            secondary = Color(0xFF00897B),
            onSecondary = Color.White,
            secondaryContainer = Color(0xFF00897B).copy(alpha = 0.14f),
            onSecondaryContainer = Color(0xFF004D40),
            tertiary = tertiary,
            background = StudioLightBg,
            onBackground = StudioLightTextPrimary,
            surface = StudioLightSurface,
            onSurface = StudioLightTextPrimary,
            surfaceVariant = StudioLightSurfaceHigh,
            onSurfaceVariant = StudioLightTextSecondary,
            outline = StudioLightOutline,
            outlineVariant = StudioLightOutline.copy(alpha = 0.5f),
        )
        ThemeMode.OBSIDIAN_DARK -> obsidianScheme(primary, secondary, tertiary)
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = SondraTypography,
        content = content,
    )
}

private fun obsidianScheme(primary: Color, secondary: Color, tertiary: Color) = darkColorScheme(
    primary = primary,
    onPrimary = Color(0xFF0A0C11),
    primaryContainer = primary.copy(alpha = 0.16f),
    onPrimaryContainer = primary,
    secondary = secondary,
    onSecondary = Color(0xFF0A0C11),
    secondaryContainer = secondary.copy(alpha = 0.14f),
    onSecondaryContainer = secondary,
    tertiary = tertiary,
    background = ObsidianBg,
    onBackground = ObsidianTextPrimary,
    surface = ObsidianSurface,
    onSurface = ObsidianTextPrimary,
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = ObsidianTextSecondary,
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutline.copy(alpha = 0.35f),
)
