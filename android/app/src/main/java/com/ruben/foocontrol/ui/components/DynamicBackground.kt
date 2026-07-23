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
import androidx.compose.ui.tooling.preview.Preview
import com.ruben.foocontrol.ui.theme.AccentBlue
import com.ruben.foocontrol.ui.theme.BgDark
import com.ruben.foocontrol.ui.theme.BgGradientStart
import com.ruben.foocontrol.ui.theme.FooControlTheme

@Composable
fun DynamicBackground(
    dominantColor: Color? = null,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val targetColor = dominantColor ?: BgGradientStart
    val animatedColor by animateColorAsState(
        targetValue = targetColor,
        animationSpec = tween(durationMillis = 800),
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
                            animatedColor.copy(alpha = 0.5f),
                            BgDark.copy(alpha = 0.85f)
                        )
                    )
                )
        )

        content()
    }
}

@Preview(name = "Dynamic Background Preview", showBackground = true)
@Composable
fun DynamicBackgroundPreview() {
    FooControlTheme {
        DynamicBackground(dominantColor = AccentBlue) {
            Box(modifier = Modifier.fillMaxSize())
        }
    }
}
