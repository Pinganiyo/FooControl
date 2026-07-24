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
        clientId: String = "",
        clientSecret: String = ""
    ): String? = withContext(Dispatchers.IO) {
        if (title.isBlank()) return@withContext null

        val cleanTitle = title.replace(Regex("""\(.*?\)|\[.*?\]"""), "").trim()
        val cleanArtist = artist.replace(Regex("""\(.*?\)|\[.*?\]"""), "").trim()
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
            // 1. KEYLESS METHOD: Search artist canvas repository & match title via public oEmbed
            val keylessCanvas = fetchCanvasKeyless(cleanTitle, cleanArtist)
            if (!keylessCanvas.isNullOrBlank()) {
                canvasCache[cacheKey] = keylessCanvas
                Log.d(TAG, "Canvas FOUND (Keyless) for '$cleanTitle': $keylessCanvas")
                return@withContext keylessCanvas
            }

            // 2. OPTIONAL CLIENT CREDENTIALS METHOD: If user provided clientId + clientSecret
            if (clientId.isNotBlank() && clientSecret.isNotBlank()) {
                val token = getAccessToken(clientId, clientSecret)
                if (token != null) {
                    val trackId = searchTrackId(token, cleanTitle, cleanArtist)
                    if (trackId != null) {
                        val canvasUrl = fetchCanvasFromCanvasDownloader(trackId)
                            ?: fetchCanvasFromProxy(trackId)
                        if (!canvasUrl.isNullOrBlank()) {
                            canvasCache[cacheKey] = canvasUrl
                            Log.d(TAG, "Canvas FOUND (via Client Credentials) for '$cleanTitle': $canvasUrl")
                            return@withContext canvasUrl
                        }
                    }
                }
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
     * 3. Verify track candidates CONCURRENTLY via public Spotify oEmbed
     */
    private suspend fun fetchCanvasKeyless(title: String, artist: String): String? = coroutineScope {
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

                Log.d(TAG, "Searching artist '$singleArtist' (slugs: $topArtists) pages 1..4 for track '$title'...")

                for (artistSlug in topArtists) {
                    // Fetch pages 1 to 4 CONCURRENTLY
                    val pageDeferreds = (1..4).map { page ->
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
        val clean = str.replace(Regex("""\(.*?\)|\[.*?\]"""), "").trim()
        val unaccented = java.text.Normalizer.normalize(clean, java.text.Normalizer.Form.NFD)
            .replace(Regex("""\p{M}"""), "")
        return unaccented.lowercase().trim()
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
        val query = URLEncoder.encode("track:$title artist:$artist", "UTF-8")
        val url = "https://api.spotify.com/v1/search?q=$query&type=track&limit=1"
        val request = Request.Builder()
            .url(url)
            .get()
            .addHeader("Authorization", "Bearer $token")
            .build()

        return client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val json = JSONObject(response.body?.string() ?: return null)
            val items = json
                .optJSONObject("tracks")
                ?.optJSONArray("items") ?: return null
            if (items.length() == 0) return null
            val id = items.getJSONObject(0).optString("id", "")
            if (id.isNotBlank()) id else null
        }
    }

    private fun fetchCanvasFromCanvasDownloader(trackId: String): String? {
        try {
            val url = "https://www.canvasdownloader.com/canvas?link=https://open.spotify.com/track/$trackId&db=no"
            val request = Request.Builder()
                .url(url)
                .addHeader("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                .get()
                .build()

            return client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val html = response.body?.string() ?: return null

                val regex = Regex("""<source\s+src="([^"]+)"""")
                val match = regex.find(html)
                if (match != null && match.groupValues[1].isNotBlank()) {
                    return match.groupValues[1].replace("#t=0.001", "")
                }

                val cdnRegex = Regex("""(https://canvaz\.scdn\.co/upload/[^"]+)""")
                val cdnMatch = cdnRegex.find(html)
                if (cdnMatch != null && cdnMatch.groupValues[1].isNotBlank()) {
                    val cleanCdn = cdnMatch.groupValues[1].split("\"")[0].split("'")[0].split(" ")[0]
                    return cleanCdn.replace("#t=0.001", "")
                }
                null
            }
        } catch (e: Exception) {
            // Ignore error
        }
        return null
    }

    private fun fetchCanvasFromProxy(trackId: String): String? {
        try {
            val url = "https://spotifycanvas.com/api?id=$trackId"
            val request = Request.Builder()
                .url(url)
                .get()
                .addHeader("Accept", "application/json")
                .build()

            return client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val body = response.body?.string() ?: return null
                val json = JSONObject(body)

                val direct = if (json.has("canvas")) json.getString("canvas") else null
                if (!direct.isNullOrBlank()) return direct

                val canvases = json.optJSONArray("canvases")
                if (canvases != null && canvases.length() > 0) {
                    val obj = canvases.getJSONObject(0)
                    val canvasUrl = if (obj.has("canvas_url")) obj.getString("canvas_url") else null
                    if (!canvasUrl.isNullOrBlank()) return canvasUrl
                }
                null
            }
        } catch (e: Exception) {
            // Ignore error
        }
        return null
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

                Log.d(TAG, "Preloading 4 Canvas pages for artist '$artist' (slug: $artistSlug)...")

                // Scan pages 1..4 concurrently
                val pageDeferreds = (1..4).map { page ->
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

