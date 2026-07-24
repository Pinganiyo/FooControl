package com.ruben.foocontrol.ui.screens

import android.graphics.Bitmap
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import android.view.TextureView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.palette.graphics.Palette
import coil.compose.AsyncImage
import kotlinx.coroutines.*
import coil.request.ImageRequest
import com.ruben.foocontrol.ui.theme.*
import com.ruben.foocontrol.ui.viewmodel.PlayerViewModel
import com.ruben.foocontrol.ui.viewmodel.ScreenState

@Composable
fun PlayerScreen(
    viewModel: PlayerViewModel,
    onNavigate: (ScreenState) -> Unit,
    modifier: Modifier = Modifier
) {
    val playerState by viewModel.playerState.collectAsState()
    val isConnected by viewModel.isConnected.collectAsState()
    val serverUrl by viewModel.serverUrl.collectAsState()
    val isOffline by viewModel.isOffline.collectAsState()
    val currentTime by viewModel.currentTime.collectAsState()
    val upcomingTrack by viewModel.upcomingTrack.collectAsState()
    val canvasUrl by viewModel.canvasUrl.collectAsState()

    val activeItem = playerState.activeItem
    val isPlaying = playerState.playbackState == "playing"
    val duration = activeItem.duration
    val isShuffle = playerState.playbackMode >= 3

    if (!isConnected && activeItem.title.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(BgDark),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary, strokeWidth = 3.dp)
                Spacer(modifier = Modifier.height(16.dp))
                Text("Connecting...", fontSize = 14.sp, color = TextSecondary)
            }
        }
        return
    }

    val artworkUrl = remember(activeItem, serverUrl) {
        if (activeItem.title.isNotEmpty() && activeItem.title != "Unknown Title" && !isOffline) {
            if (activeItem.playlistId.isNotEmpty() && activeItem.index >= 0) {
                "$serverUrl/api/artwork/${activeItem.playlistId}/${activeItem.index}?maxWidth=1040&maxHeight=1040"
            } else {
                "$serverUrl/api/artwork/current?maxWidth=1040&maxHeight=1040&t=${activeItem.index}_${activeItem.title.hashCode()}"
            }
        } else null
    }

    PlayerScreenContent(
        title = if (activeItem.title.isNotEmpty()) activeItem.title else "No track playing",
        artist = if (activeItem.artist.isNotEmpty()) activeItem.artist else "-",
        album = activeItem.album,
        artworkUrl = artworkUrl,
        canvasUrl = canvasUrl,
        isPlaying = isPlaying,
        currentTime = currentTime,
        duration = duration,
        upcomingTrackTitle = upcomingTrack?.title,
        isShuffle = isShuffle,
        onSeek = { seconds -> viewModel.seekTo(seconds) },
        onTogglePlayPause = { viewModel.togglePlayPause() },
        onPlayNext = { viewModel.playNext() },
        onPlayPrevious = { viewModel.playPrevious() },
        onNavigate = onNavigate,
        onPaletteExtracted = { palette -> viewModel.extractAndSetDominantColor(palette) },
        modifier = modifier
    )
}

