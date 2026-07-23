package com.ruben.foocontrol.ui.components

import androidx.compose.animation.Crossfade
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
    crossfadeDurationMs: Int = 800,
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

    // State holding the currently active, FULLY LOADED artwork URL
    var activeLoadedUrl by remember { mutableStateOf<String?>(artworkUrl) }

    // Preload new artworkUrl in background before switching activeLoadedUrl
    LaunchedEffect(artworkUrl) {
        if (artworkUrl.isNullOrBlank()) {
            activeLoadedUrl = null
        } else {
            try {
                val request = ImageRequest.Builder(context)
                    .data(artworkUrl)
                    .allowHardware(false)
                    .build()
                val result = context.imageLoader.execute(request)
                val loadedDrawable = result.drawable
                if (loadedDrawable != null) {
                    // Only update activeLoadedUrl ONCE the new image is successfully downloaded & ready!
                    activeLoadedUrl = artworkUrl
                    onSuccess?.invoke(loadedDrawable)
                }
            } catch (e: Exception) {
                // Network error fallback
            }
        }
    }

    Crossfade(
        targetState = activeLoadedUrl,
        animationSpec = tween(durationMillis = crossfadeDurationMs),
        label = "LoadedArtworkCrossfade",
        modifier = modifier
    ) { currentLoadedUrl ->
        if (currentLoadedUrl.isNullOrBlank()) {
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
        } else {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(currentLoadedUrl)
                    .allowHardware(false)
                    .build(),
                contentDescription = contentDescription,
                contentScale = contentScale,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
