package com.ruben.foocontrol.ui.screens

import android.graphics.Bitmap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.palette.graphics.Palette
import coil.compose.AsyncImage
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
    val context = LocalContext.current
    val playerState by viewModel.playerState.collectAsState()
    val isConnected by viewModel.isConnected.collectAsState()
    val serverUrl by viewModel.serverUrl.collectAsState()
    val isOffline by viewModel.isOffline.collectAsState()
    val currentTime by viewModel.currentTime.collectAsState()
    val upcomingTrack by viewModel.upcomingTrack.collectAsState()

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
            "$serverUrl/api/artwork/current?maxWidth=1040&maxHeight=1040"
        } else null
    }

    val scale by animateFloatAsState(
        targetValue = if (isPlaying) 1.0f else 0.92f,
        animationSpec = tween(durationMillis = 400),
        label = "AlbumArtScale"
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Player Header
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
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

        // Album Art Container
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.48f)
                .aspectRatio(1.0f)
                .scale(scale)
                .clip(RoundedCornerShape(28.dp))
                .background(GlassCard)
                .clickable {
                    if (activeItem.album.isNotEmpty()) {
                        onNavigate(ScreenState.AlbumDetail(activeItem.album, activeItem.artist))
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            if (artworkUrl != null) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(artworkUrl)
                        .allowHardware(false)
                        .build(),
                    contentDescription = "Album Artwork",
                    contentScale = ContentScale.Crop,
                    onSuccess = { result ->
                        val drawable = result.result.drawable
                        if (drawable is android.graphics.drawable.BitmapDrawable) {
                            Palette.from(drawable.bitmap).generate { palette ->
                                viewModel.extractAndSetDominantColor(palette)
                            }
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Text(
                    text = "♪",
                    fontSize = 64.sp,
                    color = TextMuted
                )
            }
        }

        // Track Info
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = if (activeItem.title.isNotEmpty()) activeItem.title else "No track playing",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = if (activeItem.artist.isNotEmpty()) activeItem.artist else "-",
                fontSize = 15.sp,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.pointerInput(activeItem.artist) {
                    detectTapGestures(
                        onLongPress = {
                            if (activeItem.artist.isNotEmpty()) {
                                onNavigate(ScreenState.ArtistDetail(activeItem.artist))
                            }
                        },
                        onTap = {
                            if (activeItem.artist.isNotEmpty()) {
                                onNavigate(ScreenState.ArtistDetail(activeItem.artist))
                            }
                        }
                    )
                }
            )
        }

        // Progress Container
        Column(modifier = Modifier.fillMaxWidth()) {
            val progressPercent = if (duration > 0) (currentTime / duration).toFloat().coerceIn(0f, 1f) else 0f
            Slider(
                value = progressPercent,
                onValueChange = { percent ->
                    viewModel.seekTo((duration * percent).toDouble())
                },
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.primary,
                    activeTrackColor = MaterialTheme.colorScheme.primary,
                    inactiveTrackColor = ProgressBg
                ),
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(formatTime(currentTime), fontSize = 12.sp, color = TextMuted)
                Text(formatTime(duration), fontSize = 12.sp, color = TextMuted)
            }
        }

        // Controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = { viewModel.playPrevious() },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(Icons.Filled.SkipPrevious, contentDescription = "Previous", tint = TextPrimary, modifier = Modifier.size(32.dp))
            }

            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .clickable { viewModel.togglePlayPause() },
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
                onClick = { viewModel.playNext() },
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
            if (upcomingTrack != null || isShuffle) {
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
                        text = upcomingTrack?.title ?: "Random track",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary
                    )
                }
            }
        }
    }
}

private fun formatTime(seconds: Double): String {
    if (seconds <= 0 || seconds.isNaN()) return "0:00"
    val m = (seconds / 60).toInt()
    val s = (seconds % 60).toInt()
    return String.format("%d:%02d", m, s)
}
