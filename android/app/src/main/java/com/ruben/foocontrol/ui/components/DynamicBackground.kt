package com.ruben.foocontrol.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.ruben.foocontrol.ui.theme.BgDark
import com.ruben.foocontrol.ui.theme.BgGradientStart

@Composable
fun DynamicBackground(
    dominantColor: Color? = null,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val targetColor = dominantColor ?: BgGradientStart
    val animatedColor by animateColorAsState(
        targetValue = targetColor,
        animationSpec = tween(durationMillis = 1200),
        label = "BgColorAnimation"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(BgDark)
    ) {
        // Radial ambient glow overlay derived from artwork dominant color
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            animatedColor.copy(alpha = 0.25f),
                            BgDark.copy(alpha = 0.85f),
                            BgDark
                        )
                    )
                )
        )

        content()
    }
}
