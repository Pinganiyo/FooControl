package com.ruben.foocontrol.service

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class MediaPlaybackState(
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val durationMs: Long = 0L,
    val positionMs: Long = 0L,
    val isPlaying: Boolean = false,
    val artworkUrl: String? = null
)

enum class MediaCommand {
    PLAY_PAUSE, NEXT, PREVIOUS
}

object MediaStateRepo {
    private val _playbackState = MutableStateFlow(MediaPlaybackState())
    val playbackState: StateFlow<MediaPlaybackState> = _playbackState.asStateFlow()

    private val _commands = kotlinx.coroutines.flow.MutableSharedFlow<MediaCommand>(
        extraBufferCapacity = 10,
        onBufferOverflow = kotlinx.coroutines.channels.BufferOverflow.DROP_OLDEST
    )
    val commands: kotlinx.coroutines.flow.SharedFlow<MediaCommand> = _commands

    fun updateState(state: MediaPlaybackState) {
        _playbackState.value = state
    }

    fun sendCommand(command: MediaCommand) {
        _commands.tryEmit(command)
    }
}
