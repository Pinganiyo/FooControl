package com.ruben.foocontrol.data.api

import android.util.Base64
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Repository for fetching Spotify Canvas URLs for the currently playing track.
 * Works KEYLESS (no Spotify Client ID / Secret required) by querying public
 * artist canvas pages and matching track titles via public Spotify oEmbed.
 */
class SpotifyCanvasRepository {

    private val TAG = "FooControlCanvas"

    private val client = OkHttpClient.Builder()
        .connectionPool(ConnectionPool(15, 5, TimeUnit.MINUTES))
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    // In-memory cache for fetched canvas URLs (maps "title||artist" -> URL or "NONE")
    private val canvasCache = java.util.concurrent.ConcurrentHashMap<String, String>()

    // Cached access token for optional Client Credentials flow
    private var cachedToken: String? = null
    private var tokenExpiresAt: Long = 0L

    /**
     * Fetches the Spotify Canvas video URL for the given track.
     * Checks in-memory cache first for instant response (used for next-song prefetching).
     */
    suspend fun fetchCanvasUrl(
        title: String,
        artist: String,
        isrc: String = "",
        clientId: String = SpotifyCredentials.CLIENT_ID,
        clientSecret: String = SpotifyCredentials.CLIENT_SECRET
    ): String? = withContext(Dispatchers.IO) {
        var lookupTitle = title
        var lookupArtist = artist

        if (isrc.isNotBlank()) {
            val isrcMeta = fetchCanvasByIsrc(isrc)
            if (isrcMeta != null) {
                Log.d(TAG, "ISRC '$isrc' resolved via Deezer: '${isrcMeta.first}' by '${isrcMeta.second}'")
                lookupTitle = isrcMeta.first
                lookupArtist = isrcMeta.second
            }
        }

        val cleanTitle = lookupTitle.replace(Regex("""\(.*?\)|\[.*?\]"""), "").replace(Regex("""^\d+[\s.\-_]+"""), "").trim()
        val cleanArtist = lookupArtist.replace(Regex("""\(.*?\)|\[.*?\]"""), "").trim()

        if (cleanTitle.isBlank() ||
            cleanTitle.equals("Unknown Title", ignoreCase = true) ||
            cleanTitle.equals("No track playing", ignoreCase = true)
        ) return@withContext null

        if (cleanArtist.isBlank() ||
            cleanArtist == "-" ||
            cleanArtist.equals("Unknown Artist", ignoreCase = true)
        ) return@withContext null

        val cacheKey = "${cleanTitle.lowercase()}||${cleanArtist.lowercase()}"

        // Check memory cache first for positive canvas hits
        canvasCache[cacheKey]?.let { cached ->
            if (cached.startsWith("http")) {
                Log.d(TAG, "Cache HIT (Found Canvas) for '$cleanTitle': $cached")
                return@withContext cached
            }
        }

        Log.d(TAG, "Fetching Canvas online for '$cleanTitle' by '$cleanArtist'...")

        try {
            var resolvedTrackId: String? = null

            // 1. CLIENT CREDENTIALS METHOD (if user provided Client ID + Secret in SpotifyCredentials.kt)
            if (clientId.isNotBlank() && clientSecret.isNotBlank()) {
                Log.d(TAG, "Attempting Spotify API search via Client Credentials for '$cleanTitle'...")
                val token = getAccessToken(clientId, clientSecret)
                if (token != null) {
                    val trackId = searchTrackId(token, cleanTitle, cleanArtist)
                    if (trackId != null) {
                        resolvedTrackId = trackId
                        Log.d(TAG, "Found Spotify Track ID '$trackId' for '$cleanTitle'. Fetching Canvas...")
                        val canvasUrl = fetchCanvasFromCanvasDownloader(trackId, cleanArtist)
                        if (!canvasUrl.isNullOrBlank()) {
                            canvasCache[cacheKey] = canvasUrl
                            Log.d(TAG, "Canvas FOUND (via Client Credentials) for '$cleanTitle': $canvasUrl")
                            return@withContext canvasUrl
                        }
                    }
                }
            }

            // 2. KEYLESS FALLBACK: Search artist canvas repository & match title via public oEmbed
            val keylessCanvas = fetchCanvasKeyless(cleanTitle, cleanArtist, targetTrackId = resolvedTrackId)
            if (!keylessCanvas.isNullOrBlank()) {
                canvasCache[cacheKey] = keylessCanvas
                Log.d(TAG, "Canvas FOUND (Keyless) for '$cleanTitle': $keylessCanvas")
                return@withContext keylessCanvas
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching Canvas for '$cleanTitle': ${e.message}")
        }

        // Cache negative lookup to prevent spamming failed tracks
        canvasCache[cacheKey] = "NONE"
        Log.d(TAG, "No Canvas found for '$cleanTitle' by '$cleanArtist'")
        null
    }

    companion object {
        fun splitArtistNames(artistStr: String): List<String> {
            if (artistStr.isBlank()) return emptyList()
            return artistStr
                .split(Regex(""",|&|/|\bfeat\.?\b|\bft\.?\b|\bx\b""", RegexOption.IGNORE_CASE))
                .map { it.replace(Regex("""\(.*?\)|\[.*?\]"""), "").trim() }
                .filter { it.isNotBlank() && it != "-" }
        }
    }

    /**
     * Keyless Canvas fetching with high-concurrency:
     * 1. Query canvasdownloader API for individual artist slugs (e.g. "Tainy, Jhayco" -> "Tainy")
     * 2. Scrape pages 1 to 4 CONCURRENTLY using async/awaitAll
     * 3. Verify track candidates via direct targetTrackId match OR public Spotify oEmbed
     */
    private suspend fun fetchCanvasKeyless(title: String, artist: String, targetTrackId: String? = null): String? = coroutineScope {
        val individualArtists = splitArtistNames(artist)
        if (individualArtists.isEmpty()) return@coroutineScope null

        try {
            val targetNormalized = normalizeString(title)

            for (singleArtist in individualArtists.take(2)) {
                val qEnc = URLEncoder.encode(singleArtist, "UTF-8")
                val searchUrl = "https://www.canvasdownloader.com/api/search?q=$qEnc"
                val reqSearch = Request.Builder()
                    .url(searchUrl)
                    .addHeader("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                    .addHeader("Accept", "application/json")
                    .get()
                    .build()

                val searchJsonString = try {
                    client.newCall(reqSearch).execute().use { respSearch ->
                        if (respSearch.isSuccessful) respSearch.body?.string() else null
                    }
                } catch (e: Exception) { null }

                if (searchJsonString.isNullOrBlank()) continue
                val searchJson = JSONObject(searchJsonString)
                val artistsArray = searchJson.optJSONArray("artists") ?: continue
                if (artistsArray.length() == 0) continue

                val topArtists = (0 until minOf(2, artistsArray.length())).mapNotNull { aIdx ->
                    artistsArray.getJSONObject(aIdx).optString("slug", "").takeIf { it.isNotBlank() }
                }

                Log.d(TAG, "Searching Canvas for track '$title' by '$singleArtist'...")

                for (artistSlug in topArtists) {
                    // Fetch pages 1 to 10 CONCURRENTLY (artists like Bad Bunny have 6+ pages of canvases)
                    val pageDeferreds = (1..10).map { page ->
                        async(Dispatchers.IO) {
                            val pageUrl = if (page == 1) {
                                "https://www.canvasdownloader.com/artists/$artistSlug"
                            } else {
                                "https://www.canvasdownloader.com/artists/$artistSlug?page=$page"
                            }

                            try {
                                val reqArtist = Request.Builder()
                                    .url(pageUrl)
                                    .addHeader("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                                    .get()
                                    .build()

                                client.newCall(reqArtist).execute().use { respArtist ->
                                    if (respArtist.isSuccessful) respArtist.body?.string() else null
                                }
                            } catch (e: Exception) {
                                null
                            }
                        }
                    }

                    val pagesHtml = pageDeferreds.awaitAll().filterNotNull()

                    for (html in pagesHtml) {
                        val blocks = html.split("""<div class="artist-page__canvas-container"""")
                        if (blocks.size <= 1) continue

                        // Direct check if targetTrackId is present in page HTML
                        if (!targetTrackId.isNullOrBlank()) {
                            for (block in blocks.drop(1)) {
                                if (block.contains("spotify:track:$targetTrackId")) {
                                    val videoMatch = Regex("""<source\s+src="([^"]+)"""").find(block)
                                    if (videoMatch != null && videoMatch.groupValues[1].isNotBlank()) {
                                        val rawVideoUrl = videoMatch.groupValues[1].replace("#t=0.001", "")
                                        Log.d(TAG, "EXACT TRACK ID MATCH FOUND! (ID: $targetTrackId) -> $rawVideoUrl")
                                        return@coroutineScope rawVideoUrl
                                    }
                                }
                            }
                        }

                        // Parse candidates from the HTML page
                        val candidates = blocks.drop(1).mapNotNull { block ->
                            val videoMatch = Regex("""<source\s+src="([^"]+)"""").find(block)
                            val trackMatch = Regex("""spotify:track:([a-zA-Z0-9]+)""").find(block)
                            if (videoMatch != null && trackMatch != null) {
                                val rawVideoUrl = videoMatch.groupValues[1].replace("#t=0.001", "")
                                val trackId = trackMatch.groupValues[1]
                                trackId to rawVideoUrl
                            } else null
                        }

                        if (candidates.isEmpty()) continue

                        // Verify track candidates CONCURRENTLY via oEmbed API
                        val matchDeferreds = candidates.map { (trackId, videoUrl) ->
                            async(Dispatchers.IO) {
                                val oembedTitle = getSpotifyTrackTitleOembed(trackId)
                                if (oembedTitle != null) {
                                    val fetchedNormalized = normalizeString(oembedTitle)
                                    if (targetNormalized == fetchedNormalized ||
                                        targetNormalized.contains(fetchedNormalized) ||
                                        fetchedNormalized.contains(targetNormalized)
                                    ) {
                                        Log.d(TAG, "MATCH FOUND! '$oembedTitle' (ID: $trackId) -> $videoUrl")
                                        return@async videoUrl
                                    }
                                }
                                null
                            }
                        }

                        val foundMatch = matchDeferreds.awaitAll().firstOrNull { it != null }
                        if (foundMatch != null) return@coroutineScope foundMatch
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "fetchCanvasKeyless error: ${e.message}")
        }
        null
    }

    private fun normalizeString(str: String): String {
        var clean = str.replace(Regex("""\(.*?\)|\[.*?\]"""), "").trim()
        clean = clean.replace(Regex("""^\d+[\s.\-_]+"""), "").trim()
        val unaccented = java.text.Normalizer.normalize(clean, java.text.Normalizer.Form.NFD)
            .replace(Regex("""\p{InCombiningDiacriticalMarks}+"""), "")
        val alphaNumericOnly = unaccented.replace(Regex("""[^a-zA-Z0-9\s]"""), "")
        return alphaNumericOnly.lowercase().trim().replace(Regex("""\s+"""), " ")
    }

    /**
     * Queries Spotify's 100% public, unauthenticated oEmbed API to get a track title.
     * Safely closes OkHttp response body to avoid socket connection leaks.
     */
    private fun getSpotifyTrackTitleOembed(trackId: String): String? {
        try {
            val url = "https://open.spotify.com/oembed?url=https://open.spotify.com/track/$trackId"
            val request = Request.Builder()
                .url(url)
                .addHeader("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                .get()
                .build()

            return client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val bodyStr = response.body?.string() ?: return null
                val json = JSONObject(bodyStr)
                if (json.has("title")) json.getString("title") else null
            }
        } catch (e: Exception) {
            return null
        }
    }

    private fun getAccessToken(clientId: String, clientSecret: String): String? {
        val now = System.currentTimeMillis()
        if (cachedToken != null && now < tokenExpiresAt) return cachedToken

        val credentials = Base64.encodeToString(
            "$clientId:$clientSecret".toByteArray(Charsets.UTF_8),
            Base64.NO_WRAP
        )
        val body = FormBody.Builder()
            .add("grant_type", "client_credentials")
            .build()
        val request = Request.Builder()
            .url("https://accounts.spotify.com/api/token")
            .post(body)
            .addHeader("Authorization", "Basic $credentials")
            .build()

        return client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val json = JSONObject(response.body?.string() ?: return null)
            val token = if (json.has("access_token")) json.getString("access_token") else null
            if (token == null) return null
            val expiresIn = json.optLong("expires_in", 3600)
            cachedToken = token
            tokenExpiresAt = now + (expiresIn - 60) * 1000
            token
        }
    }

    private fun searchTrackId(token: String, title: String, artist: String): String? {
        val mainArtist = splitArtistNames(artist).firstOrNull() ?: artist
        val queries = listOf(
            "track:$title artist:$mainArtist",
            "$title $mainArtist"
        )
        for (qStr in queries) {
            try {
                val query = URLEncoder.encode(qStr, "UTF-8")
                val url = "https://api.spotify.com/v1/search?q=$query&type=track&limit=1"
                val request = Request.Builder()
                    .url(url)
                    .get()
                    .addHeader("Authorization", "Bearer $token")
                    .build()

                val resultId = client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        if (response.code == 403) {
                            Log.w(TAG, "Spotify API search returned 403 Forbidden (Client Credentials search restricted).")
                        } else {
                            Log.w(TAG, "Spotify API search error for '$qStr': HTTP ${response.code}")
                        }
                        return@use null
                    }
                    val json = JSONObject(response.body?.string() ?: return@use null)
                    val items = json
                        .optJSONObject("tracks")
                        ?.optJSONArray("items") ?: return@use null
                    if (items.length() == 0) return@use null
                    val id = items.getJSONObject(0).optString("id", "")
                    if (id.isNotBlank()) id else null
                }
                if (resultId != null) return resultId
            } catch (e: Exception) {
                Log.e(TAG, "searchTrackId exception for '$qStr': ${e.message}")
            }
        }
        return null
    }

    private fun fetchCanvasFromCanvasDownloader(trackId: String, artist: String = ""): String? {
        if (trackId.isBlank()) return null
        try {
            val mainArtist = splitArtistNames(artist).firstOrNull() ?: artist
            if (mainArtist.isNotBlank()) {
                val qEnc = URLEncoder.encode(mainArtist, "UTF-8")
                val searchUrl = "https://www.canvasdownloader.com/api/search?q=$qEnc"
                val reqSearch = Request.Builder()
                    .url(searchUrl)
                    .addHeader("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                    .addHeader("Accept", "application/json")
                    .get()
                    .build()

                val searchJsonString = try {
                    client.newCall(reqSearch).execute().use { resp ->
                        if (resp.isSuccessful) resp.body?.string() else null
                    }
                } catch (e: Exception) { null }

                if (!searchJsonString.isNullOrBlank()) {
                    val searchJson = JSONObject(searchJsonString)
                    val artistsArray = searchJson.optJSONArray("artists")
                    if (artistsArray != null && artistsArray.length() > 0) {
                        val topSlugs = (0 until minOf(2, artistsArray.length())).mapNotNull { idx ->
                            artistsArray.getJSONObject(idx).optString("slug", "").takeIf { it.isNotBlank() }
                        }
                        for (slug in topSlugs) {
                            for (page in 1..10) {
                                val pageUrl = if (page == 1) {
                                    "https://www.canvasdownloader.com/artists/$slug"
                                } else {
                                    "https://www.canvasdownloader.com/artists/$slug?page=$page"
                                }
                                val reqArtist = Request.Builder()
                                    .url(pageUrl)
                                    .addHeader("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                                    .get()
                                    .build()

                                val html = try {
                                    client.newCall(reqArtist).execute().use { resp ->
                                        if (resp.isSuccessful) resp.body?.string() else null
                                    }
                                } catch (e: Exception) { null }

                                if (html.isNullOrBlank()) continue
                                val blocks = html.split("""<div class="artist-page__canvas-container"""")
                                if (blocks.size <= 1) continue

                                for (block in blocks.drop(1)) {
                                    if (block.contains("spotify:track:$trackId")) {
                                        val videoMatch = Regex("""<source\s+src="([^"]+)"""").find(block)
                                        if (videoMatch != null && videoMatch.groupValues[1].isNotBlank()) {
                                            return videoMatch.groupValues[1].replace("#t=0.001", "")
                                        }
                                        val cdnRegex = Regex("""(https://canvaz\.scdn\.co/upload/[^"'<>\s]+)""")
                                        val cdnMatch = cdnRegex.find(block)
                                        if (cdnMatch != null && cdnMatch.groupValues[1].isNotBlank()) {
                                            return cdnMatch.groupValues[1].replace("#t=0.001", "")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "fetchCanvasFromCanvasDownloader error: ${e.message}")
        }
        return null
    }

    /**
     * Resolves metadata via ISRC using Deezer's free API
     */
    private suspend fun fetchCanvasByIsrc(isrc: String): Pair<String, String>? = coroutineScope {
        val cleanIsrc = isrc.trim()
        if (cleanIsrc.isBlank()) return@coroutineScope null
        try {
            val deezerUrl = "https://api.deezer.com/track/isrc:$cleanIsrc"
            val req = Request.Builder()
                .url(deezerUrl)
                .addHeader("User-Agent", "Mozilla/5.0")
                .get()
                .build()
            val jsonStr = client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) resp.body?.string() else null
            } ?: return@coroutineScope null

            val json = JSONObject(jsonStr)
            val title = json.optString("title", "")
            val artist = json.optJSONObject("artist")?.optString("name", "") ?: ""
            if (title.isNotBlank() && artist.isNotBlank()) {
                return@coroutineScope Pair(title, artist)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Deezer ISRC lookup error for '$cleanIsrc': ${e.message}")
        }
        null
    }

    /**
     * Preloads all 4 Canvas pages for a list of artists ranked by track count.
     * Populates canvasCache so playback for songs by these artists is instant.
     */
    suspend fun preloadArtistCanvases(artists: List<String>) = coroutineScope {
        val topArtists = artists.filter { it.isNotBlank() && it != "-" }.distinct()
        if (topArtists.isEmpty()) return@coroutineScope

        Log.d(TAG, "Starting background preload for ${topArtists.size} artist(s) ranked by track count: $topArtists")

        for (artist in topArtists) {
            try {
                val cleanArtist = artist.replace(Regex("""\(.*?\)|\[.*?\]"""), "").trim()
                val qEnc = URLEncoder.encode(cleanArtist, "UTF-8")
                val searchUrl = "https://www.canvasdownloader.com/api/search?q=$qEnc"
                val reqSearch = Request.Builder()
                    .url(searchUrl)
                    .addHeader("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                    .addHeader("Accept", "application/json")
                    .get()
                    .build()

                val searchJsonString = try {
                    client.newCall(reqSearch).execute().use { respSearch ->
                        if (respSearch.isSuccessful) respSearch.body?.string() else null
                    }
                } catch (e: Exception) { null }

                if (searchJsonString.isNullOrBlank()) continue
                val searchJson = JSONObject(searchJsonString)
                val artistsArray = searchJson.optJSONArray("artists") ?: continue
                if (artistsArray.length() == 0) continue

                val artistSlug = artistsArray.getJSONObject(0).optString("slug", "")
                if (artistSlug.isBlank()) continue

                Log.d(TAG, "Preloading 10 Canvas pages for artist '$artist' (slug: $artistSlug)...")

                // Scan pages 1..10 concurrently
                val pageDeferreds = (1..10).map { page ->
                    async(Dispatchers.IO) {
                        val pageUrl = if (page == 1) {
                            "https://www.canvasdownloader.com/artists/$artistSlug"
                        } else {
                            "https://www.canvasdownloader.com/artists/$artistSlug?page=$page"
                        }

                        try {
                            val reqArtist = Request.Builder()
                                .url(pageUrl)
                                .addHeader("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                                .get()
                                .build()

                            client.newCall(reqArtist).execute().use { respArtist ->
                                if (respArtist.isSuccessful) respArtist.body?.string() else null
                            }
                        } catch (e: Exception) {
                            null
                        }
                    }
                }

                val pagesHtml = pageDeferreds.awaitAll().filterNotNull()

                for (html in pagesHtml) {
                    val blocks = html.split("""<div class="artist-page__canvas-container"""")
                    if (blocks.size <= 1) continue

                    val candidates = blocks.drop(1).mapNotNull { block ->
                        val videoMatch = Regex("""<source\s+src="([^"]+)"""").find(block)
                        val trackMatch = Regex("""spotify:track:([a-zA-Z0-9]+)"""").find(block)
                        if (videoMatch != null && trackMatch != null) {
                            val rawVideoUrl = videoMatch.groupValues[1].replace("#t=0.001", "")
                            val trackId = trackMatch.groupValues[1]
                            trackId to rawVideoUrl
                        } else null
                    }

                    if (candidates.isEmpty()) continue

                    // Verify oEmbed titles in parallel and store in canvasCache
                    coroutineScope {
                        candidates.forEach { candidate ->
                            val trackId = candidate.first
                            val videoUrl = candidate.second
                            async(Dispatchers.IO) {
                                val oembedTitle = getSpotifyTrackTitleOembed(trackId)
                                if (oembedTitle != null) {
                                    val normTitle = normalizeString(oembedTitle)
                                    val normArtist = normalizeString(cleanArtist)
                                    val key = "$normTitle||$normArtist"
                                    if (!canvasCache.containsKey(key)) {
                                        canvasCache[key] = videoUrl
                                        Log.d(TAG, "Preloaded Canvas for '$oembedTitle' by '$artist': $videoUrl")
                                    }
                                }
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error preloading artist '$artist': ${e.message}")
            }
        }
    }

    fun clearCache() {
        canvasCache.clear()
        cachedToken = null
        tokenExpiresAt = 0L
    }
}

