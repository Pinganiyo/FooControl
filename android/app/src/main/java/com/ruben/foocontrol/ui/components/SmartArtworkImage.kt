package com.ruben.foocontrol.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import com.ruben.foocontrol.ui.theme.BgDark

@Composable
fun SmartArtworkImage(
    artworkUrl: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    crossfadeDurationMs: Int = 500,
    onSuccess: ((android.graphics.drawable.Drawable) -> Unit)? = null
) {
    val isPreview = LocalInspectionMode.current
    val context = LocalContext.current

    if (isPreview) {
        // High-quality placeholder for Android Studio Previews
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color(0xFF2E1065),
                            Color(0xFF1E3A8A),
                            BgDark
                        )
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Album,
                contentDescription = contentDescription,
                tint = Color(0xB3FFFFFF),
                modifier = Modifier.fillMaxSize(0.45f)
            )
        }
        return
    }

    // Stacked transition state: previous cover (bottom layer) stays 100% solid while incoming cover (top layer) animates on top
    var previousUrl by remember { mutableStateOf<String?>(artworkUrl) }
    var incomingUrl by remember { mutableStateOf<String?>(artworkUrl) }

    val animProgress = remember { Animatable(1f) }

    LaunchedEffect(artworkUrl) {
        if (artworkUrl == incomingUrl && previousUrl == artworkUrl) return@LaunchedEffect
        if (artworkUrl.isNullOrBlank()) {
            previousUrl = null
            incomingUrl = null
            animProgress.snapTo(1f)
            return@LaunchedEffect
        }

        try {
            // Preload incoming cover image in background before animating
            val request = ImageRequest.Builder(context)
                .data(artworkUrl)
                .allowHardware(false)
                .build()
            val result = context.imageLoader.execute(request)
            val loadedDrawable = result.drawable

            if (loadedDrawable != null) {
                onSuccess?.invoke(loadedDrawable)

                // Set old image as previousUrl (bottom layer stays 100% solid)
                previousUrl = incomingUrl
                incomingUrl = artworkUrl
                animProgress.snapTo(0f)

                // Animate incoming cover on top from 0% -> 100% opacity
                animProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = crossfadeDurationMs)
                )

                // Now that new cover is 100% on top, update previousUrl
                previousUrl = artworkUrl
            } else {
                // If drawable is null, reset previousUrl so old song cover doesn't get stuck
                previousUrl = null
                incomingUrl = artworkUrl
                animProgress.snapTo(1f)
            }
        } catch (e: Exception) {
            previousUrl = null
            incomingUrl = artworkUrl
            animProgress.snapTo(1f)
        }
    }

    Box(modifier = modifier) {
        // Bottom Layer: Previous cover (solid 100% opacity underneath)
        if (!previousUrl.isNullOrBlank()) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(previousUrl)
                    .allowHardware(false)
                    .build(),
                contentDescription = contentDescription,
                contentScale = contentScale,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color(0xFF2E1065),
                                Color(0xFF1E3A8A),
                                BgDark
                            )
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Album,
                    contentDescription = contentDescription,
                    tint = Color(0xB3FFFFFF),
                    modifier = Modifier.fillMaxSize(0.45f)
                )
            }
        }

        // Top Layer: Incoming new cover (animates 0% -> 100% ON TOP of previous cover)
        if (!incomingUrl.isNullOrBlank() && incomingUrl != previousUrl) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(incomingUrl)
                    .allowHardware(false)
                    .build(),
                contentDescription = contentDescription,
                contentScale = contentScale,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = animProgress.value }
            )
        }
    }
}
