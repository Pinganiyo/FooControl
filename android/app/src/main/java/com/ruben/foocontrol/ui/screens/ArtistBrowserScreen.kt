package com.ruben.foocontrol.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.ruben.foocontrol.data.model.ArtistItem
import com.ruben.foocontrol.ui.theme.*
import com.ruben.foocontrol.ui.viewmodel.PlayerViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArtistBrowserScreen(
    viewModel: PlayerViewModel,
    onOpenArtist: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var sortBy by remember { mutableStateOf("tracks") } // tracks or name
    var sortDropdownExpanded by remember { mutableStateOf(false) }

    val serverUrl by viewModel.serverUrl.collectAsState()
    val artists by viewModel.artists.collectAsState()
    val isSyncing by viewModel.isSyncing.collectAsState()

    val filteredAndSortedArtists = remember(artists, searchQuery, sortBy) {
        val filtered = if (searchQuery.isNotBlank()) {
            val query = searchQuery.lowercase()
            artists.filter { it.name.lowercase().contains(query) }
        } else {
            artists
        }
        when (sortBy) {
            "name" -> filtered.sortedBy { it.name }
            else -> filtered.sortedByDescending { it.trackCount }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        if (isSyncing) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary, modifier = Modifier.size(36.dp))
                    Spacer(modifier = Modifier.height(16.dp))
                    Text("Syncing Library...", color = TextSecondary, fontSize = 14.sp)
                }
            }
            return@Column
        }

        // Filter Bar (.filter-bar)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(GlassCard)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Search Input Row
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.Search, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                TextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search artists...", color = TextMuted, fontSize = 13.sp) },
                    singleLine = true,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            // Sort Dropdown
            Box {
                FilterChip(
                    selected = false,
                    onClick = { sortDropdownExpanded = true },
                    label = {
                        Text(
                            when (sortBy) {
                                "name" -> "Sort: Name"
                                else -> "Sort: Tracks"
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
                    DropdownMenuItem(
                        text = { Text("Tracks Count", color = TextPrimary) },
                        onClick = { sortBy = "tracks"; sortDropdownExpanded = false }
                    )
                    DropdownMenuItem(
                        text = { Text("Name", color = TextPrimary) },
                        onClick = { sortBy = "name"; sortDropdownExpanded = false }
                    )
                }
            }
        }

        // Artist Count Label (.artist-count-label)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.End
        ) {
            Text(
                text = "${filteredAndSortedArtists.size} ${if (filteredAndSortedArtists.size == 1) "artist" else "artists"}",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = TextSecondary
            )
        }

        if (filteredAndSortedArtists.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (searchQuery.isNotEmpty()) "No matching artists found" else "No Artists Found",
                    color = TextMuted,
                    fontSize = 14.sp
                )
            }
        } else {
            // Artist Grid (.album-grid.artist-grid)
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(filteredAndSortedArtists) { artist ->
                    val artworkUrl = if (artist.itemIndex >= 0 && artist.playlistId.isNotEmpty()) {
                        "$serverUrl/api/artwork/${artist.playlistId}/${artist.itemIndex}?width=300"
                    } else {
                        "$serverUrl/api/artwork/current?maxWidth=300&maxHeight=300"
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(GlassCard)
                            .clickable { onOpenArtist(artist.name) }
                            .padding(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1.0f)
                                .clip(CircleShape)
                                .background(Color(0x22FFFFFF)),
                            contentAlignment = Alignment.Center
                        ) {
                            AsyncImage(
                                model = artworkUrl,
                                contentDescription = artist.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = artist.name.ifEmpty { "Unknown Artist" },
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "${artist.trackCount} ${if (artist.trackCount == 1) "track" else "tracks"}",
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
