package com.ruben.foocontrol.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.ruben.foocontrol.data.model.AlbumItem
import com.ruben.foocontrol.ui.theme.*
import com.ruben.foocontrol.ui.viewmodel.PlayerViewModel
import com.ruben.foocontrol.ui.viewmodel.ScreenState

enum class ExplorerTab {
    Menu, Albums, Artists, Folders
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExplorerScreen(
    viewModel: PlayerViewModel,
    onNavigate: (ScreenState) -> Unit,
    modifier: Modifier = Modifier
) {
    val savedTabName by viewModel.explorerActiveTab.collectAsState()
    var activeTab by remember(savedTabName) {
        mutableStateOf(
            try { ExplorerTab.valueOf(savedTabName) } catch (e: Exception) { ExplorerTab.Menu }
        )
    }
    fun updateActiveTab(tab: ExplorerTab) {
        activeTab = tab
        viewModel.setExplorerActiveTab(tab.name)
    }

    val albums by viewModel.albums.collectAsState()
    val serverUrl by viewModel.serverUrl.collectAsState()
    val isSyncing by viewModel.isSyncing.collectAsState()

    val gridCols by viewModel.albumGridCols.collectAsState()
    val sortBy by viewModel.albumSortBy.collectAsState()
    val typeFilter by viewModel.albumTypeFilter.collectAsState()

    var sortDropdownExpanded by remember { mutableStateOf(false) }
    var typeDropdownExpanded by remember { mutableStateOf(false) }

    val sortedAndFilteredAlbums = remember(albums, sortBy, typeFilter) {
        val filtered = albums.filter { album ->
            when (typeFilter) {
                "albums" -> album.trackCount >= 2
                "singles" -> album.trackCount < 2
                else -> true
            }
        }
        when (sortBy) {
            "year" -> filtered.sortedWith(
                compareByDescending<AlbumItem> { it.year.toIntOrNull() ?: 0 }
                    .thenBy { it.artist }
                    .thenBy { it.name }
            )
            "artist" -> filtered.sortedBy { it.artist }
            "tracks" -> filtered.sortedByDescending { it.trackCount }
            else -> filtered.sortedBy { it.name }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        // Explorer Header Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (activeTab != ExplorerTab.Menu) {
                    IconButton(onClick = { updateActiveTab(ExplorerTab.Menu) }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                    }
                }
                Text(
                    text = when (activeTab) {
                        ExplorerTab.Menu -> "EXPLORE LIBRARY"
                        ExplorerTab.Albums -> "ALL ALBUMS"
                        ExplorerTab.Artists -> "ARTISTS"
                        ExplorerTab.Folders -> "FOLDERS"
                    },
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    letterSpacing = 1.sp
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // Sync Library Header Button
                IconButton(
                    onClick = { if (!isSyncing) viewModel.syncLibrary() },
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isSyncing) MaterialTheme.colorScheme.primary.copy(alpha = 0.3f) else GlassCard)
                ) {
                    if (isSyncing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = MaterialTheme.colorScheme.primary,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            Icons.Filled.Refresh,
                            contentDescription = "Sync Library",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                if (activeTab == ExplorerTab.Albums) {
                    // Layout Grid Toggle
                    IconButton(
                        onClick = { viewModel.setAlbumGridCols(if (gridCols == 2) 3 else if (gridCols == 3) 4 else 2) },
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(GlassCard)
                    ) {
                        Icon(Icons.Filled.GridView, contentDescription = "Layout", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        // Filter Bar for Albums
        if (activeTab == ExplorerTab.Albums) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(GlassCard)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    // Sort Dropdown
                    Box {
                        FilterChip(
                            selected = false,
                            onClick = { sortDropdownExpanded = true },
                            label = {
                                Text(
                                    when (sortBy) {
                                        "year" -> "Sort: Year"
                                        "artist" -> "Sort: Artist"
                                        "tracks" -> "Sort: Tracks"
                                        else -> "Sort: Name"
                                    },
                                    fontSize = 11.sp,
                                    color = TextPrimary
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(containerColor = Color(0x14FFFFFF))
                        )
                        DropdownMenu(
                            expanded = sortDropdownExpanded,
                            onDismissRequest = { sortDropdownExpanded = false },
                            modifier = Modifier.background(BgDark)
                        ) {
                            DropdownMenuItem(text = { Text("Name", color = TextPrimary) }, onClick = { viewModel.setAlbumSortBy("name"); sortDropdownExpanded = false })
                            DropdownMenuItem(text = { Text("Year", color = TextPrimary) }, onClick = { viewModel.setAlbumSortBy("year"); sortDropdownExpanded = false })
                            DropdownMenuItem(text = { Text("Artist", color = TextPrimary) }, onClick = { viewModel.setAlbumSortBy("artist"); sortDropdownExpanded = false })
                            DropdownMenuItem(text = { Text("Tracks", color = TextPrimary) }, onClick = { viewModel.setAlbumSortBy("tracks"); sortDropdownExpanded = false })
                        }
                    }

                    // Type Filter Dropdown
                    Box {
                        FilterChip(
                            selected = typeFilter != "all",
                            onClick = { typeDropdownExpanded = true },
                            label = {
                                Text(
                                    when (typeFilter) {
                                        "albums" -> "Type: Albums"
                                        "singles" -> "Type: Singles"
                                        else -> "Type: All"
                                    },
                                    fontSize = 11.sp,
                                    color = TextPrimary
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(containerColor = Color(0x14FFFFFF))
                        )
                        DropdownMenu(
                            expanded = typeDropdownExpanded,
                            onDismissRequest = { typeDropdownExpanded = false },
                            modifier = Modifier.background(BgDark)
                        ) {
                            DropdownMenuItem(text = { Text("All", color = TextPrimary) }, onClick = { viewModel.setAlbumTypeFilter("all"); typeDropdownExpanded = false })
                            DropdownMenuItem(text = { Text("Albums (2+ tracks)", color = TextPrimary) }, onClick = { viewModel.setAlbumTypeFilter("albums"); typeDropdownExpanded = false })
                            DropdownMenuItem(text = { Text("Singles/EPs (<2)", color = TextPrimary) }, onClick = { viewModel.setAlbumTypeFilter("singles"); typeDropdownExpanded = false })
                        }
                    }
                }

                Text(
                    text = "${sortedAndFilteredAlbums.size} ${if (sortedAndFilteredAlbums.size == 1) "Album" else "Albums"}",
                    fontSize = 11.sp,
                    color = TextSecondary,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        when (activeTab) {
            ExplorerTab.Menu -> {
                Column(
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    ExplorerMenuCard(
                        title = "Artists",
                        subtitle = "Browse Library by Artist",
                        icon = Icons.Filled.Person,
                        glowColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                        iconColor = MaterialTheme.colorScheme.primary,
                        onClick = { updateActiveTab(ExplorerTab.Artists) }
                    )
                    ExplorerMenuCard(
                        title = "All Albums",
                        subtitle = "${albums.size} Collections",
                        icon = Icons.Filled.Album,
                        glowColor = Color(0x258B5CF6),
                        iconColor = Color(0xFFA78BFA),
                        onClick = { updateActiveTab(ExplorerTab.Albums) }
                    )
                    ExplorerMenuCard(
                        title = "Folders",
                        subtitle = "Directory Browser",
                        icon = Icons.Filled.Folder,
                        glowColor = Color(0x2510B981),
                        iconColor = Color(0xFF34D399),
                        onClick = { updateActiveTab(ExplorerTab.Folders) }
                    )
                    ExplorerMenuCard(
                        title = "Sync Library",
                        subtitle = if (isSyncing) "Syncing tracks from server..." else "Fetch latest tracks & albums from server",
                        icon = Icons.Filled.Refresh,
                        glowColor = Color(0x25F59E0B),
                        iconColor = Color(0xFFFBBF24),
                        onClick = { if (!isSyncing) viewModel.syncLibrary() }
                    )
                }
            }

            ExplorerTab.Albums -> {
                if (sortedAndFilteredAlbums.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("No Albums Found", color = TextMuted, fontSize = 14.sp)
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(gridCols),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        itemsIndexed(sortedAndFilteredAlbums, span = { index, item ->
                            val showYearHeader = sortBy == "year" && (index == 0 || item.year != sortedAndFilteredAlbums[index - 1].year)
                            if (showYearHeader) GridItemSpan(gridCols) else GridItemSpan(1)
                        }) { index, album ->
                            val showYearHeader = sortBy == "year" && (index == 0 || album.year != sortedAndFilteredAlbums[index - 1].year)

                            Column {
                                if (showYearHeader) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = album.year.ifEmpty { "Unknown Year" },
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = MaterialTheme.colorScheme.primary,
                                            letterSpacing = 1.sp
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(1.dp)
                                                .background(Color(0x33FFFFFF))
                                        )
                                    }
                                }

                                AlbumGridCard(
                                    album = album,
                                    serverUrl = serverUrl,
                                    showArtist = gridCols < 4,
                                    onClick = { onNavigate(ScreenState.AlbumDetail(album.name, album.artist)) }
                                )
                            }
                        }
                    }
                }
            }

            ExplorerTab.Artists -> {
                ArtistBrowserScreen(
                    viewModel = viewModel,
                    onOpenArtist = { artistName ->
                        onNavigate(ScreenState.ArtistDetail(artistName))
                    }
                )
            }

            ExplorerTab.Folders -> {
                FolderBrowserScreen(viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun ExplorerMenuCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    glowColor: Color,
    iconColor: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(88.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(GlassCard)
            .clickable(onClick = onClick)
            .padding(18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(glowColor),
            contentAlignment = Alignment.Center
        ) {
            Icon(imageVector = icon, contentDescription = title, tint = iconColor, modifier = Modifier.size(26.dp))
        }
        Spacer(modifier = Modifier.width(16.dp))
        Column {
            Text(text = title, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
            Spacer(modifier = Modifier.height(2.dp))
            Text(text = subtitle, fontSize = 13.sp, color = TextSecondary)
        }
    }
}

@Composable
private fun AlbumGridCard(
    album: AlbumItem,
    serverUrl: String,
    showArtist: Boolean = true,
    onClick: () -> Unit
) {
    val artworkUrl = if (album.itemIndex >= 0 && album.playlistId.isNotEmpty()) {
        "$serverUrl/api/artwork/${album.playlistId}/${album.itemIndex}?maxWidth=800&maxHeight=800"
    } else {
        "$serverUrl/api/artwork/current?maxWidth=800&maxHeight=800"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(GlassCard)
            .clickable(onClick = onClick)
            .padding(10.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1.0f)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0x22FFFFFF)),
            contentAlignment = Alignment.Center
        ) {
            com.ruben.foocontrol.ui.components.SmartArtworkImage(
                artworkUrl = artworkUrl,
                contentDescription = album.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = album.name.ifEmpty { "Unknown Album" },
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (showArtist) {
            Text(
                text = "${album.artist.ifEmpty { "Unknown Artist" }} • ${album.trackCount} ${if (album.trackCount == 1) "track" else "tracks"}",
                fontSize = 11.sp,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

// ============================================================================
// Android Studio Previews for Real-time Visualization & Hand-Personalization
// ============================================================================

@Preview(name = "Explorer Menu Card Preview", showBackground = true, backgroundColor = 0xFF0A0A0C)
@Composable
fun ExplorerMenuCardPreview() {
    FooControlTheme {
        Box(modifier = Modifier.padding(16.dp)) {
            ExplorerMenuCard(
                title = "All Albums",
                subtitle = "18 Collections",
                icon = Icons.Filled.Album,
                glowColor = Color(0x258B5CF6),
                iconColor = Color(0xFFA78BFA),
                onClick = {}
            )
        }
    }
}

@Preview(name = "Album Grid Card Preview", showBackground = true, backgroundColor = 0xFF0A0A0C)
@Composable
fun AlbumGridCardPreview() {
    FooControlTheme {
        Box(modifier = Modifier.width(180.dp).padding(16.dp)) {
            AlbumGridCard(
                album = AlbumItem(name = "Starboy", artist = "The Weeknd", trackCount = 18),
                serverUrl = "",
                onClick = {}
            )
        }
    }
}
