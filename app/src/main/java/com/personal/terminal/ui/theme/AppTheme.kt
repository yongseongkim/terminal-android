package com.personal.terminal.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkPalette = darkColorScheme(
    primary = Color(0xFF89B4FA),
    onPrimary = Color(0xFF11111B),
    primaryContainer = Color(0xFF2A3656),
    onPrimaryContainer = Color(0xFFD6E4FF),
    secondary = Color(0xFFA6E3A1),
    onSecondary = Color(0xFF11111B),
    secondaryContainer = Color(0xFF213626),
    onSecondaryContainer = Color(0xFFCFF7CB),
    tertiary = Color(0xFFF9E2AF),
    onTertiary = Color(0xFF11111B),
    error = Color(0xFFF38BA8),
    onError = Color(0xFF11111B),
    errorContainer = Color(0xFF45202B),
    onErrorContainer = Color(0xFFFFD9E2),
    background = Color(0xFF11111B),
    onBackground = Color(0xFFCDD6F4),
    surface = Color(0xFF181825),
    onSurface = Color(0xFFCDD6F4),
    surfaceVariant = Color(0xFF24273A),
    onSurfaceVariant = Color(0xFFA6ADC8),
    outline = Color(0xFF45475A),
    outlineVariant = Color(0xFF313244),
)

@Composable
fun TerminalAppTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkPalette,
        content = content,
    )
}
