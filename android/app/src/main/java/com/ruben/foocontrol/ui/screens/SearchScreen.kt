package com.ruben.foocontrol.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.ruben.foocontrol.data.model.TrackItem
import com.ruben.foocontrol.ui.components.ContextMenuBottomSheet
import com.ruben.foocontrol.ui.theme.*
import com.ruben.foocontrol.ui.viewmodel.PlayerViewModel

import com.ruben.foocontrol.util.toSearchNormalized

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SearchScreen(
    viewModel: PlayerViewModel,
    modifier: Modifier = Modifier
) {
    val albums by viewModel.albums.collectAsState()
    val serverUrl by viewModel.serverUrl.collectAsState()

    val allTracks = remember(albums) {
        albums.flatMap { it.tracks }
    }

    SearchScreenContent(
        allTracks = allTracks,
        serverUrl = serverUrl,
        onTrackClick = { viewModel.playTrack(it) },
        onPlayNext = { viewModel.queueNext(it) },
        onAddToQueue = { viewModel.addToQueue(it) },
        onPlayShuffled = { viewModel.playContextShuffled(it) },
        onAddToPlaylist = { viewModel.addTracksToPlaylist(listOf(it)) },
        modifier = modifier
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SearchScreenContent(
    allTracks: List<TrackItem> = emptyList(),
    serverUrl: String = "",
    onTrackClick: (TrackItem) -> Unit = {},
    onPlayNext: (TrackItem) -> Unit = {},
    onAddToQueue: (TrackItem) -> Unit = {},
    onPlayShuffled: (TrackItem) -> Unit = {},
    onAddToPlaylist: (TrackItem) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedTrackForMenu by remember { mutableStateOf<TrackItem?>(null) }

    val results = remember(searchQuery, allTracks) {
        if (searchQuery.isBlank()) {
            emptyList()
        } else {
            val q = searchQuery.toSearchNormalized()
            allTracks.filter {
                it.title.toSearchNormalized().contains(q) ||
                it.artist.toSearchNormalized().contains(q) ||
                it.album.toSearchNormalized().contains(q)
            }.take(100)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        // Search Header Field
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(GlassCard)
                .padding(horizontal = 14.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Filled.Search,
                contentDescription = "Search",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            TextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search songs, albums, artists...", color = TextMuted, fontSize = 14.sp) },
                singleLine = true,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary
                ),
                modifier = Modifier.weight(1f)
            )
            if (searchQuery.isNotEmpty()) {
                IconButton(
                    onClick = { searchQuery = "" },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(Icons.Filled.Clear, contentDescription = "Clear", tint = TextSecondary, modifier = Modifier.size(18.dp))
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Search Results
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            if (searchQuery.isBlank()) {
                // Empty Placeholder
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        Icons.Filled.Search,
                        contentDescription = null,
                        tint = Color(0x33FFFFFF),
                        modifier = Modifier.size(64.dp)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Search your music library",
                        color = TextSecondary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            } else if (results.isEmpty()) {
                // No Matches
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "No matches found for \"$searchQuery\"",
                        color = TextSecondary,
                        fontSize = 14.sp
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(results) { track ->
                        val artworkUrl = if (track.itemIndex >= 0 && track.playlistId.isNotEmpty()) {
                            "$serverUrl/api/artwork/${track.playlistId}/${track.itemIndex}?maxWidth=540&maxHeight=540"
                        } else null

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(GlassCard)
                                .combinedClickable(
                                    onClick = { onTrackClick(track) },
                                    onLongClick = { selectedTrackForMenu = track }
                                )
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0x22FFFFFF)),
                                contentAlignment = Alignment.Center
                            ) {
                                com.ruben.foocontrol.ui.components.SmartArtworkImage(
                                    artworkUrl = artworkUrl,
                                    contentDescription = track.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = track.title.ifEmpty { "Unknown Title" },
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "${track.artist.ifEmpty { "Unknown Artist" }} • ${track.album.ifEmpty { "Unknown Album" }}",
                                    fontSize = 11.sp,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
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
            onPlayNext = { onPlayNext(it) },
            onAddToQueue = { onAddToQueue(it) },
            onPlayShuffled = { onPlayShuffled(it) },
            onAddToPlaylist = { onAddToPlaylist(it) }
        )
    }
}

// ============================================================================
// Android Studio Previews for Real-time Visualization & Hand-Personalization
// ============================================================================

@Preview(name = "Search Screen Preview", showBackground = true, backgroundColor = 0xFF0A0A0C)
@Composable
fun SearchScreenPreview() {
    FooControlTheme {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(BgDark)
        ) {
            SearchScreenContent(
                allTracks = listOf(
                    TrackItem(title = "Starboy", artist = "The Weeknd", album = "Starboy"),
                    TrackItem(title = "One More Time", artist = "Daft Punk", album = "Discovery")
                )
            )
        }
    }
}
