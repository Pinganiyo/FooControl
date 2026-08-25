package com.ruben.foocontrol.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.palette.graphics.Palette
import coil.imageLoader
import coil.request.ImageRequest
import com.ruben.foocontrol.ui.components.BottomNav
import com.ruben.foocontrol.ui.components.DynamicBackground
import com.ruben.foocontrol.ui.screens.*
import androidx.compose.ui.tooling.preview.Preview
import com.ruben.foocontrol.ui.theme.BgDark
import com.ruben.foocontrol.ui.theme.FooControlTheme
import com.ruben.foocontrol.ui.viewmodel.PlayerViewModel
import com.ruben.foocontrol.ui.viewmodel.ScreenState

@Composable
fun FooControlApp(
    viewModel: PlayerViewModel = viewModel()
) {
    val currentScreen by viewModel.currentScreen.collectAsState()
    val dominantColor by viewModel.dominantColor.collectAsState()
    val playerState by viewModel.playerState.collectAsState()
    val serverUrl by viewModel.serverUrl.collectAsState()
    val adaptiveColorEnabled by viewModel.adaptiveColorEnabled.collectAsState()
    val context = LocalContext.current

    val activeItem = playerState?.activeItem
    val artworkUrl = remember(activeItem, serverUrl) {
        if (activeItem != null && activeItem.title.isNotEmpty() && activeItem.title != "Unknown Title") {
            val titleHash = activeItem.title.hashCode()
            val artistHash = activeItem.artist.hashCode()
            if (activeItem.playlistId.isNotEmpty() && activeItem.index >= 0) {
                "$serverUrl/api/artwork/${activeItem.playlistId}/${activeItem.index}?maxWidth=800&maxHeight=800&t=${activeItem.index}_${titleHash}_${artistHash}"
            } else {
                "$serverUrl/api/artwork/current?maxWidth=800&maxHeight=800&t=${activeItem.index}_${titleHash}_${artistHash}"
            }
        } else null
    }

    LaunchedEffect(artworkUrl, adaptiveColorEnabled) {
        if (adaptiveColorEnabled && artworkUrl != null) {
            try {
                val request = ImageRequest.Builder(context)
                    .data(artworkUrl)
                    .allowHardware(false)
                    .build()
                val result = context.imageLoader.execute(request)
                val drawable = result.drawable
                if (drawable is android.graphics.drawable.BitmapDrawable) {
                    Palette.from(drawable.bitmap).generate { palette ->
                        viewModel.extractAndSetDominantColor(palette)
                    }
                }
            } catch (e: Exception) {
                // Ignore network errors during background color extraction
            }
        } else if (!adaptiveColorEnabled || artworkUrl == null) {
            viewModel.setDominantColor(null)
        }
    }

    FooControlTheme(dominantColor = dominantColor) {
        DynamicBackground(dominantColor = dominantColor) {
            Box(modifier = Modifier.fillMaxSize()) {
                Scaffold(
                    containerColor = Color.Transparent,
                    bottomBar = {
                        BottomNav(
                            currentScreen = currentScreen,
                            onNavigate = { viewModel.navigateTo(it) }
                        )
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        when (val screen = currentScreen) {
                            is ScreenState.Player -> PlayerScreen(viewModel = viewModel, onNavigate = { viewModel.navigateTo(it) })
                            is ScreenState.Explorer -> ExplorerScreen(viewModel = viewModel, onNavigate = { viewModel.navigateTo(it) })
                            is ScreenState.AlbumDetail -> AlbumViewScreen(
                                viewModel = viewModel,
                                albumName = screen.albumName,
                                artistName = screen.artistName,
                                onClose = { viewModel.navigateTo(ScreenState.Explorer) }
                            )
                            is ScreenState.ArtistDetail -> AlbumViewScreen(
                                viewModel = viewModel,
                                albumName = "Discography",
                                artistName = screen.artistName,
                                onClose = { viewModel.navigateTo(ScreenState.Explorer) }
                            )
                            is ScreenState.Queue -> QueueScreen(viewModel = viewModel, onClose = { viewModel.navigateTo(ScreenState.Player) })
                            is ScreenState.Search -> SearchScreen(viewModel = viewModel)
                            is ScreenState.Settings -> SettingsScreen(viewModel = viewModel)
                        }
                    }
                }

                // Status Bar Gradient Overlay
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .background(
                            brush = Brush.verticalGradient(
                                colors = listOf(BgDark, Color.Transparent)
                            )
                        )
                )
            }
        }
    }
}

@Preview(name = "Main App Shell Preview", showBackground = true, backgroundColor = 0xFF0A0A0C)
@Composable
fun FooControlAppPreview() {
    FooControlTheme {
        DynamicBackground {
            Scaffold(
                containerColor = Color.Transparent,
                bottomBar = {
                    BottomNav(
                        currentScreen = ScreenState.Player,
                        onNavigate = {}
                    )
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    PlayerScreenContent(
                        title = "Starboy",
                        artist = "The Weeknd ft. Daft Punk",
                        album = "Starboy",
                        isPlaying = true
                    )
                }
            }
        }
    }
}
