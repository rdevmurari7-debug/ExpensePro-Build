package com.rahuldevmurari.expensepro.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF3B82F6),
    onPrimary = Color.White,
    secondary = Color(0xFF10B981),
    onSecondary = Color.White,
    tertiary = Color(0xFFA855F7),
    background = Color(0xFF090A0E),
    onBackground = Color(0xFFF9FAFB),
    surface = Color(0xFF14161F),
    onSurface = Color(0xFFF9FAFB),
    surfaceVariant = Color(0xFF1E212D),
    onSurfaceVariant = Color(0xFF94A3B8),
    outline = Color(0xFF282C3D),
    outlineVariant = Color(0xFF1E2230)
)

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF2563EB),
    onPrimary = Color.White,
    secondary = Color(0xFF059669),
    onSecondary = Color.White,
    tertiary = Color(0xFF9333EA),
    background = Color(0xFFF8FAFC),
    onBackground = Color(0xFF0F172A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFF1F5F9),
    onSurfaceVariant = Color(0xFF475569),
    outline = Color(0xFFE2E8F0),
    outlineVariant = Color(0xFFCBD5E1)
)

object AppColors {
    val isDark: Boolean
        @Composable get() = MaterialTheme.colorScheme.background.red < 0.2f

    val background: Color
        @Composable get() = MaterialTheme.colorScheme.background

    val cardBackground: Color
        @Composable get() = MaterialTheme.colorScheme.surface

    val cardBorder: Color
        @Composable get() = MaterialTheme.colorScheme.outline

    val textPrimary: Color
        @Composable get() = MaterialTheme.colorScheme.onSurface

    val textSecondary: Color
        @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant

    val textMuted: Color
        @Composable get() = if (isDark) Color(0xFF94A3B8) else Color(0xFF64748B)

    val chipBackground: Color
        @Composable get() = MaterialTheme.colorScheme.surfaceVariant

    val divider: Color
        @Composable get() = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)

    val iconTint: Color
        @Composable get() = if (isDark) Color(0xFF94A3B8) else Color(0xFF64748B)
}

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
