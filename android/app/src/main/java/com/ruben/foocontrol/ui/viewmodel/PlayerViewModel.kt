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
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit
import androidx.palette.graphics.Palette
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.ruben.foocontrol.ui.theme.AccentBlue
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

    private val _language = MutableStateFlow(prefs.getString("language", "en") ?: "en")
    val language: StateFlow<String> = _language.asStateFlow()

    private val _artworkQuality = MutableStateFlow(prefs.getString("artwork_quality", "800") ?: "800")
    val artworkQuality: StateFlow<String> = _artworkQuality.asStateFlow()

    private val _adaptiveColorEnabled = MutableStateFlow(prefs.getBoolean("adaptive_color_enabled", true))
    val adaptiveColorEnabled: StateFlow<Boolean> = _adaptiveColorEnabled.asStateFlow()

    private val gson = Gson()
    private var api: BeefwebApi? = null
    private var pollingJob: Job? = null
    private var activePopulationId = 0

    init {
        loadCachedLibrary()
        updateApiInstance(_serverUrl.value)
        startPolling()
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

    fun setDominantColor(color: Color?) {
        _dominantColor.value = color
    }

    fun extractAndSetDominantColor(palette: Palette?) {
        if (!_adaptiveColorEnabled.value || palette == null) {
            return
        }
        val vibrant = palette.getVibrantColor(0)
        val lightVibrant = palette.getLightVibrantColor(0)
        val dominant = palette.getDominantColor(0)
        val muted = palette.getMutedColor(0)

        val candidateInts = listOf(vibrant, lightVibrant, dominant, muted).filter { it != 0 }
        if (candidateInts.isNotEmpty()) {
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
            _dominantColor.value = Color(selectedInt)
        } else {
            val fallbackDom = palette.getDominantColor(0xFF3B82F6.toInt())
            _dominantColor.value = Color(fallbackDom)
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

    private fun updateApiInstance(baseUrl: String) {
        try {
        prefs.edit().putString("adaptive_color_enabled", enabled.toString()).apply()
    }

    fun setOfflineMode(offline: Boolean) {
        _isOffline.value = offline
        prefs.edit().putBoolean("offline_mode", offline).apply()
        if (!offline) {
            startPolling()
            syncLibrary()
            fetchPlayQueue()
        } else {
            pollingJob?.cancel()
            _isConnected.value = false
        }
    }

    fun autoDiscoverServer() {
        if (_isDiscovering.value) return
        _isDiscovering.value = true
        _discoveryStatus.value = "Scanning local networks..."
        viewModelScope.launch(Dispatchers.IO) {
            discoveryManager.discoverServer(port = 8880, timeoutMs = 250) { foundUrl ->
                if (foundUrl != null) {
                    _discoveryStatus.value = "Found server at $foundUrl"
                    setServerUrl(foundUrl)
                } else {
                    _discoveryStatus.value = "No foobar2000 server found on local network."
                }
                _isDiscovering.value = false
            }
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
                        if (newState.playbackState == "playing") {
                            _currentTime.value = newState.activeItem.duration * 0.5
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

    private suspend fun syncPlayQueueInternal() {
        if (_isOffline.value || api == null) return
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
                val itemsRes = api?.getPlaylistItems(activeId, "0:2000", "%title%,%artist%,%album%,%length_seconds%,%tracknumber%,%discnumber%,%path%")
                val rawItems = itemsRes?.body()?.playlistItems?.items ?: emptyList()

                val trackList = rawItems.mapIndexed { idx, item ->
                    val cols = item.columns
                    val title = cols.getOrNull(0) ?: "Unknown Title"
                    val artist = cols.getOrNull(1) ?: "Unknown Artist"
                    val album = cols.getOrNull(2) ?: "Unknown Album"
                    val lengthSec = cols.getOrNull(3)?.toDoubleOrNull() ?: 0.0
                    val trackNum = cols.getOrNull(4)?.toIntOrNull() ?: (idx + 1)
                    val discNum = cols.getOrNull(5)?.toIntOrNull() ?: 1
                    val path = cols.getOrNull(6) ?: ""

                    TrackItem(
                        id = "${activeId}_${idx}",
                        index = idx,
                        title = title,
                        artist = artist,
                        album = album,
                        duration = lengthSec,
                        trackNum = trackNum,
                        discNum = discNum,
                        path = path,
                        playlistId = activeId,
                        itemIndex = idx,
                        columns = cols
                    )
                }
                _queueItems.value = trackList
                saveCachedLibrary()
            }
        } catch (e: Exception) { }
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

            val itemsRes = api?.getPlaylistItems(plId, "0:5000", "%title%,%artist%,%album%,%length_seconds%,%tracknumber%,%discnumber%,%path%")
            val rawItems = itemsRes?.body()?.playlistItems?.items ?: emptyList()

            val trackList = rawItems.mapIndexed { idx, item ->
                val cols = item.columns
                val title = cols.getOrNull(0) ?: "Track ${idx + 1}"
                val artist = cols.getOrNull(1) ?: "Unknown Artist"
                val album = cols.getOrNull(2) ?: "Unknown Album"
                val duration = cols.getOrNull(3)?.toDoubleOrNull() ?: 0.0
                val trackNum = cols.getOrNull(4)?.toIntOrNull() ?: (idx + 1)
                val discNum = cols.getOrNull(5)?.toIntOrNull() ?: 1
                val path = cols.getOrNull(6) ?: ""

                TrackItem(
                    id = "$plId-$idx",
                    index = idx,
                    title = title,
                    artist = artist,
                    album = album,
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

            val albumGroups = trackList.groupBy { Pair(it.album, it.artist) }
            val albumList = albumGroups.map { (key, groupTracks) ->
                val first = groupTracks.first()
                AlbumItem(
                    id = "${key.first}-${key.second}",
                    name = key.first.ifEmpty { "Unknown Album" },
                    artist = key.second.ifEmpty { "Unknown Artist" },
                    year = "",
                    trackCount = groupTracks.size,
                    totalDuration = groupTracks.sumOf { it.duration },
                    playlistId = plId,
                    itemIndex = first.itemIndex,
                    tracks = groupTracks.sortedBy { it.trackNum }
                )
            }.sortedBy { it.name }
            _albums.value = albumList

            val artistGroups = albumList.groupBy { it.artist }
            val artistList = artistGroups.map { (artistName, groupAlbums) ->
                val firstAlbum = groupAlbums.first()
                ArtistItem(
                    name = artistName.ifEmpty { "Unknown Artist" },
                    albumCount = groupAlbums.size,
                    trackCount = groupAlbums.sumOf { it.trackCount },
                    playlistId = plId,
                    itemIndex = firstAlbum.itemIndex,
                    albums = groupAlbums
                )
            }.sortedBy { it.name }
            _artists.value = artistList
            saveCachedLibrary(albumList, artistList, trackList)
            syncPlayQueueInternal()
        } catch (e: Exception) {
            // Ignore on error
        } finally {
            _isSyncing.value = false
        }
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

    fun playTrack(track: TrackItem) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val fooControlId = getOrCreatePlaylist()
                if (track.playlistId == fooControlId) {
                    api?.playPlaylistItem(fooControlId, track.itemIndex)
                } else {
                    playTracksInOrder(listOf(track))
                }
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

    fun playTracksInOrder(tracks: List<TrackItem>) {
        if (tracks.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val plId = getOrCreatePlaylist()
                api?.clearPlaylist(plId)

                val paths = tracks.map { it.path }.filter { it.isNotEmpty() }
                if (paths.isEmpty()) return@launch

                api?.addPlaylistItems(plId, AddPlaylistItemsRequest(items = listOf(paths[0])))
                setPlaybackMode(0)
                api?.playPlaylistItem(plId, 0)

                if (paths.size > 1) {
                    val popId = ++activePopulationId
                    for (i in 1 until paths.size) {
                        if (popId != activePopulationId) break
                        api?.addPlaylistItems(plId, AddPlaylistItemsRequest(items = listOf(paths[i])))
                    }
                }
                syncPlayQueueInternal()
            } catch (e: Exception) { }
        }
    }

    fun playAlbumShuffled(tracks: List<TrackItem>) {
        val shuffled = tracks.toMutableList()
        shuffled.shuffle()
        playTracksInOrder(shuffled)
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
                if (track.path.isNotEmpty()) {
                    api?.addPlaylistItems(plId, AddPlaylistItemsRequest(items = listOf(track.path)))
                } else {
                    api?.addToPlayQueue(mapOf("playlistIndex" to plId, "itemIndex" to track.itemIndex, "addToTop" to true))
                }
                syncPlayQueueInternal()
            } catch (e: Exception) { }
        }
    }

    fun playContextShuffled(tracks: List<TrackItem>, startIndex: Int) {
        if (tracks.isEmpty()) return
        val firstTrack = tracks.getOrNull(startIndex) ?: tracks.first()
        val others = tracks.filterIndexed { index, _ -> index != startIndex }.toMutableList()
        others.shuffle()
        val finalList = listOf(firstTrack) + others
        playTracksInOrder(finalList)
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

    fun moveQueueItem(sourceIndex: Int, targetIndex: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val plId = getOrCreatePlaylist()
                api?.movePlaylistItems(plId, MovePlaylistItemsRequest(items = listOf(sourceIndex), targetIndex = targetIndex))
                syncPlayQueueInternal()
            } catch (e: Exception) { }
        }
    }

    private suspend fun fetchPlayQueue() {
        try {
            syncPlayQueueInternal()
            val qRes = api?.getPlayQueue()
            val qList = qRes?.body()?.playQueue ?: emptyList()
            if (qList.isNotEmpty()) {
                val firstQ = qList.first()
                _upcomingTrack.value = TrackItem(
                    title = firstQ.title,
                    artist = firstQ.artist,
                    album = firstQ.album,
                    isUpcoming = true
                )
            } else {
                val activeIdx = _playerState.value.activeItem.index
                val nextTrk = _queueItems.value.find { it.index == activeIdx + 1 }
                _upcomingTrack.value = nextTrk?.copy(isUpcoming = true)
            }
        } catch (e: Exception) { }
    }

    private suspend fun syncPlayQueueInternal() {
        try {
            val fooControlId = getOrCreatePlaylist()
            val itemsRes = api?.getPlaylistItems(fooControlId, "0:1000", "%title%,%artist%,%album%,%length_seconds%,%tracknumber%,%discnumber%,%path%")
            val rawItems = itemsRes?.body()?.playlistItems?.items ?: emptyList()
            val qTracks = rawItems.mapIndexed { idx, item ->
                val cols = item.columns
                val title = cols.getOrNull(0) ?: "Track ${idx + 1}"
                val artist = cols.getOrNull(1) ?: "Unknown Artist"
                val album = cols.getOrNull(2) ?: "Unknown Album"
                val duration = cols.getOrNull(3)?.toDoubleOrNull() ?: 0.0
                val trackNum = cols.getOrNull(4)?.toIntOrNull() ?: (idx + 1)
                val discNum = cols.getOrNull(5)?.toIntOrNull() ?: 1
                val path = cols.getOrNull(6) ?: ""

                TrackItem(
                    id = "$fooControlId-$idx",
                    index = idx,
                    title = title,
                    artist = artist,
                    album = album,
                    duration = duration,
                    trackNum = trackNum,
                    discNum = discNum,
                    path = path,
                    playlistId = fooControlId,
                    itemIndex = idx,
                    columns = cols
                )
            }
            _queueItems.value = qTracks
            try {
                prefs.edit().putString("cached_queue", gson.toJson(qTracks)).apply()
            } catch (e: Exception) { }
        } catch (e: Exception) { }
    }
}