@Composable
fun PlayerScreenContent(
    title: String,
    artist: String,
    album: String = "",
    artworkUrl: String? = null,
    canvasUrl: String? = null,
    isPlaying: Boolean = false,
    currentTime: Double = 0.0,
    duration: Double = 0.0,
    upcomingTrackTitle: String? = null,
    isShuffle: Boolean = false,
    onSeek: (Double) -> Unit = {},
    onTogglePlayPause: () -> Unit = {},
    onPlayNext: () -> Unit = {},
    onPlayPrevious: () -> Unit = {},
    onNavigate: (ScreenState) -> Unit = {},
    onPaletteExtracted: (Palette) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scale by animateFloatAsState(
        targetValue = if (isPlaying) 1.0f else 0.92f,
        animationSpec = tween(durationMillis = 400),
        label = "AlbumArtScale"
    )

    val scope = rememberCoroutineScope()
    var reverseJobHolder by remember { mutableStateOf<Job?>(null) }
    var captureJobHolder by remember { mutableStateOf<Job?>(null) }
    var textureViewRef by remember { mutableStateOf<TextureView?>(null) }
    val capturedFrames = remember(canvasUrl) { mutableListOf<Bitmap>() }
    var currentReverseBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isReversing by remember { mutableStateOf(false) }

    val reverseAlpha by animateFloatAsState(
        targetValue = if (isReversing && currentReverseBitmap != null) 0.65f else 0f,
        animationSpec = tween(durationMillis = 150),
        label = "ReverseOverlayAlpha"
    )

    // ExoPlayer for Spotify Canvas looping video (Ping-Pong / Boomerang playback: forward -> reverse -> forward -> reverse...)
    val exoPlayer = remember(canvasUrl) {
        if (canvasUrl != null) {
            reverseJobHolder?.cancel()
            reverseJobHolder = null
            captureJobHolder?.cancel()
            captureJobHolder = null
            capturedFrames.clear()
            currentReverseBitmap = null
            isReversing = false

            ExoPlayer.Builder(context).build().apply {
                setMediaItem(MediaItem.fromUri(canvasUrl))
                repeatMode = Player.REPEAT_MODE_OFF
                volume = 0f
                addListener(object : Player.Listener {
                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (playbackState == Player.STATE_ENDED) {
                            this@apply.pause()
                            captureJobHolder?.cancel()
                            captureJobHolder = null

                            reverseJobHolder?.cancel()
                            reverseJobHolder = scope.launch(Dispatchers.Main) {
                                val framesCount = capturedFrames.size
                                if (framesCount > 0) {
                                    isReversing = true
                                    val stepDelay = 33L // ~30 FPS matching video speed
                                    for (i in (framesCount - 1) downTo 0) {
                                        if (!isActive) break
                                        currentReverseBitmap = capturedFrames[i]
                                        delay(stepDelay)
                                    }
                                }
                                if (isActive) {
                                    // Start playing forward under overlay before fading out
                                    this@apply.seekTo(0L)
                                    this@apply.play()
                                    delay(100L) // Wait for first forward frame to render
                                    isReversing = false
                                    delay(150L) // Wait for smooth alpha fade-out
                                    capturedFrames.clear()
                                    currentReverseBitmap = null
                                }
                            }
                        }
                    }
                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        if (isPlaying && !isReversing) {
                            captureJobHolder?.cancel()
                            captureJobHolder = scope.launch(Dispatchers.Main) {
                                while (isActive && this@apply.isPlaying) {
                                    delay(33L) // Capture at ~30 FPS matching video
                                    textureViewRef?.let { tv ->
                                        if (tv.isAvailable && tv.width > 0 && tv.height > 0) {
                                            try {
                                                val bmp = tv.getBitmap()
                                                if (bmp != null) {
                                                    capturedFrames.add(bmp)
                                                }
                                            } catch (e: Exception) {
                                                // Ignore frame capture error
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                        android.util.Log.e("FooControlCanvas", "ExoPlayer playback error for '$canvasUrl': ${error.message}", error)
                    }
                })
                prepare()
                playWhenReady = true
            }
        } else null
    }
    DisposableEffect(exoPlayer) {
        onDispose {
            captureJobHolder?.cancel()
            reverseJobHolder?.cancel()
            capturedFrames.clear()
            exoPlayer?.release()
        }
    }

    val hasCanvas = !canvasUrl.isNullOrBlank() && exoPlayer != null

    val containerPaddingHorizontal by animateDpAsState(
        targetValue = if (hasCanvas) 16.dp else 24.dp,
        animationSpec = tween(500),
        label = "ContainerPaddingHorizontal"
    )
    val containerPaddingVertical by animateDpAsState(
        targetValue = if (hasCanvas) 12.dp else 16.dp,
        animationSpec = tween(500),
        label = "ContainerPaddingVertical"
    )
    val artworkScale by animateFloatAsState(
        targetValue = if (hasCanvas) 0.3f else scale,
        animationSpec = tween(400),
        label = "ArtworkScale"
    )

    Box(modifier = modifier.fillMaxSize()) {

        // Spotify Canvas looping video layer (full screen background with smooth fade transitions)
        AnimatedVisibility(
            visible = hasCanvas,
            enter = fadeIn(animationSpec = tween(500)),
            exit = fadeOut(animationSpec = tween(300))
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (exoPlayer != null) {
                    AndroidView(
                        factory = { ctx ->
                            TextureView(ctx).apply {
                                layoutParams = FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                textureViewRef = this
                                exoPlayer.setVideoTextureView(this)
                            }
                        },
                        update = { tv ->
                            textureViewRef = tv
                            exoPlayer.setVideoTextureView(tv)
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = 0.65f }
                    )

                    // Hardware-accelerated reverse playback bitmap overlay (zero recomposition flicker, smooth crossfade)
                    if (reverseAlpha > 0f) {
                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { alpha = reverseAlpha }
                        ) {
                            currentReverseBitmap?.let { bmp ->
                                if (!bmp.isRecycled) {
                                    drawIntoCanvas { canvas ->
                                        canvas.nativeCanvas.drawBitmap(
                                            bmp,
                                            null,
                                            android.graphics.RectF(0f, 0f, size.width, size.height),
                                            null
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                // Dark gradient overlay for optimal readability of white text & icons over moving video
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.35f),
                                    Color.Black.copy(alpha = 0.50f),
                                    Color.Black.copy(alpha = 0.65f)
                                )
                            )
                        )
                )
            }
        }

        // Player controls column
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = containerPaddingHorizontal, vertical = containerPaddingVertical),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = if (hasCanvas) Arrangement.Bottom else Arrangement.SpaceBetween
        ) {
            // Player Header
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = if (hasCanvas) 4.dp else 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "NOW PLAYING",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextSecondary,
                    letterSpacing = 2.sp
                )
            }

            // Album Art Container (Smoothly animates/shrinks when Canvas is active)
            AnimatedVisibility(
                visible = !hasCanvas,
                enter = fadeIn(animationSpec = tween(500)),
                exit = fadeOut(animationSpec = tween(300))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(0.48f)
                        .aspectRatio(1.0f)
                        .scale(artworkScale)
                        .clip(RoundedCornerShape(28.dp))
                        .background(GlassCard)
                        .clickable {
                            if (album.isNotEmpty()) {
                                onNavigate(ScreenState.AlbumDetail(album, artist))
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    com.ruben.foocontrol.ui.components.SmartArtworkImage(
                        artworkUrl = artworkUrl,
                        contentDescription = "Album Artwork",
                        contentScale = ContentScale.Crop,
                        crossfadeDurationMs = 800,
                        onSuccess = { drawable ->
                            if (drawable is android.graphics.drawable.BitmapDrawable) {
                                Palette.from(drawable.bitmap).generate { palette ->
                                    if (palette != null) onPaletteExtracted(palette)
                                }
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            // Track Info (With mini artwork thumbnail when Canvas is active)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (hasCanvas) Arrangement.Start else Arrangement.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = if (hasCanvas) 6.dp else 12.dp)
            ) {
                if (hasCanvas) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(GlassCard)
                            .clickable {
                                if (album.isNotEmpty()) {
                                    onNavigate(ScreenState.AlbumDetail(album, artist))
                                }
                            }
                    ) {
                        com.ruben.foocontrol.ui.components.SmartArtworkImage(
                            artworkUrl = artworkUrl,
                            contentDescription = "Mini Album Artwork",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                }

                Column(
                    horizontalAlignment = if (hasCanvas) Alignment.Start else Alignment.CenterHorizontally,
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Text(
                        text = title,
                        fontSize = if (hasCanvas) 18.sp else 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = if (hasCanvas) TextAlign.Start else TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = artist,
                        fontSize = if (hasCanvas) 14.sp else 15.sp,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = if (hasCanvas) TextAlign.Start else TextAlign.Center,
                        modifier = Modifier.pointerInput(artist) {
                            detectTapGestures(
                                onLongPress = {
                                    if (artist.isNotEmpty() && artist != "-") {
                                        onNavigate(ScreenState.ArtistDetail(artist))
                                    }
                                },
                                onTap = {
                                    if (artist.isNotEmpty() && artist != "-") {
                                        onNavigate(ScreenState.ArtistDetail(artist))
                                    }
                                }
                            )
                        }
                    )
                }
            }

            // Progress Time Bar (Customizable and Previewable)
            CustomPlayerTimeBar(
                currentTime = currentTime,
                duration = duration,
                onSeek = onSeek,
                primaryColor = MaterialTheme.colorScheme.primary
            )

            if (hasCanvas) {
                Spacer(modifier = Modifier.height(6.dp))
            }

            // Controls
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (hasCanvas) 16.dp else 24.dp, vertical = if (hasCanvas) 4.dp else 0.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
            IconButton(
                onClick = onPlayPrevious,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(Icons.Filled.SkipPrevious, contentDescription = "Previous", tint = TextPrimary, modifier = Modifier.size(32.dp))
            }

            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .clickable { onTogglePlayPause() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    tint = Color.White,
                    modifier = Modifier.size(36.dp)
                )
            }

            IconButton(
                onClick = onPlayNext,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(Icons.Filled.SkipNext, contentDescription = "Next", tint = TextPrimary, modifier = Modifier.size(32.dp))
            }
        }

        // Player Bottom Layout (Up Next Banner)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            if (upcomingTrackTitle != null || isShuffle) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(GlassCard)
                        .clickable { onNavigate(ScreenState.Queue) }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "UP NEXT  ",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextSecondary
                    )
                    Text(
                        text = upcomingTrackTitle ?: "Random track",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary
                    )
                }
                }
            }
        }
    } // end outer Box
}

