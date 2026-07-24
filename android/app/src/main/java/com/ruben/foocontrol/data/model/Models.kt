package com.ruben.foocontrol.data.model

import com.google.gson.annotations.SerializedName

data class ActiveItem(
    val index: Int = -1,
    val duration: Double = 0.0,
    val position: Double = 0.0,
    val columns: List<String> = emptyList(),
    val playlistId: String = ""
) {
    val title: String get() = columns.getOrNull(0) ?: "Unknown Title"
    val artist: String get() = columns.getOrNull(1) ?: "Unknown Artist"
    val album: String get() = columns.getOrNull(2) ?: ""
    val isrc: String get() = columns.getOrNull(9) ?: ""
}

data class VolumeState(
    val type: String = "db",
    val min: Double = -100.0,
    val max: Double = 0.0,
    val value: Double = 0.0,
    val isMuted: Boolean = false
)

data class PlayerState(
    val player: String = "foobar2000",
    val playbackState: String = "stopped", // playing, paused, stopped
    val activeItem: ActiveItem = ActiveItem(),
    val playbackMode: Int = 0, // 0: Default, 1: Repeat Playlist, 2: Repeat Track, 3: Shuffle
    val volume: VolumeState = VolumeState(),
    val activePlaylistId: String = "p0"
)

data class BeefwebPlayerResponse(
    val player: PlayerState? = null,
    val playbackState: String? = null,
    val activeItem: ActiveItem? = null,
    val playbackMode: Int? = null,
    val volume: VolumeState? = null
) {
    fun toPlayerState(): PlayerState {
        if (player != null) return player
        return PlayerState(
            playbackState = playbackState ?: "stopped",
            activeItem = activeItem ?: ActiveItem(),
            playbackMode = playbackMode ?: 0,
            volume = volume ?: VolumeState()
        )
    }
}

data class TrackItem(
    val id: String = "",
    val index: Int = 0,
    val title: String = "",
    val artist: String = "",
    val albumArtist: String = "",
    val album: String = "",
    val year: String = "",
    val duration: Double = 0.0,
    val trackNum: Int = 0,
    val discNum: Int = 1,
    val path: String = "",
    val playlistId: String = "",
    val itemIndex: Int = 0,
    val isUpcoming: Boolean = false,
    val isrc: String = "",
    val columns: List<String> = emptyList()
)

data class AlbumItem(
    val id: String = "",
    val name: String = "",
    val artist: String = "",
    val year: String = "",
    val trackCount: Int = 0,
    val totalDuration: Double = 0.0,
    val playlistId: String = "",
    val itemIndex: Int = 0,
    val tracks: List<TrackItem> = emptyList()
)

data class ArtistItem(
    val name: String = "",
    val albumCount: Int = 0,
    val trackCount: Int = 0,
    val playlistId: String = "",
    val itemIndex: Int = 0,
    val albums: List<AlbumItem> = emptyList()
)

data class PlaylistItem(
    val id: String = "",
    val title: String = "",
    val itemCount: Int = 0,
    val totalTime: Double = 0.0,
    val isCurrent: Boolean = false
)

data class BeefwebPlaylistsResponse(
    val playlists: List<PlaylistItem> = emptyList()
)

data class BeefwebPlaylistItemsResponse(
    val playlistItems: PlaylistItemsData = PlaylistItemsData()
)

data class PlaylistItemsData(
    val offset: Int = 0,
    val totalCount: Int = 0,
    val items: List<ActiveItem> = emptyList()
)

data class AddPlaylistItemsRequest(
    val items: List<String>,
    val index: Int? = null
)

data class PlayQueueItem(
    val playlistId: String = "",
    val itemIndex: Int = 0,
    val columns: List<String> = emptyList()
) {
    val title: String get() = columns.getOrNull(0) ?: "Unknown Title"
    val artist: String get() = columns.getOrNull(1) ?: "Unknown Artist"
    val album: String get() = columns.getOrNull(2) ?: ""
}

data class BeefwebPlayQueueResponse(
    val playQueue: List<PlayQueueItem> = emptyList()
)

data class MovePlaylistItemsRequest(
    val items: List<Int>,
    val targetIndex: Int
)

data class BrowserEntry(
    val path: String = "",
    val type: String = "directory"
)

data class BrowserEntriesResponse(
    val entries: List<BrowserEntry> = emptyList()
)
