package com.ruben.foocontrol.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.palette.graphics.Palette
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import com.ruben.foocontrol.data.model.TrackItem
import com.ruben.foocontrol.ui.components.ContextMenuBottomSheet
import com.ruben.foocontrol.ui.theme.*
import com.ruben.foocontrol.ui.viewmodel.PlayerViewModel
import com.ruben.foocontrol.util.toSearchNormalized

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

    val isDiscography = albumName.equals("Discography", ignoreCase = true) || albumName.isEmpty()

    val artistAlbums = remember(albums, artistName) {
        if (artistName.isBlank()) emptyList()
        else {
            val normTarget = artistName.toSearchNormalized()
            albums.filter { album ->
                val normAlbumArtist = album.artist.toSearchNormalized()
                normAlbumArtist == normTarget ||
                normAlbumArtist.contains(normTarget) ||
                album.tracks.any { it.artist.toSearchNormalized().contains(normTarget) }
            }
        }
    }

    val albumItem = remember(albums, albumName, artistName, isDiscography, artistAlbums) {
        if (isDiscography) {
            artistAlbums.firstOrNull()
        } else {
            albums.find {
                it.name.equals(albumName, ignoreCase = true) &&
                (artistName.isEmpty() || it.artist.equals(artistName, ignoreCase = true) || it.artist.contains(artistName, ignoreCase = true))
            } ?: albums.find { it.name.equals(albumName, ignoreCase = true) }
        }
    }

    val tracks = remember(albumItem, artistAlbums, isDiscography) {
        if (isDiscography) {
            artistAlbums.flatMap { it.tracks }.sortedWith(
                compareByDescending<TrackItem> { it.year.toIntOrNull() ?: 0 }
                    .thenBy { it.album }
                    .thenBy { it.discNum }
                    .thenBy { it.trackNum }
            )
        } else {
            albumItem?.tracks ?: emptyList()
        }
    }

    val artworkUrl = remember(albumItem, serverUrl) {
        if (albumItem != null && albumItem.itemIndex >= 0 && albumItem.playlistId.isNotEmpty()) {
            "$serverUrl/api/artwork/${albumItem.playlistId}/${albumItem.itemIndex}?maxWidth=1080&maxHeight=1080"
        } else {
            "$serverUrl/api/artwork/current?maxWidth=1080&maxHeight=1080"
        }
    }

    val activeItemIndex = playerState.activeItem.index
    val isPlaying = playerState.playbackState == "playing"
    var selectedTrackForMenu by remember { mutableStateOf<TrackItem?>(null) }

    val displayTitle = if (isDiscography) "$artistName's Discography" else albumName
    val displayArtist = if (isDiscography) "${artistAlbums.size} Albums • ${tracks.size} Tracks" else (albumItem?.artist ?: artistName)
    val displayYear = if (isDiscography) "" else (albumItem?.year ?: "")

    val context = LocalContext.current
    LaunchedEffect(artworkUrl) {
        if (artworkUrl != null) {
            try {
                val request = ImageRequest.Builder(context)
                    .data(artworkUrl)
                    .allowHardware(false)
                    .build()
                val result = context.imageLoader.execute(request)
                val drawable = result.drawable
                if (drawable is android.graphics.drawable.BitmapDrawable) {
                    Palette.from(drawable.bitmap).generate { palette ->
                        if (palette != null) {
                            viewModel.extractAndSetDominantColor(palette, isPlayingTrack = false)
                        }
                    }
                }
            } catch (e: Exception) { }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            viewModel.restoreCurrentTrackDominantColor()
        }
    }

    AlbumViewScreenContent(
        albumName = displayTitle,
        artistName = displayArtist,
        albumYear = displayYear,
        tracks = tracks,
        artworkUrl = artworkUrl,
        activeItemIndex = activeItemIndex,
        isPlaying = isPlaying,
        isDiscography = isDiscography,
        serverUrl = serverUrl,
        onClose = onClose,
        onPlayAll = {
            if (tracks.isNotEmpty()) viewModel.playTracksInOrder(tracks)
            else if (albumItem != null) viewModel.playAlbum(albumItem)
        },
        onShuffleAll = {
            if (tracks.isNotEmpty()) viewModel.playAlbumShuffled(tracks)
            else if (albumItem != null && albumItem.tracks.isNotEmpty()) viewModel.playAlbumShuffled(albumItem.tracks)
        },
        onTrackClick = { track -> viewModel.playTrackFromList(tracks, track) },
        onTrackLongClick = { track -> selectedTrackForMenu = track },
        modifier = modifier
    )

    if (selectedTrackForMenu != null) {
        val trk = selectedTrackForMenu!!
        ContextMenuBottomSheet(
            track = trk,
            isAlbum = false,
            onDismiss = { selectedTrackForMenu = null },
            onPlayNext = { viewModel.queueNext(it) },
            onAddToQueue = { viewModel.addToQueue(it) },
            onPlayShuffled = { viewModel.playContextShuffled(it) },
            onAddToPlaylist = { viewModel.addTracksToPlaylist(listOf(it)) }
        )
    }
}

