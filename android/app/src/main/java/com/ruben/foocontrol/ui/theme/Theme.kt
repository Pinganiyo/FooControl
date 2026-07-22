package com.ruben.foocontrol.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color

private val DarkColorScheme = darkColorScheme(
    primary = AccentBlue,
    onPrimary = Color.White,
    secondary = TextSecondary,
    background = BgDark,
    surface = BgGradientStart,
    onBackground = TextPrimary,
    onSurface = TextPrimary
)

@Composable
fun FooControlTheme(
    darkTheme: Boolean = true, // Always default to dark theme matching web app
    dominantColor: Color? = null,
    content: @Composable () -> Unit
) {
    val targetPrimary = dominantColor ?: AccentBlue
    val animatedPrimary by animateColorAsState(
        targetValue = targetPrimary,
        animationSpec = tween(durationMillis = 800),
        label = "PrimaryColorAnimation"
    )

    val colorScheme = remember(animatedPrimary) {
        DarkColorScheme.copy(primary = animatedPrimary)
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}
