package dev.dumpit.anupam.util

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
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

data class VoiceRecordingSnapshot(
    val isRecording: Boolean = false,
    val elapsedMs: Long = 0L,
    val waveformBars: List<Float> = List(28) { 0.12f },
    val errorMessage: String? = null
)

data class RecordedVoiceClip(
    val file: File,
    val durationMs: Long
)

@Singleton
class VoiceRecorderManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var recorder: MediaRecorder? = null
    private var activeFile: File? = null
    private var startedAtMs: Long = 0L
    private var meterJob: Job? = null

    private val _snapshot = MutableStateFlow(VoiceRecordingSnapshot())
    val snapshot: StateFlow<VoiceRecordingSnapshot> = _snapshot.asStateFlow()

    fun startRecording(): Boolean {
        if (_snapshot.value.isRecording) return true
        val dir = File(context.filesDir, "voice_notes").apply { mkdirs() }
        val outputFile = File(dir, "voice_${System.currentTimeMillis()}.m4a")

        val instance = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }

        val started = runCatching {
            instance.setAudioSource(MediaRecorder.AudioSource.MIC)
            instance.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            instance.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            instance.setAudioSamplingRate(44_100)
            instance.setAudioEncodingBitRate(96_000)
            instance.setOutputFile(outputFile.absolutePath)
            instance.prepare()
            instance.start()
            true
        }.getOrElse { error ->
            runCatching { instance.release() }
            outputFile.delete()
            _snapshot.value = VoiceRecordingSnapshot(
                isRecording = false,
                errorMessage = error.message ?: "Unable to start voice recorder"
            )
            false
        }

        if (!started) return false

        recorder = instance
        activeFile = outputFile
        startedAtMs = System.currentTimeMillis()
        _snapshot.value = VoiceRecordingSnapshot(isRecording = true)

        meterJob?.cancel()
        meterJob = scope.launch {
            while (isActive) {
                val rawAmp = runCatching { recorder?.maxAmplitude ?: 0 }.getOrDefault(0)
                val normalized = (rawAmp / 16_000f).coerceIn(0.12f, 1f)
                val elapsed = System.currentTimeMillis() - startedAtMs
                _snapshot.update { current ->
                    current.copy(
                        elapsedMs = elapsed,
                        waveformBars = current.waveformBars.drop(1) + normalized
                    )
                }
                delay(70L)
            }
        }
        return true
    }

    fun stopRecording(): RecordedVoiceClip? {
        meterJob?.cancel()
        meterJob = null
        val file = activeFile
        val elapsed = (System.currentTimeMillis() - startedAtMs).coerceAtLeast(0L)
        val instance = recorder
        recorder = null
        activeFile = null

        val stoppedCleanly = runCatching {
            instance?.stop()
            true
        }.getOrDefault(false)
        runCatching { instance?.release() }

        _snapshot.value = VoiceRecordingSnapshot(isRecording = false)

        if (!stoppedCleanly || file == null || !file.exists() || file.length() == 0L) {
            file?.delete()
            return null
        }
        return RecordedVoiceClip(file = file, durationMs = elapsed)
    }

    fun cancelRecording() {
        val clip = stopRecording()
        clip?.file?.delete()
    }

    fun deleteAudioFile(path: String?) {
        if (path.isNullOrBlank()) return
        runCatching {
            val file = File(path)
            if (file.exists()) file.delete()
        }
    }

    fun clearError() {
        _snapshot.update { it.copy(errorMessage = null) }
    }
}
