package com.example.techcorpapp.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val TechCorpColorScheme = lightColorScheme(
    primary = Color(0xFF7C3AED),
    secondary = Color(0xFF9333EA),
    tertiary = Color(0xFF0EA5E9),
    background = Color(0xFFF4F2FA),
    surface = Color(0xFFFFFFFF),
    onPrimary = Color.White,
    onSecondary = Color.White,
    onTertiary = Color.White,
    onBackground = Color(0xFF0F172A),
    onSurface = Color(0xFF0F172A)
)

@Composable
fun TechCorpAppTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = TechCorpColorScheme,
        typography = Typography,
        content = content
    )
}