@Composable
fun AlbumViewScreenContent(
    albumName: String,
    artistName: String,
    albumYear: String = "",
    tracks: List<TrackItem> = emptyList(),
    artworkUrl: String? = null,
    activeItemIndex: Int = -1,
    isPlaying: Boolean = false,
    isDiscography: Boolean = false,
    serverUrl: String = "",
    onClose: () -> Unit = {},
    onPlayAll: () -> Unit = {},
    onShuffleAll: () -> Unit = {},
    onTrackClick: (TrackItem) -> Unit = {},
    onTrackLongClick: (TrackItem) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val totalDurationSeconds = remember(tracks) { tracks.sumOf { it.duration } }
    val discNums = remember(tracks) { tracks.map { it.discNum }.distinct().sorted() }
    val isMultiDisc = discNums.size > 1

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        // Top Header Row with Back Button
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
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = "ALBUM DETAILS",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = TextSecondary,
                letterSpacing = 1.sp
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Hero Card (Artwork + Album Information)
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = GlassCard,
            border = BorderStroke(1.dp, GlassCardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Album Art Frame
                Box(
                    modifier = Modifier
                        .size(108.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color(0x22FFFFFF)),
                    contentAlignment = Alignment.Center
                ) {
                    com.ruben.foocontrol.ui.components.SmartArtworkImage(
                        artworkUrl = artworkUrl,
                        contentDescription = albumName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Spacer(modifier = Modifier.width(16.dp))

                // Album Info Column
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = albumName.ifEmpty { "Unknown Album" },
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = artistName.ifEmpty { "Unknown Artist" },
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (albumYear.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color(0x1AFFFFFF)
                            ) {
                                Text(
                                    text = albumYear,
                                    fontSize = 11.sp,
                                    color = TextSecondary,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color(0x1AFFFFFF)
                        ) {
                            Text(
                                text = "${tracks.size} ${if (tracks.size == 1) "track" else "tracks"}",
                                fontSize = 11.sp,
                                color = TextSecondary,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        if (totalDurationSeconds > 0) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color(0x1AFFFFFF)
                            ) {
                                Text(
                                    text = formatDurationLong(totalDurationSeconds),
                                    fontSize = 11.sp,
                                    color = TextSecondary,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Action Buttons Row (Play & Shuffle)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = onPlayAll,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(46.dp)
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = "Play All", tint = Color.White)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Play All", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }

            OutlinedButton(
                onClick = onShuffleAll,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                modifier = Modifier
                    .weight(1f)
                    .height(46.dp)
            ) {
                Icon(Icons.Filled.Shuffle, contentDescription = "Shuffle", tint = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Shuffle", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Tracklist Area
        if (tracks.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No track items available",
                    color = TextMuted,
                    fontSize = 14.sp
                )
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                var lastGroupKey = ""

                itemsIndexed(tracks) { index, track ->
                    val currentGroupKey = if (isDiscography) {
                        val yr = if (track.year.isNotBlank()) "${track.year} • " else ""
                        "$yr${track.album.ifEmpty { "Single / Other" }}"
                    } else {
                        if (isMultiDisc) "DISC ${track.discNum}" else ""
                    }

                    val showHeader = currentGroupKey.isNotEmpty() && currentGroupKey != lastGroupKey

                    if (showHeader) {
                        lastGroupKey = currentGroupKey
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = currentGroupKey.uppercase(),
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
                        albumArtist = artistName,
                        isActive = isActive,
                        isPlaying = isActive && isPlaying,
                        isDiscography = isDiscography,
                        serverUrl = serverUrl,
                        onClick = { onTrackClick(track) },
                        onLongClick = { onTrackLongClick(track) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TrackRowItem(
    track: TrackItem,
    index: Int,
    albumArtist: String,
    isActive: Boolean,
    isPlaying: Boolean = false,
    isDiscography: Boolean = false,
    serverUrl: String = "",
    onClick: () -> Unit = {},
    onLongClick: () -> Unit = {}
) {
    val durationFormatted = remember(track.duration) {
        val seconds = track.duration.toInt()
        val m = seconds / 60
        val s = seconds % 60
        String.format("%d:%02d", m, s)
    }

    val (artistName, featText) = remember(track.artist, albumArtist) {
        formatArtistAndFeats(track.artist, albumArtist)
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f) else Color(0x12FFFFFF),
        border = BorderStroke(
            1.dp,
            if (isActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f) else Color(0x0CFFFFFF)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isDiscography) {
                val artworkUrl = if (track.itemIndex >= 0 && track.playlistId.isNotEmpty()) {
                    "$serverUrl/api/artwork/${track.playlistId}/${track.itemIndex}?maxWidth=400&maxHeight=400"
                } else null

                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0x22FFFFFF)),
                    contentAlignment = Alignment.Center
                ) {
                    com.ruben.foocontrol.ui.components.SmartArtworkImage(
                        artworkUrl = artworkUrl,
                        contentDescription = track.album,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )

                    if (isActive) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color(0x88000000)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = "Playing",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
            } else {
                // Track Index or Active Volume Icon
                Box(
                    modifier = Modifier.width(28.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (isActive) {
                        Icon(
                            Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = "Playing",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Text(
                            text = if (track.trackNum > 0) track.trackNum.toString() else (index + 1).toString(),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = TextSecondary
                        )
                    }
                }
                Spacer(modifier = Modifier.width(4.dp))
            }

            // Track Title & Artist/Feats
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title.ifEmpty { "Track ${index + 1}" },
                    fontSize = 14.sp,
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (isActive) MaterialTheme.colorScheme.primary else TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(2.dp))

                // Artist & Features Line (Always Visible)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = artistName.ifEmpty { albumArtist.ifEmpty { "Unknown Artist" } },
                        fontSize = 12.sp,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!featText.isNullOrEmpty()) {
                        Spacer(modifier = Modifier.width(5.dp))
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                        ) {
                            Text(
                                text = featText,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            // Duration
            Text(
                text = durationFormatted,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = if (isActive) MaterialTheme.colorScheme.primary else TextMuted
            )
        }
    }
}

/**
 * Extracts main artist and featured artists from track artist string.
 */
private fun formatArtistAndFeats(trackArtist: String, mainAlbumArtist: String): Pair<String, String?> {
    val cleanTrackArtist = trackArtist.trim()
    if (cleanTrackArtist.isEmpty()) return Pair(mainAlbumArtist, null)

    val lower = cleanTrackArtist.lowercase()
    val featKeywords = listOf(" feat. ", " ft. ", " featuring ", " (feat. ", " (ft. ", " (featuring ", " with ")
    for (kw in featKeywords) {
        val idx = lower.indexOf(kw)
        if (idx != -1) {
            val main = cleanTrackArtist.substring(0, idx).trim()
            var feat = cleanTrackArtist.substring(idx).trim()
            if (feat.startsWith("(")) feat = feat.substring(1)
            if (feat.endsWith(")")) feat = feat.substring(0, feat.length - 1)
            return Pair(main, feat)
        }
    }
    return Pair(cleanTrackArtist, null)
}

private fun formatDurationLong(seconds: Double): String {
    val mins = (seconds / 60).toInt()
    if (mins >= 60) {
        val h = mins / 60
        val m = mins % 60
        return "${h}h ${m}m"
    }
    return "${mins}m"
}

// ============================================================================
// Android Studio Previews for Real-time Visualization & Hand-Personalization
// ============================================================================

@Preview(name = "Album Screen Preview", showBackground = true, backgroundColor = 0xFF0A0A0C)
@Composable
fun AlbumViewScreenPreview() {
    FooControlTheme {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(BgDark)
        ) {
            AlbumViewScreenContent(
                albumName = "Starboy",
                artistName = "The Weeknd",
                albumYear = "2016",
                tracks = listOf(
                    TrackItem(title = "Starboy", artist = "The Weeknd feat. Daft Punk", duration = 230.0, trackNum = 1, itemIndex = 0),
                    TrackItem(title = "Party Monster", artist = "The Weeknd", duration = 249.0, trackNum = 2, itemIndex = 1),
                    TrackItem(title = "False Alarm", artist = "The Weeknd", duration = 220.0, trackNum = 3, itemIndex = 2),
                    TrackItem(title = "Reminder", artist = "The Weeknd", duration = 218.0, trackNum = 4, itemIndex = 3),
                    TrackItem(title = "Sidewalks", artist = "The Weeknd feat. Kendrick Lamar", duration = 231.0, trackNum = 5, itemIndex = 4)
                ),
                activeItemIndex = 0,
                isPlaying = true
            )
        }
    }
}
