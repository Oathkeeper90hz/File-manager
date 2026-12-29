package com.raju.filemanager.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.raju.filemanager.data.prefs.AppThemeMode

data class FmExtendedColors(
    val topBarBg: Color,
    val topBarContent: Color,
    val breadcrumbBg: Color,
    val dividerColor: Color,
    val folderClassicGold: Color,
    val analyzerDirectBlue: Color,
    val analyzerSubGreen: Color,
    val pinTeal: Color,
    val vaultAccent: Color,
    val subtitleText: Color,
    val isDark: Boolean
)

val LocalFmColors = staticCompositionLocalOf {
    FmExtendedColors(
        topBarBg = Color(0xFF1E1E1E),
        topBarContent = Color.White,
        breadcrumbBg = Color(0xFFF5F5F5),
        dividerColor = Color(0xFFE6E6E6),
        folderClassicGold = Color(0xFFE0A025),
        analyzerDirectBlue = Color(0xFF90CAF9),
        analyzerSubGreen = Color(0xFFA5D6A7),
        pinTeal = Color(0xFF009688),
        vaultAccent = Color(0xFF00BFA5),
        subtitleText = Color(0xFF6B7280),
        isDark = false
    )
}

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF1976D2),
    onPrimary = Color.White,
    secondary = Color(0xFF009688),
    background = Color(0xFFFFFFFF),
    surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFF3F4F6),
    onBackground = Color(0xFF111827),
    onSurface = Color(0xFF111827),
    onSurfaceVariant = Color(0xFF4B5563)
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF4FC3F7),
    onPrimary = Color(0xFF001F2A),
    secondary = Color(0xFF26A69A),
    background = Color(0xFF121212),
    surface = Color(0xFF1A1A1A),
    surfaceVariant = Color(0xFF252525),
    onBackground = Color(0xFFF3F4F6),
    onSurface = Color(0xFFF3F4F6),
    onSurfaceVariant = Color(0xFF9CA3AF)
)

private val AmoledColorScheme = darkColorScheme(
    primary = Color(0xFF4FC3F7),
    onPrimary = Color(0xFF001F2A),
    secondary = Color(0xFF26A69A),
    background = Color(0xFF000000),
    surface = Color(0xFF080808),
    surfaceVariant = Color(0xFF141414),
    onBackground = Color(0xFFFFFFFF),
    onSurface = Color(0xFFFFFFFF),
    onSurfaceVariant = Color(0xFF9CA3AF)
)

@Composable
fun FileManagerTheme(
    themeMode: AppThemeMode,
    content: @Composable () -> Unit
) {
    val sysDark = isSystemInDarkTheme()
    val effective = when (themeMode) {
        AppThemeMode.SYSTEM -> if (sysDark) AppThemeMode.DARK else AppThemeMode.LIGHT
        else -> themeMode
    }

    val colorScheme = when (effective) {
        AppThemeMode.LIGHT -> LightColorScheme
        AppThemeMode.DARK -> DarkColorScheme
        AppThemeMode.AMOLED -> AmoledColorScheme
        AppThemeMode.SYSTEM -> LightColorScheme
    }

    val ext = when (effective) {
        AppThemeMode.LIGHT -> FmExtendedColors(
            topBarBg = Color(0xFF1E1E1E),
            topBarContent = Color.White,
            breadcrumbBg = Color(0xFFF6F6F6),
            dividerColor = Color(0xFFE5E7EB),
            folderClassicGold = Color(0xFFD99824),
            analyzerDirectBlue = Color(0x6642A5F5),
            analyzerSubGreen = Color(0x664CAF50),
            pinTeal = Color(0xFF009688),
            vaultAccent = Color(0xFF00897B),
            subtitleText = Color(0xFF6B7280),
            isDark = false
        )
        AppThemeMode.DARK -> FmExtendedColors(
            topBarBg = Color(0xFF1E1E1E),
            topBarContent = Color.White,
            breadcrumbBg = Color(0xFF181818),
            dividerColor = Color(0xFF2A2A2A),
            folderClassicGold = Color(0xFFE5A93B),
            analyzerDirectBlue = Color(0x5529B6F6),
            analyzerSubGreen = Color(0x5566BB6A),
            pinTeal = Color(0xFF26A69A),
            vaultAccent = Color(0xFF26A69A),
            subtitleText = Color(0xFF9CA3AF),
            isDark = true
        )
        AppThemeMode.AMOLED -> FmExtendedColors(
            topBarBg = Color(0xFF0A0A0A),
            topBarContent = Color.White,
            breadcrumbBg = Color(0xFF080808),
            dividerColor = Color(0xFF1E1E1E),
            folderClassicGold = Color(0xFFE5A93B),
            analyzerDirectBlue = Color(0x5529B6F6),
            analyzerSubGreen = Color(0x5566BB6A),
            pinTeal = Color(0xFF26A69A),
            vaultAccent = Color(0xFF26A69A),
            subtitleText = Color(0xFF9CA3AF),
            isDark = true
        )
        AppThemeMode.SYSTEM -> FmExtendedColors(
            topBarBg = Color(0xFF1E1E1E),
            topBarContent = Color.White,
            breadcrumbBg = Color(0xFFF6F6F6),
            dividerColor = Color(0xFFE5E7EB),
            folderClassicGold = Color(0xFFD99824),
            analyzerDirectBlue = Color(0x6642A5F5),
            analyzerSubGreen = Color(0x664CAF50),
            pinTeal = Color(0xFF009688),
            vaultAccent = Color(0xFF00897B),
            subtitleText = Color(0xFF6B7280),
            isDark = false
        )
    }

    CompositionLocalProvider(LocalFmColors provides ext) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content
        )
    }
}
