package com.ruben.foocontrol.data.api

import com.ruben.foocontrol.data.model.*
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.*

interface BeefwebApi {

    @GET("api/player")
    suspend fun getPlayerState(
        @Query("columns") columns: String = "%title%,%artist%,%album%,%length_seconds%"
    ): Response<BeefwebPlayerResponse>

    @POST("api/player/play")
    suspend fun play(): Response<ResponseBody>

    @POST("api/player/pause")
    suspend fun pause(): Response<ResponseBody>

    @POST("api/player/play-pause")
    suspend fun playPause(): Response<ResponseBody>

    @POST("api/player/next")
    suspend fun playNext(): Response<ResponseBody>

    @POST("api/player/previous")
    suspend fun playPrevious(): Response<ResponseBody>

    @POST("api/player")
    suspend fun setVolume(@Body body: Map<String, Double>): Response<ResponseBody>

    @POST("api/player")
    suspend fun setPosition(@Body body: Map<String, Double>): Response<ResponseBody>

    @POST("api/player")
    suspend fun setPlaybackMode(@Body body: Map<String, Int>): Response<ResponseBody>

    @GET("api/playlists")
    suspend fun getPlaylists(): Response<BeefwebPlaylistsResponse>

    @POST("api/playlists/add")
    suspend fun createPlaylist(@Body body: Map<String, String>): Response<PlaylistItem>

    @POST("api/playlists/current/{id}")
    suspend fun setCurrentPlaylist(@Path("id") playlistId: String): Response<ResponseBody>

    @POST("api/playlists/{id}/clear")
    suspend fun clearPlaylist(@Path("id") playlistId: String): Response<ResponseBody>

    @POST("api/playlists/{id}/items/add")
    suspend fun addPlaylistItems(
        @Path("id") playlistId: String,
        @Body body: AddPlaylistItemsRequest
    ): Response<ResponseBody>

    @GET("api/playlists/{id}/items/{range}")
    suspend fun getPlaylistItems(
        @Path("id") playlistId: String,
        @Path("range") range: String = "0:5000",
        @Query("columns") columns: String = "%title%,%artist%,%album%,%date%,%length_seconds%,%tracknumber%,%discnumber%,%path%,%album artist%"
    ): Response<BeefwebPlaylistItemsResponse>

    @POST("api/player/play/{playlistId}/{index}")
    suspend fun playPlaylistItem(
        @Path("playlistId") playlistId: String,
        @Path("index") itemIndex: Int
    ): Response<ResponseBody>

    @POST("api/playqueue/items/add")
    suspend fun addToPlayQueue(@Body body: Map<String, Any>): Response<ResponseBody>

    @GET("api/playqueue")
    suspend fun getPlayQueue(
        @Query("columns") columns: String = "%title%,%artist%,%album%,%length_seconds%"
    ): Response<BeefwebPlayQueueResponse>

    @POST("api/playlists/{id}/items/move")
    suspend fun movePlaylistItems(
        @Path("id") playlistId: String,
        @Body body: MovePlaylistItemsRequest
    ): Response<ResponseBody>

    @GET("api/query")
    suspend fun queryMediaLibrary(
        @Query("query") query: String = "",
        @Query("range") range: String = "0:10000",
        @Query("columns") columns: String = "%path%"
    ): Response<PlaylistItemsData>

    @POST("api/query/items/add")
    suspend fun addQueryItems(@Body body: Map<String, Any>): Response<ResponseBody>

    @GET("api/browser/entries")
    suspend fun getBrowserEntries(
        @Query("path") path: String = ""
    ): Response<BrowserEntriesResponse>

    @DELETE("api/playlists/{id}/items/all")
    suspend fun deletePlaylistItemsAll(@Path("id") playlistId: String): Response<ResponseBody>
}
