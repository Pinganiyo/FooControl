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
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ruben.foocontrol.ui.theme.*
import com.ruben.foocontrol.ui.viewmodel.PlayerViewModel
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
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

    var urlInput by remember(serverUrl) { mutableStateOf(serverUrl) }
    val adaptiveColorEnabled by viewModel.adaptiveColorEnabled.collectAsState()
    val artworkQuality by viewModel.artworkQuality.collectAsState()
    var qualityDropdownExpanded by remember { mutableStateOf(false) }
    val language by viewModel.language.collectAsState()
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
                        viewModel.deepSyncLibrary(paths) { msg ->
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

    // Volume percentage from curve: dB = -60 * (1 - pct/100)^4
    val volumeDb = playerState.volume.value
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
        // Section 1: Customization (.settings-section)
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
                    onCheckedChange = { viewModel.setAdaptiveColorEnabled(it) },
                    colors = SwitchDefaults.colors(checkedThumbColor = MaterialTheme.colorScheme.primary, checkedTrackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
                )
            }
        }

        // Section 2: Playback Control (.settings-section)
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
                        viewModel.setVolume(newDb)
                    },
                    valueRange = 0f..100f,
                    colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.primary, activeTrackColor = MaterialTheme.colorScheme.primary)
                )
                Text("Applies logarithmic acoustic volume scaling for smoother control across foobar2000 output.", fontSize = 11.sp, color = TextMuted)
            }
        }

        // Section 3: Storage Quality (.settings-section)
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
                                    onClick = { viewModel.setArtworkQuality(q); qualityDropdownExpanded = false }
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = GlassBorder)

                OutlinedButton(
                    onClick = {
                        isResyncing = true
                        resyncMessage = "Clearing old cache & pre-caching album covers..."
                        viewModel.syncLibrary()
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.CloudDownload, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Pre-cache All Artwork", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                }

                HorizontalDivider(color = GlassBorder)

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    OutlinedButton(
                        onClick = { showDeepSyncDialog = true },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFF87171)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, tint = Color(0xFFF87171), modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Deep Sync Complete Collection", color = Color(0xFFF87171), fontWeight = FontWeight.SemiBold)
                    }
                    Text(
                        "Deletes all songs in FooControl_Collections and searches through the whole server collection to re-populate from scratch.",
                        fontSize = 11.sp,
                        color = TextMuted,
                        lineHeight = 14.sp
                    )
                }

                if (syncStatusMessage.isNotEmpty() || resyncMessage.isNotEmpty()) {
                    Text(
                        text = if (syncStatusMessage.isNotEmpty()) syncStatusMessage else resyncMessage,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // Section 4: Regional (.settings-section)
        SettingsSectionCard(title = "Regional & Language") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Display Language", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                    Text("Choose UI translation", fontSize = 12.sp, color = TextSecondary)
                }
                Box {
                    FilterChip(
                        selected = false,
                        onClick = { langDropdownExpanded = true },
                        label = { Text(if (language == "en") "English (US)" else "Español", color = TextPrimary, fontSize = 13.sp) },
                        colors = FilterChipDefaults.filterChipColors(containerColor = Color(0x14FFFFFF))
                    )
                    DropdownMenu(
                        expanded = langDropdownExpanded,
                        onDismissRequest = { langDropdownExpanded = false },
                        modifier = Modifier.background(BgDark)
                    ) {
                        DropdownMenuItem(text = { Text("English (US)", color = TextPrimary) }, onClick = { viewModel.setLanguage("en"); langDropdownExpanded = false })
                        DropdownMenuItem(text = { Text("Español", color = TextPrimary) }, onClick = { viewModel.setLanguage("es"); langDropdownExpanded = false })
                    }
                }
            }
        }

        // Section 5: Server Connection (.settings-section)
        SettingsSectionCard(title = "Foobar2000 Connection") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Beefweb API URL", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TextSecondary)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (isConnected) Color(0xFF10B981) else Color(0xEFEF4444))
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isConnected) "● Connected" else "● Disconnected",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isConnected) Color(0xFF34D399) else Color(0xFFF87171)
                        )
                    }
                }

                TextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    placeholder = { Text("http://192.168.1.XX:8880", color = TextMuted) },
                    singleLine = true,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color(0x14FFFFFF),
                        unfocusedContainerColor = Color(0x14FFFFFF),
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                )

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            viewModel.setServerUrl(urlInput)
                            successMessage = "Server settings saved successfully!"
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(44.dp)
                    ) {
                        Text("Save Settings", color = Color.White, fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        onClick = { viewModel.autoDiscoverServer() },
                        enabled = !isDiscovering,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(44.dp)
                    ) {
                        if (isDiscovering) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), color = MaterialTheme.colorScheme.primary, strokeWidth = 2.dp)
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
