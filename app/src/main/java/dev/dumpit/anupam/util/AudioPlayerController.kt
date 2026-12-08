package dev.dumpit.anupam.util

import android.media.MediaPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

data class AudioPlaybackState(
    val activePath: String? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val errorMessage: String? = null
)

@Singleton
class AudioPlayerController @Inject constructor() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaPlayer: MediaPlayer? = null
    private var progressJob: Job? = null

    private val _state = MutableStateFlow(AudioPlaybackState())
    val state: StateFlow<AudioPlaybackState> = _state.asStateFlow()

    fun togglePlay(path: String) {
        val current = _state.value
        if (current.activePath == path && mediaPlayer != null) {
            if (current.isPlaying) {
                runCatching { mediaPlayer?.pause() }
                progressJob?.cancel()
                _state.update { it.copy(isPlaying = false) }
            } else {
                runCatching { mediaPlayer?.start() }
                startProgressUpdates()
                _state.update { it.copy(isPlaying = true) }
            }
            return
        }

        stop()
        val file = File(path)
        if (!file.exists()) {
            _state.value = AudioPlaybackState(errorMessage = "Audio file missing")
            return
        }

        val player = MediaPlayer()
        val prepared = runCatching {
            player.setDataSource(path)
            player.prepare()
            player.setOnCompletionListener {
                progressJob?.cancel()
                _state.update { it.copy(isPlaying = false, positionMs = 0L) }
                runCatching { player.seekTo(0) }
            }
            player.start()
            true
        }.getOrElse { error ->
            runCatching { player.release() }
            _state.value = AudioPlaybackState(errorMessage = error.message ?: "Playback failed")
            false
        }

        if (prepared) {
            mediaPlayer = player
            _state.value = AudioPlaybackState(
                activePath = path,
                isPlaying = true,
                positionMs = 0L,
                durationMs = player.duration.toLong().coerceAtLeast(0L)
            )
            startProgressUpdates()
        }
    }

    fun seekTo(positionMs: Long) {
        val player = mediaPlayer ?: return
        val clamped = positionMs.toInt().coerceIn(0, player.duration.coerceAtLeast(0))
        runCatching { player.seekTo(clamped) }
        _state.update { it.copy(positionMs = clamped.toLong()) }
    }

    fun stop() {
        progressJob?.cancel()
        progressJob = null
        runCatching { mediaPlayer?.stop() }
        runCatching { mediaPlayer?.release() }
        mediaPlayer = null
        _state.value = AudioPlaybackState()
    }

    private fun startProgressUpdates() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive) {
                val player = mediaPlayer ?: break
                val position = runCatching { player.currentPosition.toLong() }.getOrDefault(0L)
                val playing = runCatching { player.isPlaying }.getOrDefault(false)
                _state.update { it.copy(positionMs = position, isPlaying = playing) }
                if (!playing) break
                delay(120L)
            }
        }
    }
}