/**
 * Customizable Player Time Bar component for live playback progress and scrubbing.
 * You can customize trackHeight, thumbSize, colors, and styling directly in Android Studio.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomPlayerTimeBar(
    currentTime: Double,
    duration: Double,
    onSeek: (Double) -> Unit,
    modifier: Modifier = Modifier,
    primaryColor: Color = MaterialTheme.colorScheme.primary,
    trackBgColor: Color = ProgressBg,
    trackHeight: Dp = 6.dp,
    thumbSize: Dp = 16.dp,
    showTooltipOnScrub: Boolean = true
) {
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubProgress by remember { mutableFloatStateOf(0f) }

    val actualProgress = if (duration > 0) (currentTime / duration).toFloat().coerceIn(0f, 1f) else 0f
    val displayProgress = if (isScrubbing) scrubProgress else actualProgress
    val displayTime = if (isScrubbing) (scrubProgress * duration).toDouble() else currentTime
    val remainingTime = (duration - displayTime).coerceAtLeast(0.0)

    val thumbScale by animateFloatAsState(
        targetValue = if (isScrubbing) 1.35f else 1.0f,
        animationSpec = tween(durationMillis = 150),
        label = "ThumbScale"
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Floating Target Time Tooltip when scrubbing
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(24.dp),
            contentAlignment = Alignment.Center
        ) {
            androidx.compose.animation.AnimatedVisibility(
                visible = showTooltipOnScrub && isScrubbing,
                enter = fadeIn(tween(120)),
                exit = fadeOut(tween(120))
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = GlassCard,
                    border = BorderStroke(1.dp, GlassCardBorder),
                    shadowElevation = 6.dp
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = formatTime(displayTime),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = primaryColor
                        )
                    }
                }
            }
        }

        // Custom Slider with Gradient Track & Animated Thumb
        Slider(
            value = displayProgress,
            onValueChange = { percent ->
                isScrubbing = true
                scrubProgress = percent
            },
            onValueChangeFinished = {
                onSeek((scrubProgress * duration).toDouble())
                isScrubbing = false
            },
            thumb = {
                Box(
                    modifier = Modifier
                        .size(thumbSize)
                        .scale(thumbScale)
                        .clip(CircleShape)
                        .background(primaryColor)
                        .border(2.dp, Color.White.copy(alpha = 0.9f), CircleShape)
                )
            },
            track = { sliderState ->
                val fraction = sliderState.value
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(trackHeight)
                        .clip(CircleShape)
                        .background(trackBgColor)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fraction)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        primaryColor.copy(alpha = 0.65f),
                                        primaryColor
                                    )
                                )
                            )
                    )
                }
            },
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(2.dp))

        // Time Labels Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = formatTime(displayTime),
                fontSize = 12.sp,
                fontWeight = if (isScrubbing) FontWeight.Bold else FontWeight.Medium,
                color = if (isScrubbing) primaryColor else TextSecondary
            )
            Text(
                text = if (duration > 0) "-${formatTime(remainingTime)}" else "0:00",
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = TextMuted
            )
        }
    }
}

private fun formatTime(seconds: Double): String {
    if (seconds <= 0 || seconds.isNaN()) return "0:00"
    val m = (seconds / 60).toInt()
    val s = (seconds % 60).toInt()
    return String.format("%d:%02d", m, s)
}

// ============================================================================
// Android Studio Previews for Real-time Visualization & Hand-Personalization
// ============================================================================

@Preview(name = "Time Bar - Idle", showBackground = true, backgroundColor = 0xFF0A0A0C)
@Composable
fun CustomPlayerTimeBarPreview() {
    FooControlTheme {
        Box(modifier = Modifier.padding(16.dp)) {
            CustomPlayerTimeBar(
                currentTime = 85.0,
                duration = 240.0,
                onSeek = {}
            )
        }
    }
}

@Preview(name = "Player Screen - Dark Mode", showBackground = true, backgroundColor = 0xFF0A0A0C)
@Composable
fun PlayerScreenPreview() {
    FooControlTheme {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(BgDark)
        ) {
            PlayerScreenContent(
                title = "Starboy",
                artist = "The Weeknd ft. Daft Punk",
                album = "Starboy",
                isPlaying = true,
                currentTime = 105.0,
                duration = 230.0,
                upcomingTrackTitle = "Blinding Lights",
                isShuffle = false
            )
        }
    }
}
