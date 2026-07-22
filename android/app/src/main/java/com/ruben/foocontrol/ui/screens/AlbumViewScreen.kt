package com.ruben.foocontrol.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.ruben.foocontrol.data.model.TrackItem
import com.ruben.foocontrol.ui.components.ContextMenuBottomSheet
import com.ruben.foocontrol.ui.theme.*
import com.ruben.foocontrol.ui.viewmodel.PlayerViewModel

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AlbumViewScreen(
    viewModel: PlayerViewModel,
    albumName: String,
    artistName: String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val serverUrl by viewModel.serverUrl.collectAsState()
    val albums by viewModel.albums.collectAsState()
    val playerState by viewModel.playerState.collectAsState()

    val albumItem = remember(albums, albumName, artistName) {
        albums.find { it.name == albumName && (artistName.isEmpty() || it.artist == artistName) }
    }

    // Determine artwork URL based on playlistId and itemIndex if available
    val artworkUrl = remember(albumItem, serverUrl) {
        if (albumItem != null && albumItem.itemIndex >= 0 && albumItem.playlistId.isNotEmpty()) {
            "$serverUrl/api/artwork/${albumItem.playlistId}/${albumItem.itemIndex}?width=800"
        } else {
            "$serverUrl/api/artwork/current?maxWidth=800&maxHeight=800"
        }
    }

    val tracks = albumItem?.tracks ?: emptyList()
    val activeItemIndex = playerState?.activeItem?.index
    var selectedTrackForMenu by remember { mutableStateOf<TrackItem?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        // Floating Back Button Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onClose,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(GlassCard)
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Hero Cover Art & Title Overlay (.album-hero-art)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(250.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(GlassCard),
            contentAlignment = Alignment.BottomStart
        ) {
            AsyncImage(
                model = artworkUrl,
                contentDescription = albumName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x770A0A0C))
            )
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    text = artistName.ifEmpty { "Unknown Artist" },
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = albumName.ifEmpty { "Unknown Album" },
                    fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${tracks.size} ${if (tracks.size == 1) "track" else "tracks"}",
                    fontSize = 12.sp,
                    color = TextSecondary
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Action Buttons Row (Play & Shuffle)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = {
                    if (tracks.isNotEmpty()) {
                        viewModel.playTracksInOrder(tracks)
                    } else if (albumItem != null) {
                        viewModel.playAlbum(albumItem)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.weight(1f).height(48.dp)
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = "Play", tint = Color.White)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Play", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }

            OutlinedButton(
                onClick = {
                    if (tracks.isNotEmpty()) {
                        viewModel.playAlbumShuffled(tracks)
                    } else if (albumItem != null && albumItem.tracks.isNotEmpty()) {
                        viewModel.playAlbumShuffled(albumItem.tracks)
                    }
                },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.weight(1f).height(48.dp)
            ) {
                Icon(Icons.Filled.Shuffle, contentDescription = "Shuffle", tint = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Shuffle", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Tracklist Area
        if (tracks.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (albumItem != null) "No tracks cached. Tap Play to start album." else "Loading Tracklist...",
                    color = TextMuted,
                    fontSize = 14.sp
                )
            }
        } else {
            val discNums = remember(tracks) { tracks.map { it.discNum }.distinct().sorted() }
            val isMultiDisc = discNums.size > 1

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                var lastDisc = -1

                itemsIndexed(tracks) { index, track ->
                    val currentDisc = track.discNum
                    val showDiscHeader = isMultiDisc && currentDisc != lastDisc
                    if (showDiscHeader) {
                        lastDisc = currentDisc
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "DISC $currentDisc",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                letterSpacing = 1.sp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(1.dp)
                                    .background(Color(0x22FFFFFF))
                            )
                        }
                    }

                    val isActive = track.itemIndex == activeItemIndex
                    TrackRowItem(
                        track = track,
                        index = index,
                        isActive = isActive,
                        isMultiDisc = isMultiDisc,
                        onClick = { viewModel.playTrack(track) },
                        onLongClick = { selectedTrackForMenu = track }
                    )
                }
            }
        }
    }

    if (selectedTrackForMenu != null) {
        val trk = selectedTrackForMenu!!
        ContextMenuBottomSheet(
            track = trk,
            isAlbum = false,
            onDismiss = { selectedTrackForMenu = null },
            onPlayNext = { viewModel.queueNext(it) },
            onAddToQueue = { viewModel.addToQueue(it) },
            onPlayShuffled = { viewModel.playTracksInOrder(listOf(it)) },
            onAddToPlaylist = { viewModel.addTracksToPlaylist(listOf(it)) }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TrackRowItem(
    track: TrackItem,
    index: Int,
    isActive: Boolean,
    isMultiDisc: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val durationFormatted = remember(track.duration) {
        val seconds = track.duration
        val m = seconds / 60
        val s = seconds % 60
        "$m:${s.toString().padStart(2, '0')}"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (isActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f) else Color(0x14FFFFFF))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Track Number
        Text(
            text = if (track.trackNum > 0) track.trackNum.toString() else (index + 1).toString(),
            fontSize = 13.sp,
            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
            color = if (isActive) MaterialTheme.colorScheme.primary else TextSecondary,
            modifier = Modifier.width(28.dp)
        )

        // Title and Artist
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title.ifEmpty { "Track ${index + 1}" },
                fontSize = 14.sp,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                color = if (isActive) Color.White else TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (isMultiDisc && track.artist.isNotEmpty()) {
                Text(
                    text = track.artist,
                    fontSize = 11.sp,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        // Duration
        Text(
            text = durationFormatted,
            fontSize = 13.sp,
            color = if (isActive) MaterialTheme.colorScheme.primary else TextSecondary
        )
    }
}
