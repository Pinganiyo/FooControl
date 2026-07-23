package com.ruben.foocontrol.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ruben.foocontrol.data.model.TrackItem
import com.ruben.foocontrol.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContextMenuBottomSheet(
    track: TrackItem?,
    isAlbum: Boolean = false,
    onDismiss: () -> Unit,
    onPlayNext: (TrackItem) -> Unit = {},
    onAddToQueue: (TrackItem) -> Unit = {},
    onPlayShuffled: (TrackItem) -> Unit = {},
    onAddToPlaylist: (TrackItem) -> Unit = {},
    onAlbumPlayNow: (TrackItem) -> Unit = {},
    onAlbumPlayShuffled: (TrackItem) -> Unit = {},
    onAlbumAddShuffled: (TrackItem) -> Unit = {},
    onViewAlbum: (String, String) -> Unit = { _, _ -> },
    onViewArtist: (String) -> Unit = {}
) {
    if (track == null) return

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = NavBg,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(vertical = 10.dp)
                    .width(36.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(GlassBorder)
            )
        }
    ) {
        ContextMenuContent(
            track = track,
            isAlbum = isAlbum,
            onDismiss = onDismiss,
            onPlayNext = onPlayNext,
            onAddToQueue = onAddToQueue,
            onPlayShuffled = onPlayShuffled,
            onAddToPlaylist = onAddToPlaylist,
            onAlbumPlayNow = onAlbumPlayNow,
            onAlbumPlayShuffled = onAlbumPlayShuffled,
            onAlbumAddShuffled = onAlbumAddShuffled,
            onViewAlbum = onViewAlbum,
            onViewArtist = onViewArtist
        )
    }
}

@Composable
fun ContextMenuContent(
    track: TrackItem,
    isAlbum: Boolean = false,
    onDismiss: () -> Unit = {},
    onPlayNext: (TrackItem) -> Unit = {},
    onAddToQueue: (TrackItem) -> Unit = {},
    onPlayShuffled: (TrackItem) -> Unit = {},
    onAddToPlaylist: (TrackItem) -> Unit = {},
    onAlbumPlayNow: (TrackItem) -> Unit = {},
    onAlbumPlayShuffled: (TrackItem) -> Unit = {},
    onAlbumAddShuffled: (TrackItem) -> Unit = {},
    onViewAlbum: (String, String) -> Unit = { _, _ -> },
    onViewArtist: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(NavBg)
            .padding(horizontal = 24.dp, vertical = 12.dp)
    ) {
        // Track / Album Header (.context-menu-header)
        Text(
            text = track.title.ifEmpty { "Selected Item" },
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = TextPrimary
        )
        Text(
            text = track.artist.ifEmpty { "Unknown Artist" },
            fontSize = 13.sp,
            color = TextSecondary
        )

        Spacer(modifier = Modifier.height(16.dp))

        if (isAlbum) {
            MenuActionRow(
                title = "Play Album Now",
                icon = Icons.Filled.PlayArrow,
                onClick = {
                    onAlbumPlayNow(track)
                    onDismiss()
                }
            )
            MenuActionRow(
                title = "Play Album Shuffled",
                icon = Icons.Filled.Shuffle,
                onClick = {
                    onAlbumPlayShuffled(track)
                    onDismiss()
                }
            )
            MenuActionRow(
                title = "Add Shuffled to Queue",
                icon = Icons.Filled.Queue,
                onClick = {
                    onAlbumAddShuffled(track)
                    onDismiss()
                }
            )
        } else {
            MenuActionRow(
                title = "Play Next",
                icon = Icons.Filled.QueuePlayNext,
                onClick = {
                    onPlayNext(track)
                    onDismiss()
                }
            )
            MenuActionRow(
                title = "Add to Queue",
                icon = Icons.Filled.Queue,
                onClick = {
                    onAddToQueue(track)
                    onDismiss()
                }
            )
            MenuActionRow(
                title = "Play with Shuffle",
                icon = Icons.Filled.Shuffle,
                onClick = {
                    onPlayShuffled(track)
                    onDismiss()
                }
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = GlassBorder)

            MenuActionRow(
                title = "Add to Playlist",
                icon = Icons.AutoMirrored.Filled.PlaylistAdd,
                onClick = {
                    onAddToPlaylist(track)
                    onDismiss()
                }
            )

            if (track.album.isNotEmpty()) {
                MenuActionRow(
                    title = "Go to Album (${track.album})",
                    icon = Icons.Filled.Album,
                    onClick = {
                        onViewAlbum(track.album, track.artist)
                        onDismiss()
                    }
                )
            }

            if (track.artist.isNotEmpty()) {
                MenuActionRow(
                    title = "Go to Artist (${track.artist})",
                    icon = Icons.Filled.Person,
                    onClick = {
                        onViewArtist(track.artist)
                        onDismiss()
                    }
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun MenuActionRow(
    title: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(imageVector = icon, contentDescription = title, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(16.dp))
        Text(text = title, fontSize = 14.sp, color = TextPrimary, fontWeight = FontWeight.Medium)
    }
}

@Preview(name = "Context Menu Preview", showBackground = true, backgroundColor = 0xFF0A0A0C)
@Composable
fun ContextMenuBottomSheetPreview() {
    FooControlTheme {
        ContextMenuContent(
            track = TrackItem(title = "Starboy", artist = "The Weeknd ft. Daft Punk", album = "Starboy"),
            isAlbum = false
        )
    }
}
