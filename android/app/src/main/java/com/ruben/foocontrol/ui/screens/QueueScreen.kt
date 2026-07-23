package com.ruben.foocontrol.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ruben.foocontrol.data.model.ActiveItem
import com.ruben.foocontrol.data.model.TrackItem
import com.ruben.foocontrol.ui.theme.*
import com.ruben.foocontrol.ui.viewmodel.PlayerViewModel

@Composable
fun QueueScreen(
    viewModel: PlayerViewModel,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val playerState by viewModel.playerState.collectAsState()
    val queueItems by viewModel.queueItems.collectAsState()

    QueueScreenContent(
        activeItem = playerState.activeItem,
        queueItems = queueItems,
        isShuffle = playerState.playbackMode >= 3,
        onClose = onClose,
        onTrackClick = { viewModel.playTrack(it) },
        modifier = modifier
    )
}

@Composable
fun QueueScreenContent(
    activeItem: ActiveItem = ActiveItem(),
    queueItems: List<TrackItem> = emptyList(),
    isShuffle: Boolean = false,
    onClose: () -> Unit = {},
    onTrackClick: (TrackItem) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val totalDuration = remember(queueItems) {
        queueItems.sumOf { it.duration }
    }
    val formattedTotalDuration = remember(totalDuration) {
        val m = (totalDuration / 60).toInt()
        "${m} mins"
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        // Queue Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(GlassCard)
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary, modifier = Modifier.size(20.dp))
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "PLAYBACK QUEUE",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = TextPrimary,
                        letterSpacing = 1.sp
                    )
                    if (queueItems.isNotEmpty()) {
                        Text(
                            text = "${queueItems.size} tracks • $formattedTotalDuration",
                            fontSize = 11.sp,
                            color = TextSecondary
                        )
                    }
                }
            }
        }

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            // Active Now Playing Card
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0x333B82F6))
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.MusicNote, contentDescription = "Playing", tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "NOW PLAYING",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            letterSpacing = 1.sp
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = activeItem.title.ifEmpty { "Starboy" },
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = activeItem.artist.ifEmpty { "The Weeknd" },
                            fontSize = 12.sp,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Upcoming / Queue List
            if (queueItems.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 40.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isShuffle) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(GlassCard)
                                    .padding(20.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Filled.Shuffle, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                                Spacer(modifier = Modifier.width(16.dp))
                                Column {
                                    Text("Shuffle Mode Active", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                                    Text("Randomized playback from current playlist", fontSize = 12.sp, color = TextSecondary)
                                }
                            }
                        } else {
                            Text("No Upcoming Tracks in Queue", color = TextMuted, fontSize = 14.sp)
                        }
                    }
                }
            } else {
                itemsIndexed(queueItems) { index, track ->
                    QueueTrackRow(
                        index = index + 1,
                        track = track,
                        onClick = { onTrackClick(track) }
                    )
                }
            }
        }
    }
}

@Composable
fun QueueTrackRow(
    index: Int,
    track: TrackItem,
    onClick: () -> Unit = {}
) {
    val durationFormatted = remember(track.duration) {
        val sec = track.duration
        val m = (sec / 60).toInt()
        val s = (sec % 60).toInt()
        "$m:${s.toString().padStart(2, '0')}"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(GlassCard)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "#$index",
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = TextSecondary,
            modifier = Modifier.width(32.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title.ifEmpty { "Track $index" },
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = track.artist.ifEmpty { "Unknown Artist" },
                fontSize = 12.sp,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(text = durationFormatted, fontSize = 12.sp, color = TextMuted)
        Spacer(modifier = Modifier.width(8.dp))
        Icon(Icons.Filled.DragHandle, contentDescription = null, tint = TextMuted, modifier = Modifier.size(18.dp))
    }
}

// ============================================================================
// Android Studio Previews for Real-time Visualization & Hand-Personalization
// ============================================================================

@Preview(name = "Queue Track Row Preview", showBackground = true, backgroundColor = 0xFF0A0A0C)
@Composable
fun QueueTrackRowPreview() {
    FooControlTheme {
        Box(modifier = Modifier.padding(16.dp)) {
            QueueTrackRow(
                index = 1,
                track = TrackItem(title = "Instant Crush", artist = "Daft Punk ft. Julian Casablancas", duration = 337.0)
            )
        }
    }
}

@Preview(name = "Queue Screen Preview", showBackground = true, backgroundColor = 0xFF0A0A0C)
@Composable
fun QueueScreenPreview() {
    FooControlTheme {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(BgDark)
        ) {
            QueueScreenContent(
                activeItem = ActiveItem(columns = listOf("Starboy", "The Weeknd")),
                queueItems = listOf(
                    TrackItem(title = "Party Monster", artist = "The Weeknd", duration = 249.0),
                    TrackItem(title = "False Alarm", artist = "The Weeknd", duration = 220.0),
                    TrackItem(title = "Reminder", artist = "The Weeknd", duration = 218.0)
                )
            )
        }
    }
}
