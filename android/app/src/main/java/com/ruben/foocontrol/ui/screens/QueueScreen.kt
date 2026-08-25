package com.ruben.foocontrol.ui.screens

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.ruben.foocontrol.data.model.ActiveItem
import com.ruben.foocontrol.data.model.TrackItem
import com.ruben.foocontrol.ui.components.SmartArtworkImage
import com.ruben.foocontrol.ui.theme.*
import com.ruben.foocontrol.ui.viewmodel.PlayerViewModel
import kotlin.math.roundToInt

@Composable
fun QueueScreen(
    viewModel: PlayerViewModel,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val playerState by viewModel.playerState.collectAsState()
    val queueItems by viewModel.queueItems.collectAsState()
    val serverUrl by viewModel.serverUrl.collectAsState()

    QueueScreenContent(
        activeItem = playerState.activeItem,
        queueItems = queueItems,
        serverUrl = serverUrl,
        isShuffle = playerState.playbackMode >= 3,
        onClose = onClose,
        onTrackClick = { viewModel.playTrack(it) },
        onMoveItem = { fromIndex, toIndex -> viewModel.moveQueueItem(fromIndex, toIndex) },
        modifier = modifier
    )
}

@Composable
fun QueueScreenContent(
    activeItem: ActiveItem = ActiveItem(),
    queueItems: List<TrackItem> = emptyList(),
    serverUrl: String = "",
    isShuffle: Boolean = false,
    onClose: () -> Unit = {},
    onTrackClick: (TrackItem) -> Unit = {},
    onMoveItem: (Int, Int) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    var localQueue by remember { mutableStateOf(queueItems) }
    var draggedInitialIndex by remember { mutableStateOf<Int?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    val density = LocalDensity.current

    LaunchedEffect(queueItems) {
        if (draggedInitialIndex == null) {
            localQueue = queueItems
        }
    }

    // Row height + spacing (approx 64.dp row + 8.dp spacing = 72.dp in Px)
    val itemHeightPx = remember(density) { with(density) { 72.dp.toPx() } }

    val totalDuration = remember(localQueue) {
        localQueue.sumOf { it.duration }
    }
    val formattedTotalDuration = remember(totalDuration) {
        val m = (totalDuration / 60).toInt()
        "${m} mins"
    }

    val currentTargetIndex = remember(draggedInitialIndex, dragOffsetY, localQueue.size, itemHeightPx) {
        draggedInitialIndex?.let { startIdx ->
            val steps = (dragOffsetY / itemHeightPx).roundToInt()
            (startIdx + steps).coerceIn(0, localQueue.size - 1)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        // Queue Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(GlassCard)
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary, modifier = Modifier.size(20.dp))
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "PLAYBACK QUEUE",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = TextPrimary,
                        letterSpacing = 1.sp
                    )
                    if (localQueue.isNotEmpty()) {
                        Text(
                            text = "${localQueue.size} tracks • $formattedTotalDuration",
                            fontSize = 11.sp,
                            color = TextSecondary
                        )
                    }
                }
            }
        }

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            if (localQueue.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 40.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isShuffle) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(GlassCard)
                                    .padding(20.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Filled.Shuffle, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                                Spacer(modifier = Modifier.width(16.dp))
                                Column {
                                    Text("Shuffle Mode Active", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                                    Text("Randomized playback from current playlist", fontSize = 12.sp, color = TextSecondary)
                                }
                            }
                        } else {
                            Text("No Upcoming Tracks in Queue", color = TextMuted, fontSize = 14.sp)
                        }
                    }
                }
            } else {
                itemsIndexed(localQueue, key = { _, track -> track.id }) { index, track ->
                    val isDragging = draggedInitialIndex == index
                    val isActive = remember(track, activeItem) {
                        (track.playlistId.isNotEmpty() && track.playlistId == activeItem.playlistId && track.itemIndex == activeItem.index) ||
                        (activeItem.title.isNotEmpty() && track.title.equals(activeItem.title, ignoreCase = true) && track.artist.equals(activeItem.artist, ignoreCase = true))
                    }

                    val artworkUrl = remember(track, serverUrl, activeItem, isActive) {
                        if (isActive && activeItem.title.isNotEmpty()) {
                            val titleHash = activeItem.title.hashCode()
                            val artistHash = activeItem.artist.hashCode()
                            if (activeItem.playlistId.isNotEmpty() && activeItem.index >= 0) {
                                "$serverUrl/api/artwork/${activeItem.playlistId}/${activeItem.index}?maxWidth=300&maxHeight=300&t=${activeItem.index}_${titleHash}_${artistHash}"
                            } else {
                                "$serverUrl/api/artwork/current?maxWidth=300&maxHeight=300&t=${activeItem.index}_${titleHash}_${artistHash}"
                            }
                        } else if (track.itemIndex >= 0 && track.playlistId.isNotEmpty()) {
                            "$serverUrl/api/artwork/${track.playlistId}/${track.itemIndex}?maxWidth=200&maxHeight=200"
                        } else null
                    }

                    val translationY = if (isDragging) {
                        dragOffsetY
                    } else if (draggedInitialIndex != null && currentTargetIndex != null) {
                        val startIdx = draggedInitialIndex!!
                        val targetIdx = currentTargetIndex
                        if (startIdx < targetIdx && index in (startIdx + 1)..targetIdx) {
                            -itemHeightPx
                        } else if (startIdx > targetIdx && index in targetIdx until startIdx) {
                            itemHeightPx
                        } else {
                            0f
                        }
                    } else {
                        0f
                    }

                    val animatedTranslationY by animateFloatAsState(
                        targetValue = translationY,
                        animationSpec = if (isDragging) snap() else spring(stiffness = Spring.StiffnessMediumLow),
                        label = "translationY"
                    )

                    QueueTrackRow(
                        displayIndex = index + 1,
                        track = track,
                        artworkUrl = artworkUrl,
                        isActive = isActive,
                        isDragging = isDragging,
                        dragOffsetY = animatedTranslationY,
                        onClick = { onTrackClick(track) },
                        onDragStart = {
                            draggedInitialIndex = index
                            dragOffsetY = 0f
                        },
                        onDragDelta = { dy ->
                            dragOffsetY += dy
                        },
                        onDragEnd = {
                            draggedInitialIndex?.let { startIdx ->
                                currentTargetIndex?.let { targetIdx ->
                                    if (startIdx != targetIdx && startIdx in localQueue.indices && targetIdx in localQueue.indices) {
                                        val mutable = localQueue.toMutableList()
                                        val movedItem = mutable.removeAt(startIdx)
                                        mutable.add(targetIdx, movedItem)
                                        localQueue = mutable.mapIndexed { idx, trk ->
                                            trk.copy(index = idx)
                                        }
                                        onMoveItem(startIdx, targetIdx)
                                    }
                                }
                            }
                            draggedInitialIndex = null
                            dragOffsetY = 0f
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun QueueTrackRow(
    displayIndex: Int,
    track: TrackItem,
    artworkUrl: String? = null,
    isActive: Boolean = false,
    isDragging: Boolean = false,
    dragOffsetY: Float = 0f,
    onClick: () -> Unit = {},
    onDragStart: () -> Unit = {},
    onDragDelta: (Float) -> Unit = {},
    onDragEnd: () -> Unit = {}
) {
    val durationFormatted = remember(track.duration) {
        val sec = track.duration
        val m = (sec / 60).toInt()
        val s = (sec % 60).toInt()
        "$m:${s.toString().padStart(2, '0')}"
    }

    val cardBg = if (isDragging) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
    } else if (isActive) {
        Color(0x333B82F6)
    } else {
        GlassCard
    }

    val cardModifier = Modifier
        .fillMaxWidth()
        .zIndex(if (isDragging) 2f else 0f)
        .graphicsLayer {
            translationY = dragOffsetY
            scaleX = if (isDragging) 1.04f else 1.0f
            scaleY = if (isDragging) 1.04f else 1.0f
            shadowElevation = if (isDragging) 16.dp.toPx() else 0f
        }
        .clip(RoundedCornerShape(14.dp))
        .then(
            if (isActive) {
                Modifier.border(
                    BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
                    RoundedCornerShape(14.dp)
                )
            } else Modifier
        )
        .background(cardBg)
        .clickable(onClick = onClick)
        .padding(horizontal = 12.dp, vertical = 10.dp)

    Row(
        modifier = cardModifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "#$displayIndex",
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = if (isActive) MaterialTheme.colorScheme.primary else TextSecondary,
            modifier = Modifier.width(28.dp)
        )
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0x22FFFFFF)),
            contentAlignment = Alignment.Center
        ) {
            SmartArtworkImage(
                artworkUrl = artworkUrl,
                contentDescription = track.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            if (isActive) {
                Text(
                    text = "NOW PLAYING",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    letterSpacing = 1.sp
                )
                Spacer(modifier = Modifier.height(2.dp))
            }
            Text(
                text = track.title.ifEmpty { "Track $displayIndex" },
                fontSize = 14.sp,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
                color = if (isActive) Color.White else TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = track.artist.ifEmpty { "Unknown Artist" },
                fontSize = 12.sp,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(text = durationFormatted, fontSize = 12.sp, color = TextMuted)
        Spacer(modifier = Modifier.width(12.dp))
        Icon(
            imageVector = Icons.Filled.DragHandle,
            contentDescription = "Drag to reorder",
            tint = if (isDragging || isActive) MaterialTheme.colorScheme.primary else TextSecondary,
            modifier = Modifier
                .size(36.dp)
                .padding(4.dp)
                .pointerInput(Unit) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = { onDragStart() },
                        onDragEnd = { onDragEnd() },
                        onDragCancel = { onDragEnd() },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            onDragDelta(dragAmount.y)
                        }
                    )
                }
        )
    }
}

// ============================================================================
// Android Studio Previews for Real-time Visualization & Hand-Personalization
// ============================================================================

@Preview(name = "Queue Track Row Preview", showBackground = true, backgroundColor = 0xFF0A0A0C)
@Composable
fun QueueTrackRowPreview() {
    FooControlTheme {
        Box(modifier = Modifier.padding(16.dp)) {
            QueueTrackRow(
                displayIndex = 1,
                track = TrackItem(title = "Instant Crush", artist = "Daft Punk ft. Julian Casablancas", duration = 337.0),
                isActive = true
            )
        }
    }
}

@Preview(name = "Queue Screen Preview", showBackground = true, backgroundColor = 0xFF0A0A0C)
@Composable
fun QueueScreenPreview() {
    FooControlTheme {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(BgDark)
        ) {
            QueueScreenContent(
                activeItem = ActiveItem(columns = listOf("Starboy", "The Weeknd")),
                queueItems = listOf(
                    TrackItem(title = "Starboy", artist = "The Weeknd", duration = 230.0),
                    TrackItem(title = "Party Monster", artist = "The Weeknd", duration = 249.0),
                    TrackItem(title = "False Alarm", artist = "The Weeknd", duration = 220.0)
                )
            )
        }
    }
}
