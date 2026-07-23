package com.ruben.foocontrol.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MusicNote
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
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.ruben.foocontrol.data.model.TrackItem
import com.ruben.foocontrol.ui.components.ContextMenuBottomSheet
import com.ruben.foocontrol.ui.theme.*
import com.ruben.foocontrol.ui.viewmodel.PlayerViewModel

data class FolderBrowserEntry(
    val name: String,
    val type: String, // "folder" or "file"
    val path: String,
    val firstTrack: TrackItem? = null,
    val track: TrackItem? = null
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FolderBrowserScreen(
    viewModel: PlayerViewModel,
    modifier: Modifier = Modifier
) {
    val albums by viewModel.albums.collectAsState()
    val serverUrl by viewModel.serverUrl.collectAsState()
    val isSyncing by viewModel.isSyncing.collectAsState()

    val allTracks = remember(albums) {
        albums.flatMap { it.tracks }.filter { it.path.isNotEmpty() }
    }

    var currentPath by remember { mutableStateOf("") }
    var entries by remember { mutableStateOf<List<FolderBrowserEntry>>(emptyList()) }
    var selectedTrackForMenu by remember { mutableStateOf<TrackItem?>(null) }

    // Helper functions for directory logic
    fun getCommonPathPrefix(tracks: List<TrackItem>): String {
        if (tracks.isEmpty()) return ""
        val paths = tracks.map { it.path.replace("/", "\\") }.filter { it.isNotEmpty() }
        if (paths.isEmpty()) return ""
        if (paths.size == 1) {
            val parts = paths[0].split("\\").toMutableList()
            if (parts.isNotEmpty()) parts.removeAt(parts.lastIndex)
            return parts.joinToString("\\")
        }
        val splitPaths = paths.map { it.split("\\") }
        val commonParts = mutableListOf<String>()
        val first = splitPaths[0]
        for (i in first.indices) {
            val part = first[i]
            if (splitPaths.all { it.size > i && it[i] == part }) {
                commonParts.add(part)
            } else {
                break
            }
        }
        return commonParts.joinToString("\\")
    }

    fun getFolderContents(searchPath: String, tracks: List<TrackItem>): Pair<List<Pair<String, TrackItem>>, List<TrackItem>> {
        val folderMap = mutableMapOf<String, TrackItem>()
        val files = mutableListOf<TrackItem>()
        val prefix = if (searchPath.isNotEmpty()) searchPath.replace("/", "\\") + "\\" else ""

        for (track in tracks) {
            if (track.path.isEmpty()) continue
            val norm = track.path.replace("/", "\\")
            if (prefix.isNotEmpty() && !norm.startsWith(prefix)) continue

            val relative = if (prefix.isNotEmpty()) norm.substring(prefix.length) else norm
            if (relative.isEmpty()) continue

            val parts = relative.split("\\")
            if (parts.size > 1) {
                val folderName = parts[0]
                if (!folderMap.containsKey(folderName)) {
                    folderMap[folderName] = track
                }
            } else {
                files.add(track)
            }
        }
        return Pair(folderMap.entries.map { Pair(it.key, it.value) }, files)
    }

    fun buildEntries(path: String, tracks: List<TrackItem>) {
        val (folders, files) = getFolderContents(path, tracks)
        val folderEntries = folders.map { (name, firstTrack) ->
            val fullPath = if (path.isNotEmpty()) "${path.trimEnd('\\', '/')}\\$name" else name
            FolderBrowserEntry(name = name, type = "folder", path = fullPath, firstTrack = firstTrack)
        }
        val fileEntries = files.map { track ->
            val name = track.title.ifEmpty { track.path.split("\\", "/").lastOrNull() ?: "Unknown File" }
            FolderBrowserEntry(name = name, type = "file", path = track.path, track = track)
        }
        entries = folderEntries.sortedBy { it.name.lowercase() } + fileEntries.sortedBy { it.track?.trackNum ?: 999 }
    }

    LaunchedEffect(allTracks) {
        if (allTracks.isNotEmpty()) {
            if (currentPath.isEmpty()) {
                val root = getCommonPathPrefix(allTracks)
                currentPath = root
                buildEntries(root, allTracks)
            } else {
                buildEntries(currentPath, allTracks)
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        if (isSyncing && allTracks.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
            return@Column
        }

        // Header Row (.folder-browser-header)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (currentPath.isNotEmpty()) {
                    IconButton(
                        onClick = {
                            val parts = currentPath.split("\\", "/").toMutableList()
                            if (parts.isNotEmpty()) parts.removeAt(parts.lastIndex)
                            val newPath = parts.joinToString("\\")
                            currentPath = newPath
                            buildEntries(newPath, allTracks)
                        },
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(GlassCard)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary, modifier = Modifier.size(18.dp))
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                }
                Icon(Icons.Filled.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (currentPath.isNotEmpty()) currentPath.split("\\", "/").lastOrNull() ?: "Folder" else "Folders",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Shuffle Button (.folder-actions)
            Button(
                onClick = {
                    val prefix = if (currentPath.isNotEmpty()) currentPath.replace("/", "\\") + "\\" else ""
                    val nestedTracks = allTracks.filter { t ->
                        val norm = t.path.replace("/", "\\")
                        if (prefix.isNotEmpty()) norm.startsWith(prefix) else true
                    }
                    if (nestedTracks.isNotEmpty()) {
                        viewModel.playAlbumShuffled(nestedTracks)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = GlassCard),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.height(34.dp)
            ) {
                Icon(Icons.Filled.Shuffle, contentDescription = "Shuffle", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Shuffle", fontSize = 12.sp, color = TextPrimary, fontWeight = FontWeight.SemiBold)
            }
        }

        if (allTracks.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No Folders or Files Cached", color = TextMuted, fontSize = 14.sp)
            }
        } else {
            // Folder Entries & File Rows (.folder-entries)
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(entries) { entry ->
                    val artTrack = if (entry.type == "folder") entry.firstTrack else entry.track
                    val artSrc = if (artTrack != null && artTrack.itemIndex >= 0 && artTrack.playlistId.isNotEmpty()) {
                        "$serverUrl/api/artwork/${artTrack.playlistId}/${artTrack.itemIndex}?width=150"
                    } else null

                    if (entry.type == "folder") {
                        // Folder Card (.folder-entry)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(GlassCard)
                                .clickable {
                                    var target = entry.path
                                    var contents = getFolderContents(target, allTracks)
                                    // Auto-skip logic
                                    while (contents.first.size == 1 && contents.second.isEmpty()) {
                                        target = "$target\\${contents.first[0].first}"
                                        contents = getFolderContents(target, allTracks)
                                    }
                                    if (contents.first.isEmpty() && contents.second.isNotEmpty()) {
                                        // Play all tracks in leaf folder
                                        viewModel.playTracksInOrder(contents.second.sortedBy { it.trackNum })
                                    } else {
                                        currentPath = target
                                        buildEntries(target, allTracks)
                                    }
                                }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0x22FFFFFF)),
                                contentAlignment = Alignment.Center
                            ) {
                                if (artSrc != null) {
                                    AsyncImage(
                                        model = artSrc,
                                        contentDescription = entry.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(Icons.Filled.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                                }
                            }
                            Spacer(modifier = Modifier.width(14.dp))
                            Text(
                                text = entry.name,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(20.dp))
                        }
                    } else {
                        // File Row (.file-item)
                        val track = entry.track
                        val durationFormatted = remember(track?.duration) {
                            val sec = track?.duration ?: 0.0
                            val m = (sec / 60).toInt()
                            val s = (sec % 60).toInt()
                            "$m:${s.toString().padStart(2, '0')}"
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0x14FFFFFF))
                                .combinedClickable(
                                    onClick = { if (track != null) viewModel.playTrack(track) },
                                    onLongClick = { if (track != null) selectedTrackForMenu = track }
                                )
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.MusicNote, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.name,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (track?.artist?.isNotEmpty() == true) {
                                    Text(
                                        text = track.artist,
                                        fontSize = 11.sp,
                                        color = TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(text = durationFormatted, fontSize = 12.sp, color = TextSecondary)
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
            onPlayNext = { viewModel.queueNext(it) },
            onAddToQueue = { viewModel.addToQueue(it) },
            onPlayShuffled = { viewModel.playTracksInOrder(listOf(it)) },
            onAddToPlaylist = { viewModel.addTracksToPlaylist(listOf(it)) }
        )
    }
}

@Preview(name = "Folder Item Preview", showBackground = true, backgroundColor = 0xFF0A0A0C)
@Composable
fun FolderItemPreview() {
    FooControlTheme {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0x14FFFFFF))
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Filled.Folder, contentDescription = null, tint = Color(0xFFA78BFA), modifier = Modifier.size(24.dp))
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = "Daft Punk - Discovery", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                Text(text = "Folder", fontSize = 11.sp, color = TextSecondary)
            }
            Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(20.dp))
        }
    }
}
