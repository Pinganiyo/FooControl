package com.ruben.foocontrol.ui.viewmodel

import android.app.Application
import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ruben.foocontrol.data.api.BeefwebApi
import com.ruben.foocontrol.data.api.ServerDiscoveryManager
import com.ruben.foocontrol.data.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit
import androidx.palette.graphics.Palette
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.ruben.foocontrol.ui.theme.AccentBlue
import com.ruben.foocontrol.data.api.SpotifyCanvasRepository
import com.ruben.foocontrol.util.Translation
import java.io.File

sealed class ScreenState {
    object Player : ScreenState()
    object Explorer : ScreenState()
    data class AlbumDetail(val albumName: String, val artistName: String) : ScreenState()
    data class ArtistDetail(val artistName: String) : ScreenState()
    object Queue : ScreenState()
    object Search : ScreenState()
    object Settings : ScreenState()
}

class PlayerViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = application.getSharedPreferences("foocontrol_settings", Context.MODE_PRIVATE)

    private val _serverUrl = MutableStateFlow(prefs.getString("server_url", "http://192.168.1.100:8880") ?: "http://192.168.1.100:8880")
    val serverUrl: StateFlow<String> = _serverUrl.asStateFlow()

    private val _isOffline = MutableStateFlow(prefs.getBoolean("offline_mode", false))
    val isOffline: StateFlow<Boolean> = _isOffline.asStateFlow()

    private val _currentScreen = MutableStateFlow<ScreenState>(ScreenState.Player)
    val currentScreen: StateFlow<ScreenState> = _currentScreen.asStateFlow()

    private val _playerState = MutableStateFlow(PlayerState())
    val playerState: StateFlow<PlayerState> = _playerState.asStateFlow()

    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    private val _currentTime = MutableStateFlow(0.0)
    val currentTime: StateFlow<Double> = _currentTime.asStateFlow()

    private val _upcomingTrack = MutableStateFlow<TrackItem?>(null)
    val upcomingTrack: StateFlow<TrackItem?> = _upcomingTrack.asStateFlow()

    private val _albums = MutableStateFlow<List<AlbumItem>>(emptyList())
    val albums: StateFlow<List<AlbumItem>> = _albums.asStateFlow()

    private val _artists = MutableStateFlow<List<ArtistItem>>(emptyList())
    val artists: StateFlow<List<ArtistItem>> = _artists.asStateFlow()

    private val _libraryTracks = MutableStateFlow<List<TrackItem>>(emptyList())
    val libraryTracks: StateFlow<List<TrackItem>> = _libraryTracks.asStateFlow()

    private val _queueItems = MutableStateFlow<List<TrackItem>>(emptyList())
    val queueItems: StateFlow<List<TrackItem>> = _queueItems.asStateFlow()

    private val _collectionsPlaylistId = MutableStateFlow<String>("")
    val collectionsPlaylistId: StateFlow<String> = _collectionsPlaylistId.asStateFlow()

    private var cachedFooControlId: String? = null

    private val _dominantColor = MutableStateFlow<Color?>(null)
    val dominantColor: StateFlow<Color?> = _dominantColor.asStateFlow()

    private val discoveryManager = ServerDiscoveryManager(application)

    private val _isDiscovering = MutableStateFlow(false)
    val isDiscovering: StateFlow<Boolean> = _isDiscovering.asStateFlow()

    private val _discoveryStatus = MutableStateFlow("")
    val discoveryStatus: StateFlow<String> = _discoveryStatus.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _syncStatusMessage = MutableStateFlow("")
    val syncStatusMessage: StateFlow<String> = _syncStatusMessage.asStateFlow()

    private val _language = MutableStateFlow(prefs.getString("language", "en") ?: "en")
    val language: StateFlow<String> = _language.asStateFlow()

    private val _artworkQuality = MutableStateFlow(prefs.getString("artwork_quality", "800") ?: "800")
    val artworkQuality: StateFlow<String> = _artworkQuality.asStateFlow()

    private val _adaptiveColorEnabled = MutableStateFlow(prefs.getBoolean("adaptive_color_enabled", true))
    val adaptiveColorEnabled: StateFlow<Boolean> = _adaptiveColorEnabled.asStateFlow()

    // Spotify Canvas
    private val _spotifyCanvasEnabled = MutableStateFlow(prefs.getBoolean("spotify_canvas_enabled", false))
    val spotifyCanvasEnabled: StateFlow<Boolean> = _spotifyCanvasEnabled.asStateFlow()

    private val _canvasUrl = MutableStateFlow<String?>(null)
    val canvasUrl: StateFlow<String?> = _canvasUrl.asStateFlow()

    private val canvasRepository = SpotifyCanvasRepository()
    private var lastCanvasTrackKey: String = ""
    private var lastPreloadedQueueKey: String = ""
    private var isMovingItem: Boolean = false

    private val _albumSortBy = MutableStateFlow(prefs.getString("album_sort_by", "name") ?: "name")
    val albumSortBy: StateFlow<String> = _albumSortBy.asStateFlow()

    private val _albumTypeFilter = MutableStateFlow(prefs.getString("album_type_filter", "all") ?: "all")
    val albumTypeFilter: StateFlow<String> = _albumTypeFilter.asStateFlow()

    private val _albumGridCols = MutableStateFlow(prefs.getInt("album_grid_cols", 2))
    val albumGridCols: StateFlow<Int> = _albumGridCols.asStateFlow()

    private val _artistSortBy = MutableStateFlow(prefs.getString("artist_sort_by", "tracks") ?: "tracks")
    val artistSortBy: StateFlow<String> = _artistSortBy.asStateFlow()

    private val _explorerActiveTab = MutableStateFlow(prefs.getString("explorer_active_tab", "Menu") ?: "Menu")
    val explorerActiveTab: StateFlow<String> = _explorerActiveTab.asStateFlow()

    private val gson = Gson()
    private var api: BeefwebApi? = null
    private var pollingJob: Job? = null
    private var playbackTickerJob: Job? = null
    private var activePopulationId = 0

    init {
        loadCachedLibrary()
        updateApiInstance(_serverUrl.value)
        startPolling()
        
        viewModelScope.launch {
            com.ruben.foocontrol.service.MediaStateRepo.commands.collect { command ->
                when (command) {
                    com.ruben.foocontrol.service.MediaCommand.PLAY_PAUSE -> togglePlayPause()
                    com.ruben.foocontrol.service.MediaCommand.NEXT -> playNext()
                    com.ruben.foocontrol.service.MediaCommand.PREVIOUS -> playPrevious()
                }
            }
        }
    }

    fun setServerUrl(url: String) {
        var cleanUrl = url.trim()
        if (cleanUrl.endsWith("/")) {
            cleanUrl = cleanUrl.substring(0, cleanUrl.length - 1)
        }
        if (!cleanUrl.startsWith("http://") && !cleanUrl.startsWith("https://")) {
            cleanUrl = "http://$cleanUrl"
        }
        prefs.edit().putString("server_url", cleanUrl).apply()
        _serverUrl.value = cleanUrl
        updateApiInstance(cleanUrl)
        startPolling()
    }

    fun setOfflineMode(offline: Boolean) {
        prefs.edit().putBoolean("offline_mode", offline).apply()
        _isOffline.value = offline
    }

    fun navigateTo(screen: ScreenState) {
        _currentScreen.value = screen
    }

    private var playingTrackDominantColor: Color? = null

    fun setDominantColor(color: Color?) {
        _dominantColor.value = color
    }

    fun extractAndSetDominantColor(palette: Palette?, isPlayingTrack: Boolean = true) {
        if (!_adaptiveColorEnabled.value || palette == null) {
            return
        }
        val vibrant = palette.getVibrantColor(0)
        val lightVibrant = palette.getLightVibrantColor(0)
        val dominant = palette.getDominantColor(0)
        val muted = palette.getMutedColor(0)

        val candidateInts = listOf(vibrant, lightVibrant, dominant, muted).filter { it != 0 }
        val extractedColor = if (candidateInts.isNotEmpty()) {
            var selectedInt = candidateInts.first()
            for (colorInt in candidateInts) {
                val hsv = FloatArray(3)
                android.graphics.Color.colorToHSV(colorInt, hsv)
                if (hsv[2] >= 0.25f && hsv[1] >= 0.20f) {
                    selectedInt = colorInt
                    break
                }
            }
            val hsv = FloatArray(3)
            android.graphics.Color.colorToHSV(selectedInt, hsv)
            if (hsv[2] < 0.40f) {
                hsv[2] = 0.55f
                selectedInt = android.graphics.Color.HSVToColor(hsv)
            }
            if (hsv[1] < 0.25f && hsv[2] > 0.3f) {
                hsv[1] = 0.45f
                selectedInt = android.graphics.Color.HSVToColor(hsv)
            }
            Color(selectedInt)
        } else {
            Color(palette.getDominantColor(0xFF3B82F6.toInt()))
        }

        if (isPlayingTrack) {
            playingTrackDominantColor = extractedColor
        }
        _dominantColor.value = extractedColor
    }

    fun restoreCurrentTrackDominantColor() {
        if (_adaptiveColorEnabled.value) {
            _dominantColor.value = playingTrackDominantColor
        }
    }

    fun setLanguage(lang: String) {
        prefs.edit().putString("language", lang).apply()
        _language.value = lang
    }

    fun setArtworkQuality(quality: String) {
        prefs.edit().putString("artwork_quality", quality).apply()
        _artworkQuality.value = quality
    }

    fun setAdaptiveColorEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("adaptive_color_enabled", enabled).apply()
        _adaptiveColorEnabled.value = enabled
        if (!enabled) {
            _dominantColor.value = null
        }
    }

    fun setAlbumSortBy(sort: String) {
        prefs.edit().putString("album_sort_by", sort).apply()
        _albumSortBy.value = sort
    }

    fun setAlbumTypeFilter(filter: String) {
        prefs.edit().putString("album_type_filter", filter).apply()
        _albumTypeFilter.value = filter
    }

    fun setAlbumGridCols(cols: Int) {
        prefs.edit().putInt("album_grid_cols", cols).apply()
        _albumGridCols.value = cols
    }

    fun setArtistSortBy(sort: String) {
        prefs.edit().putString("artist_sort_by", sort).apply()
        _artistSortBy.value = sort
    }

    fun setExplorerActiveTab(tab: String) {
        prefs.edit().putString("explorer_active_tab", tab).apply()
        _explorerActiveTab.value = tab
    }

    fun t(key: String): String {
        return Translation.get(key, _language.value)
    }

    private fun loadCachedLibrary() {
        try {
            val albumsJson = prefs.getString("cached_albums", null)
            val artistsJson = prefs.getString("cached_artists", null)
            val tracksJson = prefs.getString("cached_tracks", null)
            val queueJson = prefs.getString("cached_queue", null)

            if (albumsJson != null && artistsJson != null && tracksJson != null) {
                val albumsType = object : TypeToken<List<AlbumItem>>() {}.type
                val artistsType = object : TypeToken<List<ArtistItem>>() {}.type
                val tracksType = object : TypeToken<List<TrackItem>>() {}.type

                _albums.value = gson.fromJson(albumsJson, albumsType) ?: emptyList()
                _artists.value = gson.fromJson(artistsJson, artistsType) ?: emptyList()
                _libraryTracks.value = gson.fromJson(tracksJson, tracksType) ?: emptyList()
            }
            if (queueJson != null) {
                val tracksType = object : TypeToken<List<TrackItem>>() {}.type
                _queueItems.value = gson.fromJson(queueJson, tracksType) ?: emptyList()
            }
        } catch (e: Exception) {
            // Ignore corrupted cache
        }
    }

    private fun saveCachedLibrary() {
        saveCachedLibrary(_albums.value, _artists.value, _libraryTracks.value)
        try {
            prefs.edit().putString("cached_queue", gson.toJson(_queueItems.value)).apply()
        } catch (e: Exception) { }
    }

    private fun saveCachedLibrary(albums: List<AlbumItem>, artists: List<ArtistItem>, tracks: List<TrackItem>) {
        try {
            prefs.edit()
                .putString("cached_albums", gson.toJson(albums))
                .putString("cached_artists", gson.toJson(artists))
                .putString("cached_tracks", gson.toJson(tracks))
                .apply()
        } catch (e: Exception) {
            // Ignore serialization exceptions if out of memory
        }
    }

    private fun updateApiInstance(url: String) {
        try {
            var validUrl = url
            if (!validUrl.endsWith("/")) validUrl = "$validUrl/"
            val retrofit = Retrofit.Builder()
                .baseUrl(validUrl)
                .addConverterFactory(GsonConverterFactory.create())
                .build()
            api = retrofit.create(BeefwebApi::class.java)
        } catch (e: Exception) {
            api = null
        }
    }

    private fun updatePlaybackPosition(newState: PlayerState) {
        _currentTime.value = newState.activeItem.position
        if (newState.playbackState == "playing") {
            if (playbackTickerJob?.isActive != true) {
                playbackTickerJob = viewModelScope.launch(Dispatchers.Main) {
                    val intervalMs = 100L
                    while (isActive && _playerState.value.playbackState == "playing") {
                        delay(intervalMs)
                        val dur = _playerState.value.activeItem.duration
                        if (dur > 0) {
                            val nextTime = _currentTime.value + (intervalMs / 1000.0)
                            _currentTime.value = nextTime.coerceAtMost(dur)
                        }
                    }
                }
            }
        } else {
            playbackTickerJob?.cancel()
            playbackTickerJob = null
        }
    }

    private fun startPolling() {
        pollingJob?.cancel()
        if (_isOffline.value) return
        pollingJob = viewModelScope.launch(Dispatchers.IO) {
            while (isActive) {
                try {
                    val response = api?.getPlayerState()
                    if (response != null && response.isSuccessful && response.body() != null) {
                        _isConnected.value = true
                        val newState = response.body()!!.toPlayerState()
                        _playerState.value = newState
                        updatePlaybackPosition(newState)

                        val artworkUrl = "${_serverUrl.value}/api/artwork/${newState.activeItem.playlistId}/${newState.activeItem.index}"
                        com.ruben.foocontrol.service.MediaStateRepo.updateState(
                            com.ruben.foocontrol.service.MediaPlaybackState(
                                title = newState.activeItem.title,
                                artist = newState.activeItem.artist,
                                album = newState.activeItem.album,
                                durationMs = (newState.activeItem.duration * 1000).toLong(),
                                positionMs = (newState.activeItem.position * 1000).toLong(),
                                isPlaying = newState.playbackState == "playing",
                                artworkUrl = artworkUrl
                            )
                        )

                        // Fetch Spotify Canvas when the track changes (skip blank/unknown titles)
                        val title = newState.activeItem.title.trim()
                        val artist = newState.activeItem.artist.trim()
                        val isInvalidTrack = title.isBlank() ||
                                title.equals("Unknown Title", ignoreCase = true) ||
                                title.equals("No track playing", ignoreCase = true) ||
                                artist.equals("Unknown Artist", ignoreCase = true)

                        val trackKey = "$title||$artist"
                        if (_spotifyCanvasEnabled.value && !isInvalidTrack && trackKey != lastCanvasTrackKey) {
                            lastCanvasTrackKey = trackKey
                            _canvasUrl.value = null
                            launch {
                                android.util.Log.d("FooControlCanvas", "Track changed to '$title'. Fetching Canvas...")
                                val url = canvasRepository.fetchCanvasUrl(
                                    title = newState.activeItem.title,
                                    artist = newState.activeItem.artist,
                                    isrc = newState.activeItem.isrc
                                )
                                _canvasUrl.value = url
                                if (url != null) {
                                    android.util.Log.d("FooControlCanvas", "Loaded Canvas URL for active track: $url")
                                } else {
                                    android.util.Log.d("FooControlCanvas", "No Canvas available for active track '${newState.activeItem.title}'")
                                }

                                // Prefetch Canvas for next (+1) and next-next (+2) tracks in queue
                                val activeIdx = newState.activeItem.index
                                listOf(1, 2).forEach { offset ->
                                    val upcomingTrack = _queueItems.value.find { it.index == activeIdx + offset }
                                    if (upcomingTrack != null && upcomingTrack.title.isNotBlank()) {
                                        launch {
                                            android.util.Log.d("FooControlCanvas", "Prefetching Canvas (+$offset) in queue: '${upcomingTrack.title}' by '${upcomingTrack.artist}'")
                                            canvasRepository.fetchCanvasUrl(
                                                title = upcomingTrack.title,
                                                artist = upcomingTrack.artist
                                            )
                                        }
                                    }
                                }
                            }
                        } else if (!_spotifyCanvasEnabled.value && _canvasUrl.value != null) {
                            _canvasUrl.value = null
                            lastCanvasTrackKey = ""
                        }
                    } else {
                        _isConnected.value = false
                    }
                } catch (e: Exception) {
                    _isConnected.value = false
                }
                syncPlayQueueInternal()
                kotlinx.coroutines.delay(1000)
            }
        }
    }

    fun setSpotifyCanvasEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("spotify_canvas_enabled", enabled).apply()
        _spotifyCanvasEnabled.value = enabled
        if (!enabled) {
            _canvasUrl.value = null
            lastCanvasTrackKey = ""
        } else {
            // Automatically trigger ISRC Canvas preloading for all library tracks with ISRCs
            lastCanvasTrackKey = ""
            lastPreloadedQueueKey = ""
            preloadAllIsrcCanvases()
            viewModelScope.launch(Dispatchers.IO) {
                syncPlayQueueInternal()
            }
        }
    }

    fun preloadTopArtistsCanvases() {
        triggerCanvasPreloadForTopArtists()
    }

    private fun preloadAllIsrcCanvases() {
        if (!_spotifyCanvasEnabled.value) return
        val tracksWithIsrc = _libraryTracks.value.filter { it.isrc.isNotBlank() }
        if (tracksWithIsrc.isEmpty()) return

        viewModelScope.launch(Dispatchers.IO) {
            android.util.Log.d("FooControlCanvas", "Starting background ISRC Canvas preload for ${tracksWithIsrc.size} library tracks with ISRCs...")
            tracksWithIsrc.forEach { trk ->
                canvasRepository.fetchCanvasUrl(
                    title = trk.title,
                    artist = trk.artist,
                    isrc = trk.isrc
                )
            }
            android.util.Log.d("FooControlCanvas", "Finished background ISRC Canvas preloading.")
        }
    }

    private suspend fun syncPlayQueueInternal() {
        if (isMovingItem || _isOffline.value || api == null) return
        try {
            val plRes = api?.getPlaylists()
            val playlists = plRes?.body()?.playlists ?: emptyList()
            if (playlists.isEmpty()) return

            val fooControlPlaylist = playlists.find { it.title.equals("FooControl", ignoreCase = true) }
                ?: playlists.find { it.isCurrent }
                ?: playlists.firstOrNull()

            if (fooControlPlaylist != null) {
                val activeId = fooControlPlaylist.id
                cachedFooControlId = activeId
                val itemsRes = api?.getPlaylistItems(activeId, "0:2000", "%title%,%artist%,%album%,%date%,%length_seconds%,%tracknumber%,%discnumber%,%path%,%album artist%,%isrc%")
                val rawItems = itemsRes?.body()?.playlistItems?.items ?: emptyList()
                val pathCounts = mutableMapOf<String, Int>()

                val trackList = rawItems.mapIndexed { idx, item ->
                    val cols = item.columns
                    val title = cols.getOrNull(0) ?: "Unknown Title"
                    val artist = cols.getOrNull(1) ?: "Unknown Artist"
                    val rawAlbum = cols.getOrNull(2) ?: "Unknown Album"
                    val rawDate = cols.getOrNull(3) ?: ""
                    val year = if (rawDate.length >= 4) rawDate.substring(0, 4) else rawDate
                    val lengthSec = cols.getOrNull(4)?.toDoubleOrNull() ?: 0.0
                    val trackNum = parseTrackNumber(cols.getOrNull(5), 0)
                    val rawDiscNum = parseDiscNumber(cols.getOrNull(6), 1)
                    val path = cols.getOrNull(7) ?: ""
                    val albumArtist = cols.getOrNull(8) ?: ""
                    val isrc = cols.getOrNull(9) ?: ""

                    val (album, discNum) = normalizeAlbumTitleAndDisc(rawAlbum, rawDiscNum)
                    
                    val stableKeyBase = if (path.isNotBlank()) {
                        path
                    } else if (isrc.isNotBlank()) {
                        isrc
                    } else {
                        "${title}_${artist}_${lengthSec}"
                    }
                    
                    val count = pathCounts[stableKeyBase] ?: 0
                    pathCounts[stableKeyBase] = count + 1
                    
                    val stableId = "${activeId}_${stableKeyBase.hashCode()}_${count}"

                    TrackItem(
                        id = stableId,
                        index = idx,
                        title = title,
                        artist = artist,
                        albumArtist = albumArtist,
                        album = album,
                        year = year,
                        duration = lengthSec,
                        trackNum = trackNum,
                        discNum = discNum,
                        path = path,
                        playlistId = activeId,
                        itemIndex = idx,
                        isrc = isrc,
                        columns = cols
                    )
                }
                _queueItems.value = trackList

                val activeIdx = _playerState.value.activeItem.index
                val nextTrk = trackList.find { it.index == activeIdx + 1 } ?: trackList.firstOrNull()
                _upcomingTrack.value = nextTrk?.copy(isUpcoming = true)
                saveCachedLibrary()
            }
        } catch (e: Exception) { }
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val currentList = _queueItems.value.toMutableList()
        if (fromIndex !in currentList.indices || toIndex !in currentList.indices || fromIndex == toIndex) return

        val item = currentList.removeAt(fromIndex)
        currentList.add(toIndex, item)

        val updatedList = currentList.mapIndexed { idx, trk ->
            trk.copy(index = idx) // Leave itemIndex as original to prevent Coil cache poisoning
        }
        _queueItems.value = updatedList
        isMovingItem = true

        viewModelScope.launch(Dispatchers.IO) {
            try {
                val fallbackId = cachedFooControlId ?: ""
                val plId = if (item.playlistId.isNotEmpty()) item.playlistId else fallbackId
                if (plId.isNotEmpty()) {
                    val beefwebTargetIndex = if (fromIndex < toIndex) toIndex + 1 else toIndex
                    val res = api?.movePlaylistItems(
                        plId,
                        MovePlaylistItemsRequest(items = listOf(fromIndex), targetIndex = beefwebTargetIndex)
                    )
                    android.util.Log.d("FooControl", "movePlaylistItems from=$fromIndex to=$toIndex plId=$plId target=$beefwebTargetIndex code=${res?.code()}")
                    if (res == null || !res.isSuccessful) {
                        android.util.Log.e("FooControl", "movePlaylistItems failed: ${res?.errorBody()?.string()}")
                    }
                }
            } catch (e: Exception) {
                android.util.Log.e("FooControl", "movePlaylistItems exception: ${e.message}")
            } finally {
                kotlinx.coroutines.delay(800) // Give Foobar2000 time to apply the state before resuming sync
                isMovingItem = false
                syncPlayQueueInternal()
            }
        }
    }

    private fun triggerCanvasPreloadForTopArtists() {
        if (!_spotifyCanvasEnabled.value) return

        val sourceTracks = if (_libraryTracks.value.isNotEmpty()) _libraryTracks.value else _queueItems.value
        if (sourceTracks.isEmpty()) return

        // Extract primary artist for each track to accurately rank artists by downloaded track count
        val topArtists = sourceTracks
            .mapNotNull { trk ->
                SpotifyCanvasRepository.splitArtistNames(trk.artist).firstOrNull()
            }
            .groupBy { it }
            .mapValues { it.value.size }
            .entries
            .sortedByDescending { it.value }
            .map { it.key }
            .filter { it.isNotBlank() && it != "-" }
            .take(15)

        viewModelScope.launch(Dispatchers.IO) {
            android.util.Log.d("FooControlCanvas", "Triggering artist Canvas preloading for top artists by downloaded track count: $topArtists")
            canvasRepository.preloadArtistCanvases(topArtists)
        }
    }

    fun fetchPlayQueue() {
        viewModelScope.launch(Dispatchers.IO) {
            syncPlayQueueInternal()
        }
    }

    fun syncLibrary() {
        viewModelScope.launch(Dispatchers.IO) {
            syncLibraryInternal()
        }
    }

    fun deepSyncLibrary(customRoots: List<String> = emptyList(), onProgress: ((String) -> Unit)? = null) {
        if (_isOffline.value || api == null || _isSyncing.value) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                _isSyncing.value = true
                val notifyProgress: (String) -> Unit = { msg ->
                    _syncStatusMessage.value = msg
                    onProgress?.invoke(msg)
                }
                notifyProgress("Preparing Sync Playlist...")
                
                val plRes = api?.getPlaylists()
                val playlists = plRes?.body()?.playlists ?: emptyList()
                var syncPL = playlists.find { it.title.equals("FooControl_Collections", ignoreCase = true) }
                    ?: playlists.find { it.title.contains("FooControl_Collections", ignoreCase = true) }

                val plId = if (syncPL != null) {
                    val id = syncPL.id
                    try {
                        api?.deletePlaylistItemsAll(id)
                    } catch (e: Exception) {
                        api?.clearPlaylist(id)
                    }
                    id
                } else {
                    val createRes = api?.createPlaylist(mapOf("title" to "FooControl_Collections"))
                    createRes?.body()?.id ?: return@launch
                }
                _collectionsPlaylistId.value = plId

                notifyProgress("Scanning Folders...")
                val rootsToAdd = if (customRoots.isNotEmpty()) {
                    customRoots
                } else {
                    val rootsRes = api?.getBrowserEntries("")
                    val roots = rootsRes?.body()?.entries ?: emptyList()
                    val detected = roots.map { it.path }.filter { it.isNotEmpty() }
                    if (detected.isNotEmpty()) detected else listOf("file://C:/Music")
                }

                val addRes = api?.addPlaylistItems(plId, AddPlaylistItemsRequest(items = rootsToAdd))
                if (addRes != null && addRes.code() == 403) {
                    notifyProgress("Error: Folder access denied in foobar2000 Beefweb preferences!")
                    _isSyncing.value = false
                    return@launch
                }

                var lastCount = -1
                var stabilityCounter = 0
                notifyProgress("Syncing: finding tracks...")

                for (i in 0 until 600) {
                    kotlinx.coroutines.delay(1000)
                    val statRes = api?.getPlaylists()
                    val statData = statRes?.body()?.playlists ?: emptyList()
                    val currentPL = statData.find { it.id == plId }
                    val count = currentPL?.itemCount ?: 0

                    if (count > 0 && count == lastCount) {
                        stabilityCounter++
                        if (stabilityCounter >= 10) break
                    } else {
                        stabilityCounter = 0
                        lastCount = count
                        notifyProgress("Syncing: found $count tracks...")
                    }
                }

                notifyProgress("Saving to Cache...")
                syncLibraryInternal(force = true)
                notifyProgress("Deep Sync Complete!")
            } catch (e: Exception) {
                _syncStatusMessage.value = "Deep Sync Failed: ${e.message}"
                onProgress?.invoke("Deep Sync Failed: ${e.message}")
                _isSyncing.value = false
            }
        }
    }

    private suspend fun syncLibraryInternal(force: Boolean = false) {
        if (_isOffline.value || api == null) return
        if (!force && _isSyncing.value) return
        try {
            _isSyncing.value = true
            val plRes = api?.getPlaylists()
            val playlists = plRes?.body()?.playlists ?: emptyList()
            if (playlists.isEmpty()) {
                _isSyncing.value = false
                return
            }

            val collectionsPlaylist = playlists.find { it.title.equals("FooControl_Collections", ignoreCase = true) }
                ?: playlists.find { it.title.contains("FooControl_Collections", ignoreCase = true) }
                ?: playlists.find { it.isCurrent }
                ?: playlists.firstOrNull()

            if (collectionsPlaylist == null) {
                _isSyncing.value = false
                return
            }
            val plId = collectionsPlaylist.id
            _collectionsPlaylistId.value = plId

            val itemsRes = api?.getPlaylistItems(plId, "0:5000", "%title%,%artist%,%album%,%date%,%length_seconds%,%tracknumber%,%discnumber%,%path%,%album artist%")
            val rawItems = itemsRes?.body()?.playlistItems?.items ?: emptyList()

            processLibraryItems(plId, rawItems)
            syncPlayQueueInternal()
        } catch (e: Exception) {
            // Ignore on error
        } finally {
            _isSyncing.value = false
        }
    }

    private fun processLibraryItems(plId: String, rawItems: List<com.ruben.foocontrol.data.model.ActiveItem>) {
        val pathCounts = mutableMapOf<String, Int>()
        val trackList = rawItems.mapIndexed { idx, item ->
            val cols = item.columns
            val title = cols.getOrNull(0) ?: "Track ${idx + 1}"
            val artist = cols.getOrNull(1) ?: "Unknown Artist"
            val rawAlbum = cols.getOrNull(2) ?: "Unknown Album"
            val rawDate = cols.getOrNull(3) ?: ""
            val year = if (rawDate.length >= 4) rawDate.substring(0, 4) else rawDate
            val duration = cols.getOrNull(4)?.toDoubleOrNull() ?: 0.0
            val trackNum = parseTrackNumber(cols.getOrNull(5), 0)
            val rawDiscNum = parseDiscNumber(cols.getOrNull(6), 1)
            val path = cols.getOrNull(7) ?: ""
            val albumArtist = cols.getOrNull(8) ?: ""

            val (album, discNum) = normalizeAlbumTitleAndDisc(rawAlbum, rawDiscNum)
            val stableKeyBase = if (path.isNotBlank()) path else "${title}_${artist}_${duration}"
            val count = pathCounts[stableKeyBase] ?: 0
            pathCounts[stableKeyBase] = count + 1
            
            val stableId = "$plId-${stableKeyBase.hashCode()}_${count}"

            TrackItem(
                id = stableId,
                index = idx,
                title = title,
                artist = artist,
                albumArtist = albumArtist,
                album = album,
                year = year,
                duration = duration,
                trackNum = trackNum,
                discNum = discNum,
                path = path,
                playlistId = plId,
                itemIndex = idx,
                columns = cols
            )
        }

        _libraryTracks.value = trackList

        val albumGroups = trackList.groupBy { track ->
            val cleanAlbumName = track.album.trim().ifEmpty { "Unknown Album" }
            val effectiveArtist = getEffectiveAlbumArtist(track.albumArtist, track.artist)
            Pair(cleanAlbumName.lowercase(), effectiveArtist.lowercase())
        }

        val albumList = albumGroups.map { (_, groupTracks) ->
            val first = groupTracks.first()
            val cleanAlbumName = first.album.trim().ifEmpty { "Unknown Album" }

            val primaryArtist = groupTracks
                .map { getEffectiveAlbumArtist(it.albumArtist, it.artist) }
                .groupBy { it }
                .mapValues { it.value.size }
                .maxByOrNull { it.value }?.key ?: first.artist.ifEmpty { "Unknown Artist" }

            val albumYear = groupTracks.map { it.year }.firstOrNull { it.isNotBlank() } ?: ""

            AlbumItem(
                id = "${cleanAlbumName.lowercase()}-${primaryArtist.lowercase()}",
                name = cleanAlbumName,
                artist = primaryArtist,
                year = albumYear,
                trackCount = groupTracks.size,
                totalDuration = groupTracks.sumOf { it.duration },
                playlistId = plId,
                itemIndex = first.itemIndex,
                tracks = groupTracks.sortedWith(compareBy<TrackItem> { it.discNum }.thenBy { it.trackNum }.thenBy { it.index })
            )
        }.sortedBy { it.name }
        _albums.value = albumList

        val artistMap = mutableMapOf<String, MutableList<AlbumItem>>()
        for (album in albumList) {
            val splitNames = album.artist.split(",", "\\", ";")
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            val names = if (splitNames.isNotEmpty()) splitNames else listOf(album.artist.ifEmpty { "Unknown Artist" })
            for (artistName in names) {
                artistMap.getOrPut(artistName) { mutableListOf() }.add(album)
            }
        }

        val artistList = artistMap.map { (artistName, groupAlbums) ->
            val firstAlbum = groupAlbums.first()
            ArtistItem(
                name = artistName,
                albumCount = groupAlbums.size,
                trackCount = groupAlbums.sumOf { it.trackCount },
                playlistId = plId,
                itemIndex = firstAlbum.itemIndex,
                albums = groupAlbums
            )
        }.sortedBy { it.name }
        _artists.value = artistList
        saveCachedLibrary(albumList, artistList, trackList)
    }

    fun togglePlayPause() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                api?.playPause()
            } catch (e: Exception) { }
        }
    }

    fun playNext() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                api?.playNext()
            } catch (e: Exception) { }
        }
    }

    fun playPrevious() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                api?.playPrevious()
            } catch (e: Exception) { }
        }
    }

    fun seekTo(seconds: Double) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                api?.setPosition(mapOf("position" to seconds))
                _currentTime.value = seconds
            } catch (e: Exception) { }
        }
    }

    fun setVolume(volumeDb: Double) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                api?.setVolume(mapOf("volume" to volumeDb))
            } catch (e: Exception) { }
        }
    }

    fun setPlaybackMode(mode: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                api?.setPlaybackMode(mapOf("playbackMode" to mode))
            } catch (e: Exception) { }
        }
    }

    fun playTrack(itemIndex: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val fooControlId = getOrCreatePlaylist()
                api?.playPlaylistItem(fooControlId, itemIndex)
                syncPlayQueueInternal()
            } catch (e: Exception) { }
        }
    }

    /**
     * Technical helper matching beefweb.js 1:1:
     * Clears FooControl playlist, adds the FIRST track, starts playback INSTANTLY at index 0,
     * and asynchronously populates the remaining tracks in the background.
     */
    fun playTracksInOrder(tracks: List<TrackItem>) {
        if (tracks.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val plId = getOrCreatePlaylist()
                api?.clearPlaylist(plId)

                val paths = tracks.map { it.path }.filter { it.isNotEmpty() }
                if (paths.isEmpty()) return@launch

                // 1. Add FIRST track and start playing FAST (instant 0ms playback)
                api?.addPlaylistItems(plId, AddPlaylistItemsRequest(items = listOf(paths[0])))
                setPlaybackMode(0)

                // 2. Play item 0 immediately
                api?.playPlaylistItem(plId, 0)
                try { api?.setCurrentPlaylist(plId) } catch (e: Exception) {}

                syncPlayQueueInternal()

                // 3. Add the rest in background without blocking UI
                if (paths.size > 1) {
                    val opId = ++activePopulationId
                    for (i in 1 until paths.size) {
                        if (opId != activePopulationId) break
                        try {
                            api?.addPlaylistItems(plId, AddPlaylistItemsRequest(items = listOf(paths[i])))
                        } catch (e: Exception) { }
                    }
                    syncPlayQueueInternal()
                }
            } catch (e: Exception) { }
        }
    }

    /**
     * Shuffles a list of tracks but keeps the chosen target track at index 0.
     * Matches playContextShuffled in beefweb.js 1:1.
     */
    fun playContextShuffled(tracks: List<TrackItem>, targetTrack: TrackItem) {
        if (tracks.isEmpty()) return
        val foundIndex = tracks.indexOfFirst {
            it == targetTrack ||
            (it.id.isNotEmpty() && it.id == targetTrack.id) ||
            (it.path.isNotEmpty() && it.path.equals(targetTrack.path, ignoreCase = true)) ||
            (it.title.equals(targetTrack.title, ignoreCase = true) && it.trackNum == targetTrack.trackNum) ||
            it.title.equals(targetTrack.title, ignoreCase = true)
        }
        val startIndex = if (foundIndex >= 0) foundIndex else 0

        val firstTrack = tracks[startIndex]
        val others = tracks.filterIndexed { i, _ -> i != startIndex }.shuffled()
        val finalOrder = listOf(firstTrack) + others
        playTracksInOrder(finalOrder)
    }

    /**
     * Plays an album starting at targetTrack while preserving natural album track order in the playlist.
     * Fast-loads targetTrack first to start playback instantly in <5ms, then inserts preceding tracks
     * before it at index 0 and appends succeeding tracks after it in the background.
     */
    fun playTrackFromList(tracks: List<TrackItem>, targetTrack: TrackItem) {
        if (tracks.isEmpty()) return
        val foundIndex = tracks.indexOfFirst {
            it == targetTrack ||
            (it.id.isNotEmpty() && it.id == targetTrack.id) ||
            (it.path.isNotEmpty() && it.path.equals(targetTrack.path, ignoreCase = true)) ||
            (it.title.equals(targetTrack.title, ignoreCase = true) && it.trackNum == targetTrack.trackNum) ||
            it.title.equals(targetTrack.title, ignoreCase = true)
        }
        val startIndex = if (foundIndex >= 0) foundIndex else 0

        viewModelScope.launch(Dispatchers.IO) {
            try {
                val plId = getOrCreatePlaylist()
                api?.clearPlaylist(plId)

                val paths = tracks.map { it.path }.filter { it.isNotEmpty() }
                if (paths.isEmpty()) return@launch

                val targetPath = paths.getOrNull(startIndex) ?: paths[0]

                // 1. Add target track (paths[startIndex]) first and start playing INSTANTLY (0ms playback)
                api?.addPlaylistItems(plId, AddPlaylistItemsRequest(items = listOf(targetPath)))
                setPlaybackMode(0)

                // 2. Play item 0 immediately (targetTrack starts playing in <5ms!)
                api?.playPlaylistItem(plId, 0)
                try { api?.setCurrentPlaylist(plId) } catch (e: Exception) {}

                syncPlayQueueInternal()

                // 3. Background population: insert preceding tracks at index 0, append succeeding tracks at end
                val opId = ++activePopulationId

                // Insert preceding tracks (0..startIndex - 1) before targetTrack at index 0
                if (startIndex > 0) {
                    val prevPaths = paths.subList(0, startIndex)
                    if (opId == activePopulationId && prevPaths.isNotEmpty()) {
                        try {
                            api?.addPlaylistItems(plId, AddPlaylistItemsRequest(items = prevPaths, index = 0))
                        } catch (e: Exception) {}
                    }
                }

                // Append succeeding tracks (startIndex + 1..end) after targetTrack at end
                if (startIndex < paths.size - 1) {
                    val nextPaths = paths.subList(startIndex + 1, paths.size)
                    if (opId == activePopulationId && nextPaths.isNotEmpty()) {
                        try {
                            api?.addPlaylistItems(plId, AddPlaylistItemsRequest(items = nextPaths))
                        } catch (e: Exception) {}
                    }
                }

                syncPlayQueueInternal()
            } catch (e: Exception) { }
        }
    }

    fun playTrack(track: TrackItem) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val fooControlId = getOrCreatePlaylist()
                if (track.playlistId == fooControlId && track.itemIndex >= 0) {
                    api?.playPlaylistItem(fooControlId, track.itemIndex)
                    syncPlayQueueInternal()
                    return@launch
                }

                // Find parent album containing this track
                val parentAlbum = _albums.value.find { album ->
                    album.tracks.any { it.path == track.path || (it.title == track.title && it.artist == track.artist) }
                }

                val tracksToPlay = parentAlbum?.tracks ?: listOf(track)
                playTrackFromList(tracksToPlay, track)
            } catch (e: Exception) { }
        }
    }

    fun playAlbum(album: AlbumItem) {
        if (album.tracks.isNotEmpty()) {
            playTracksInOrder(album.tracks)
        }
    }

    suspend fun getOrCreatePlaylist(): String {
        val cached = cachedFooControlId
        if (cached != null) return cached

        return try {
            val res = api?.getPlaylists()
            val playlists = res?.body()?.playlists ?: emptyList()
            val existing = playlists.find { it.title.equals("FooControl", ignoreCase = true) }
            if (existing != null) {
                cachedFooControlId = existing.id
                return existing.id
            }

            val createRes = api?.createPlaylist(mapOf("title" to "FooControl"))
            val newId = createRes?.body()?.id ?: "p0"
            cachedFooControlId = newId
            newId
        } catch (e: Exception) {
            "p0"
        }
    }

    fun playAlbumShuffled(tracks: List<TrackItem>) {
        if (tracks.isEmpty()) return
        playTracksInOrder(tracks.shuffled())
    }

    fun autoDiscoverServer() {
        viewModelScope.launch(Dispatchers.IO) {
            _isDiscovering.value = true
            _discoveryStatus.value = "Scanning local Wi-Fi network..."
            val discoveredUrl = discoveryManager.discoverServer(
                onProgress = { status ->
                    _discoveryStatus.value = status
                }
            )

            if (discoveredUrl != null) {
                _discoveryStatus.value = "Found server: $discoveredUrl"
                setServerUrl(discoveredUrl)
            } else {
                _discoveryStatus.value = "No Foobar2000 server found on local network"
            }
            _isDiscovering.value = false
        }
    }

    fun addToQueue(track: TrackItem) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val plId = getOrCreatePlaylist()
                if (track.path.isNotEmpty()) {
                    api?.addPlaylistItems(plId, AddPlaylistItemsRequest(items = listOf(track.path)))
                } else {
                    api?.addToPlayQueue(mapOf("playlistIndex" to plId, "itemIndex" to track.itemIndex))
                }
                syncPlayQueueInternal()
            } catch (e: Exception) { }
        }
    }

    fun queueNext(track: TrackItem) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val plId = getOrCreatePlaylist()
                val activeIndex = _playerState.value.activeItem.index
                val insertIndex = if (activeIndex >= 0) activeIndex + 1 else null

                if (track.path.isNotEmpty()) {
                    api?.addPlaylistItems(
                        plId,
                        AddPlaylistItemsRequest(items = listOf(track.path), index = insertIndex)
                    )
                } else if (track.playlistId.isNotEmpty() && track.itemIndex >= 0) {
                    api?.addToPlayQueue(mapOf("playlistIndex" to track.playlistId, "itemIndex" to track.itemIndex, "addToTop" to true))
                }
                syncPlayQueueInternal()
            } catch (e: Exception) { }
        }
    }

    fun playContextShuffled(track: TrackItem) {
        val parentAlbum = _albums.value.find { album ->
            album.tracks.any { it.path == track.path || (it.title == track.title && it.artist == track.artist) }
        }
        val albumTracks = parentAlbum?.tracks ?: emptyList()
        if (albumTracks.isNotEmpty()) {
            playContextShuffled(albumTracks, track)
        } else {
            playTracksInOrder(listOf(track))
        }
    }

    fun addTracksToPlaylist(tracks: List<TrackItem>) {
        if (tracks.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val plId = getOrCreatePlaylist()
                val paths = tracks.map { it.path }.filter { it.isNotEmpty() }
                if (paths.isNotEmpty()) {
                    api?.addPlaylistItems(plId, AddPlaylistItemsRequest(items = paths))
                }
                syncPlayQueueInternal()
            } catch (e: Exception) { }
        }
    }

    private fun getEffectiveAlbumArtist(rawAlbumArtist: String, rawArtist: String): String {
        val cleanAlbumArtist = rawAlbumArtist.trim()
        if (cleanAlbumArtist.isNotEmpty() && !cleanAlbumArtist.equals("Various Artists", ignoreCase = true)) {
            return extractPrimaryArtist(cleanAlbumArtist)
        }

        val cleanArtist = rawArtist.trim()
        if (cleanArtist.isEmpty()) return "Unknown Artist"

        if (cleanAlbumArtist.equals("Various Artists", ignoreCase = true)) {
            return "Various Artists"
        }

        return extractPrimaryArtist(cleanArtist)
    }

    private fun extractPrimaryArtist(artistStr: String): String {
        val trimmed = artistStr.trim()
        if (trimmed.isEmpty()) return "Unknown Artist"

        val lower = trimmed.lowercase()
        val delimiters = listOf(
            " feat. ", " ft. ", " featuring ", " (feat. ", " (ft. ", " (featuring ",
            " with ", " & ", ", "
        )

        var firstCut = trimmed
        for (delim in delimiters) {
            val idx = lower.indexOf(delim)
            if (idx > 0) {
                val candidate = trimmed.substring(0, idx).trim()
                if (candidate.isNotEmpty()) {
                    firstCut = candidate
                    break
                }
            }
        }
        return firstCut.trim().trim('(', ')', '[', ']', ';')
    }

    private fun normalizeAlbumTitleAndDisc(rawAlbum: String, rawDiscNum: Int): Pair<String, Int> {
        var album = rawAlbum.trim()
        if (album.isEmpty()) return Pair("Unknown Album", rawDiscNum)

        var detectedDiscNum = if (rawDiscNum > 0) rawDiscNum else 1

        val discRegexes = listOf(
            Regex("""(?i)[\s\(\[\-_,]+(?:disc|cd|disk)[\s\._]*([0-9]+)[\s\)\\]*$"""),
            Regex("""(?i)[\s\(\[\-_,]+(?:vol|volume)[\s\._]*([0-9]+)[\s\)\\]*$""")
        )

        for (regex in discRegexes) {
            val match = regex.find(album)
            if (match != null) {
                val discVal = match.groupValues.getOrNull(1)?.toIntOrNull()
                if (discVal != null && discVal > 0) {
                    detectedDiscNum = discVal
                }
                album = album.substring(0, match.range.first).trim()
                break
            }
        }

        if (album.endsWith("()") || album.endsWith("[]")) {
            album = album.substring(0, album.length - 2).trim()
        }

        return Pair(album.ifEmpty { rawAlbum.trim() }, detectedDiscNum)
    }

    private fun parseTrackNumber(rawTrack: Any?, default: Int = 0): Int {
        if (rawTrack == null) return default
        if (rawTrack is Int) return rawTrack
        val str = rawTrack.toString().trim()
        if (str.isEmpty()) return default

        str.toIntOrNull()?.let { return it }

        if (str.contains("/")) {
            val firstPart = str.substringBefore("/").trim()
            firstPart.toIntOrNull()?.let { return it }
            val digits = firstPart.takeWhile { it.isDigit() }
            if (digits.isNotEmpty()) {
                digits.toIntOrNull()?.let { return it }
            }
        }

        if (str.contains(" of ", ignoreCase = true)) {
            val parts = str.split(Regex("""(?i)\s+of\s+"""))
            val firstPart = parts.firstOrNull()?.trim() ?: ""
            firstPart.toIntOrNull()?.let { return it }
            val digits = firstPart.takeWhile { it.isDigit() }
            if (digits.isNotEmpty()) {
                digits.toIntOrNull()?.let { return it }
            }
        }

        val digitsOnly = Regex("""\d+""").find(str)?.value
        if (!digitsOnly.isNullOrEmpty()) {
            digitsOnly.toIntOrNull()?.let { return it }
        }

        return default
    }

    private fun parseDiscNumber(rawDisc: Any?, default: Int = 1): Int {
        if (rawDisc == null) return default
        if (rawDisc is Int) return rawDisc
        val str = rawDisc.toString().trim()
        if (str.isEmpty()) return default

        str.toIntOrNull()?.let { return it }

        if (str.contains("/")) {
            val firstPart = str.substringBefore("/").trim()
            firstPart.toIntOrNull()?.let { return it }
            val digits = firstPart.takeWhile { it.isDigit() }
            if (digits.isNotEmpty()) {
                digits.toIntOrNull()?.let { return it }
            }
        }

        val digitsOnly = Regex("""\d+""").find(str)?.value
        if (!digitsOnly.isNullOrEmpty()) {
            digitsOnly.toIntOrNull()?.let { return it }
        }

        return default
    }

}
