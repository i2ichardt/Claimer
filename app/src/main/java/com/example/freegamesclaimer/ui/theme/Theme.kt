package com.example.freegamesclaimer.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Ink = Color(0xFF0B0F1A)
private val Card = Color(0xFF141B2D)
private val Violet = Color(0xFF7C3AED)
private val Fuchsia = Color(0xFFD946EF)
private val Cyan = Color(0xFF22D3EE)

private val DarkColorScheme = darkColorScheme(
    primary = Violet,
    secondary = Fuchsia,
    tertiary = Cyan,
    background = Ink,
    surface = Card,
    onBackground = Color.White,
    onSurface = Color.White
)

@Composable
fun FreeGamesClaimerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColorScheme,
        content = content
    )
}
