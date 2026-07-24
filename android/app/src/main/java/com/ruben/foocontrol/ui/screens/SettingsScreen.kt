package com.ruben.foocontrol.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.MusicVideo
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ruben.foocontrol.ui.theme.*
import com.ruben.foocontrol.ui.viewmodel.PlayerViewModel
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    viewModel: PlayerViewModel,
    modifier: Modifier = Modifier
) {
    val serverUrl by viewModel.serverUrl.collectAsState()
    val isOffline by viewModel.isOffline.collectAsState()
    val isConnected by viewModel.isConnected.collectAsState()
    val isDiscovering by viewModel.isDiscovering.collectAsState()
    val discoveryStatus by viewModel.discoveryStatus.collectAsState()
    val playerState by viewModel.playerState.collectAsState()
    val syncStatusMessage by viewModel.syncStatusMessage.collectAsState()

    val adaptiveColorEnabled by viewModel.adaptiveColorEnabled.collectAsState()
    val artworkQuality by viewModel.artworkQuality.collectAsState()
    val language by viewModel.language.collectAsState()
    val spotifyCanvasEnabled by viewModel.spotifyCanvasEnabled.collectAsState()

    SettingsScreenContent(
        serverUrl = serverUrl,
        isOffline = isOffline,
        isConnected = isConnected,
        isDiscovering = isDiscovering,
        discoveryStatus = discoveryStatus,
        volumeDb = playerState.volume.value,
        syncStatusMessage = syncStatusMessage,
        adaptiveColorEnabled = adaptiveColorEnabled,
        artworkQuality = artworkQuality,
        language = language,
        spotifyCanvasEnabled = spotifyCanvasEnabled,
        onServerUrlChange = { viewModel.setServerUrl(it) },
        onOfflineToggle = { viewModel.setOfflineMode(it) },
        onAdaptiveColorToggle = { viewModel.setAdaptiveColorEnabled(it) },
        onArtworkQualityChange = { viewModel.setArtworkQuality(it) },
        onLanguageChange = { viewModel.setLanguage(it) },
        onVolumeChange = { viewModel.setVolume(it) },
        onSyncLibrary = { viewModel.syncLibrary() },
        onDiscoverServers = { viewModel.autoDiscoverServer() },
        onDeepSyncLibrary = { paths, callback -> viewModel.deepSyncLibrary(paths, callback) },
        onSpotifyCanvasToggle = { viewModel.setSpotifyCanvasEnabled(it) },
        onPreloadTopArtistsCanvases = { viewModel.preloadTopArtistsCanvases() },
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreenContent(
    serverUrl: String = "http://192.168.1.50:8880",
    isOffline: Boolean = false,
    isConnected: Boolean = true,
    isDiscovering: Boolean = false,
    discoveryStatus: String = "",
    volumeDb: Double = 0.0,
    syncStatusMessage: String = "",
    adaptiveColorEnabled: Boolean = true,
    artworkQuality: String = "800",
    language: String = "en",
    spotifyCanvasEnabled: Boolean = false,
    onServerUrlChange: (String) -> Unit = {},
    onOfflineToggle: (Boolean) -> Unit = {},
    onAdaptiveColorToggle: (Boolean) -> Unit = {},
    onArtworkQualityChange: (String) -> Unit = {},
    onLanguageChange: (String) -> Unit = {},
    onVolumeChange: (Double) -> Unit = {},
    onSyncLibrary: () -> Unit = {},
    onDiscoverServers: () -> Unit = {},
    onDeepSyncLibrary: (List<String>, (String) -> Unit) -> Unit = { _, _ -> },
    onSpotifyCanvasToggle: (Boolean) -> Unit = {},
    onPreloadTopArtistsCanvases: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var urlInput by remember(serverUrl) { mutableStateOf(serverUrl) }
    var qualityDropdownExpanded by remember { mutableStateOf(false) }
    var langDropdownExpanded by remember { mutableStateOf(false) }

    var isResyncing by remember { mutableStateOf(false) }
    var resyncMessage by remember { mutableStateOf("") }
    var successMessage by remember { mutableStateOf("") }
    var showDeepSyncDialog by remember { mutableStateOf(false) }
    var deepSyncPathsInput by remember { mutableStateOf("") }

    if (showDeepSyncDialog) {
        AlertDialog(
            onDismissRequest = { showDeepSyncDialog = false },
            containerColor = BgDark,
            title = { Text("Deep Search Collection", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 18.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Deletes all songs in FooControl_Collections and scans folder paths on the server. Enter paths one per line (or leave blank to auto-detect root entries):",
                        color = TextSecondary,
                        fontSize = 13.sp,
                        lineHeight = 17.sp
                    )
                    OutlinedTextField(
                        value = deepSyncPathsInput,
                        onValueChange = { deepSyncPathsInput = it },
                        modifier = Modifier.fillMaxWidth().height(120.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = GlassBorder,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        ),
                        placeholder = { Text("file://C:/Music\nfile://D:/Lossless", color = TextMuted) }
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val paths = deepSyncPathsInput.split("\n").map { it.trim() }.filter { it.isNotEmpty() }
                        isResyncing = true
                        onDeepSyncLibrary(paths) { msg ->
                            resyncMessage = msg
                        }
                        showDeepSyncDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    Text("Start Deep Scan", color = BgDark, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeepSyncDialog = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }

    // Volume percentage calculation
    val volumePercentage = remember(volumeDb) {
        val normalized = max(0.0, -(volumeDb)) / 60.0
        val pct = 100.0 * (1.0 - min(1.0, normalized.pow(0.25)))
        pct.roundToInt().coerceIn(0, 100)
    }
    var sliderValue by remember(volumePercentage) { mutableStateOf(volumePercentage.toFloat()) }
    val scrollState = rememberScrollState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Section 1: Customization
        SettingsSectionCard(title = "Customization") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Adaptive UI Colors", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                    Text("Extract theme accents from current artwork", fontSize = 12.sp, color = TextSecondary)
                }
                Switch(
                    checked = adaptiveColorEnabled,
                    onCheckedChange = onAdaptiveColorToggle,
                    colors = SwitchDefaults.colors(checkedThumbColor = MaterialTheme.colorScheme.primary, checkedTrackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
                )
            }
        }

        // Section 2: Playback Control
        SettingsSectionCard(title = "Playback Control") {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Default Volume Curve", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                    }
                    Text("${sliderValue.roundToInt()}% (${String.format("%.1f", volumeDb)} dB)", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                }
                Spacer(modifier = Modifier.height(6.dp))
                Slider(
                    value = sliderValue,
                    onValueChange = { sliderValue = it },
                    onValueChangeFinished = {
                        val pct = sliderValue / 100.0
                        val newDb = if (pct <= 0.0) -100.0 else -60.0 * (1.0 - pct).pow(4.0)
                        onVolumeChange(newDb)
                    },
                    valueRange = 0f..100f,
                    colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.primary, activeTrackColor = MaterialTheme.colorScheme.primary)
                )
                Text("Applies logarithmic acoustic volume scaling for smoother control across foobar2000 output.", fontSize = 11.sp, color = TextMuted)
            }
        }

        // Section 3: Storage & Cache
        SettingsSectionCard(title = "Storage & Cache") {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Artwork Quality", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = TextPrimary)

                    Box {
                        FilterChip(
                            selected = false,
                            onClick = { qualityDropdownExpanded = true },
                            label = { Text("${artworkQuality}px", color = TextPrimary, fontSize = 13.sp) },
                            colors = FilterChipDefaults.filterChipColors(containerColor = Color(0x14FFFFFF))
                        )
                        DropdownMenu(
                            expanded = qualityDropdownExpanded,
                            onDismissRequest = { qualityDropdownExpanded = false },
                            modifier = Modifier.background(BgDark)
                        ) {
                            listOf("540", "800", "1080", "1200", "max").forEach { q ->
                                DropdownMenuItem(
                                    text = { Text(if (q == "max") "Original (Max)" else "${q}px Resolution", color = TextPrimary) },
                                    onClick = { onArtworkQualityChange(q); qualityDropdownExpanded = false }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Section 4: Connection & Network Settings
        SettingsSectionCard(title = "Server Connection") {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(if (isOffline) AccentAmber else if (isConnected) AccentGreen else AccentRed)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isOffline) "Offline Mode" else if (isConnected) "Connected to foobar2000" else "Disconnected",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                    }
                    Switch(
                        checked = isOffline,
                        onCheckedChange = onOfflineToggle,
                        colors = SwitchDefaults.colors(checkedThumbColor = AccentAmber, checkedTrackColor = AccentAmber.copy(alpha = 0.3f))
                    )
                }

                OutlinedTextField(
                    value = urlInput,
                    onValueChange = {
                        urlInput = it
                        onServerUrlChange(it)
                    },
                    label = { Text("Beefweb Server URL", color = TextSecondary) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = GlassBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onDiscoverServers,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0x22FFFFFF)),
                        modifier = Modifier.weight(1f)
                    ) {
                        if (isDiscovering) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                        } else {
                            Icon(Icons.Filled.Search, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Text(if (isDiscovering) "Scanning..." else "Scan Network", color = TextPrimary, fontWeight = FontWeight.Bold)
                    }
                }

                if (discoveryStatus.isNotEmpty()) {
                    Text(text = discoveryStatus, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                }
            }
        }

        // Section 5: Spotify Canvas
        SettingsSectionCard(title = "Spotify Canvas") {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.MusicVideo, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text("Enable Spotify Canvas", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                            Text("Show looping video behind the player", fontSize = 12.sp, color = TextSecondary)
                        }
                    }
                    Switch(
                        checked = spotifyCanvasEnabled,
                        onCheckedChange = onSpotifyCanvasToggle,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MaterialTheme.colorScheme.primary,
                            checkedTrackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
                        )
                    )
                }

        if (spotifyCanvasEnabled) {
                    Text(
                        "Automatically pre-fetches Canvas videos for all tracks with ISRC tags.",
                        fontSize = 12.sp,
                        color = TextSecondary
                    )
                    Button(
                        onClick = onPreloadTopArtistsCanvases,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp)
                    ) {
                        Icon(Icons.Filled.MusicVideo, contentDescription = null, tint = BgDark, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Preload Top Artists Canvases", color = BgDark, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(GlassCard)
            .padding(18.dp)
    ) {
        Text(
            text = title,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            color = TextPrimary,
            modifier = Modifier.padding(bottom = 12.dp)
        )
        content()
    }
}

// ============================================================================
// Android Studio Previews for Real-time Visualization & Hand-Personalization
// ============================================================================

@Preview(name = "Settings Section Card Preview", showBackground = true, backgroundColor = 0xFF0A0A0C)
@Composable
fun SettingsSectionCardPreview() {
    FooControlTheme {
        Box(modifier = Modifier.padding(16.dp)) {
            SettingsSectionCard(title = "Customization") {
                Text("Adaptive UI Colors Enabled", color = TextPrimary, fontSize = 14.sp)
            }
        }
    }
}

@Preview(name = "Settings Screen Preview", showBackground = true, backgroundColor = 0xFF0A0A0C)
@Composable
fun SettingsScreenPreview() {
    FooControlTheme {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(BgDark)
        ) {
            SettingsScreenContent(
                serverUrl = "http://192.168.1.50:8880",
                isConnected = true,
                volumeDb = -12.5
            )
        }
    }
}
