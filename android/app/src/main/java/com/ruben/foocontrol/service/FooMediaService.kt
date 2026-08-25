package com.ruben.foocontrol.service

import android.content.Intent
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.ForwardingPlayer
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class FooMediaService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private val serviceScope = CoroutineScope(Dispatchers.Main + Job())
    private lateinit var exoPlayer: ExoPlayer
    private lateinit var forwardingPlayer: ForwardingPlayer

    override fun onCreate() {
        super.onCreate()
        
        exoPlayer = ExoPlayer.Builder(this).build()
        
        forwardingPlayer = object : ForwardingPlayer(exoPlayer) {
            override fun play() {
                android.util.Log.d("FooMediaService", "play() intercepted")
                MediaStateRepo.sendCommand(MediaCommand.PLAY_PAUSE)
            }

            override fun pause() {
                android.util.Log.d("FooMediaService", "pause() intercepted")
                MediaStateRepo.sendCommand(MediaCommand.PLAY_PAUSE)
            }

            override fun setPlayWhenReady(playWhenReady: Boolean) {
                android.util.Log.d("FooMediaService", "setPlayWhenReady($playWhenReady) intercepted")
                MediaStateRepo.sendCommand(MediaCommand.PLAY_PAUSE)
            }

            override fun seekToNext() {
                android.util.Log.d("FooMediaService", "seekToNext() intercepted")
                MediaStateRepo.sendCommand(MediaCommand.NEXT)
            }

            override fun seekToNextMediaItem() {
                android.util.Log.d("FooMediaService", "seekToNextMediaItem() intercepted")
                MediaStateRepo.sendCommand(MediaCommand.NEXT)
            }

            override fun seekToPrevious() {
                android.util.Log.d("FooMediaService", "seekToPrevious() intercepted")
                MediaStateRepo.sendCommand(MediaCommand.PREVIOUS)
            }

            override fun seekToPreviousMediaItem() {
                android.util.Log.d("FooMediaService", "seekToPreviousMediaItem() intercepted")
                MediaStateRepo.sendCommand(MediaCommand.PREVIOUS)
            }

            override fun hasNextMediaItem(): Boolean = true

            override fun hasPreviousMediaItem(): Boolean = true

            override fun getPlaybackState(): Int {
                return Player.STATE_READY
            }

            override fun getPlayWhenReady(): Boolean {
                return MediaStateRepo.playbackState.value.isPlaying
            }

            override fun getPlayerError(): androidx.media3.common.PlaybackException? {
                return null // Hide ExoPlayer errors so the UI doesn't disable buttons
            }



            override fun getAvailableCommands(): Player.Commands {
                return Player.Commands.Builder()
                    .addAll(
                        Player.COMMAND_PLAY_PAUSE,
                        Player.COMMAND_SEEK_TO_NEXT,
                        Player.COMMAND_SEEK_TO_PREVIOUS
                    )
                    .build()
            }
        }

        mediaSession = MediaSession.Builder(this, forwardingPlayer).build()

        serviceScope.launch {
            MediaStateRepo.playbackState.collectLatest { state ->
                updateStateFromFoobar(state)
            }
        }
    }

    private fun updateStateFromFoobar(state: MediaPlaybackState) {
        val metadataBuilder = MediaMetadata.Builder()
            .setTitle(state.title.ifEmpty { "Foobar2000" })
            .setArtist(state.artist)
            .setAlbumTitle(state.album)
            
        if (!state.artworkUrl.isNullOrEmpty()) {
            metadataBuilder.setArtworkUri(android.net.Uri.parse(state.artworkUrl))
        }
        
        val mediaItem = MediaItem.Builder()
            .setMediaId("foobar_current")
            .setUri("asset:///dummy.mp3") // Dummy URI to prevent NPE during createMediaSource
            .setMediaMetadata(metadataBuilder.build())
            .build()
            
        // Always sync play/pause state to trigger UI updates on the lock screen
        if (exoPlayer.playWhenReady != state.isPlaying) {
            exoPlayer.playWhenReady = state.isPlaying
        }

        // We do not actually play it. We just set it so the OS sees the metadata.
        if (exoPlayer.currentMediaItem?.mediaId != "foobar_current" || exoPlayer.mediaMetadata.title != state.title) {
            exoPlayer.setMediaItem(mediaItem)
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onDestroy() {
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        super.onDestroy()
    }
}
