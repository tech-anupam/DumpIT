package dev.dumpit.anupam.util

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import dev.dumpit.anupam.domain.model.LanguageMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class LiveRecognizerSnapshot(
    val isListening: Boolean = false,
    val partialTranscript: String = "",
    val waveformBars: List<Float> = List(26) { 0.12f },
    val errorMessage: String? = null
)

class LiveVoiceRecognizer(
    context: Context,
    private val onUtteranceFinal: (String) -> Unit
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private val _snapshot = MutableStateFlow(LiveRecognizerSnapshot())
    val snapshot: StateFlow<LiveRecognizerSnapshot> = _snapshot.asStateFlow()

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            _snapshot.update { it.copy(isListening = true, errorMessage = null) }
        }

        override fun onBeginningOfSpeech() = Unit

        override fun onRmsChanged(rmsdB: Float) {
            val normalized = ((rmsdB + 2f) / 12f).coerceIn(0.12f, 1f)
            _snapshot.update { current ->
                current.copy(waveformBars = current.waveformBars.drop(1) + normalized)
            }
        }

        override fun onBufferReceived(buffer: ByteArray?) = Unit

        override fun onEndOfSpeech() {
            _snapshot.update { it.copy(isListening = false) }
        }

        override fun onError(error: Int) {
            val message = when (error) {
                SpeechRecognizer.ERROR_NO_MATCH,
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> null
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission required"
                SpeechRecognizer.ERROR_NETWORK,
                SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network error"
                else -> "Listening paused"
            }
            _snapshot.update {
                it.copy(
                    isListening = false,
                    waveformBars = List(26) { 0.12f },
                    errorMessage = message
                )
            }
        }

        override fun onResults(results: Bundle?) {
            val text = results
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
            _snapshot.update {
                it.copy(
                    isListening = false,
                    partialTranscript = text,
                    waveformBars = List(26) { 0.12f }
                )
            }
            if (text.isNotEmpty()) {
                onUtteranceFinal(text)
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val partial = partialResults
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
            if (partial.isNotEmpty()) {
                _snapshot.update { it.copy(partialTranscript = partial) }
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    fun start(languageMode: LanguageMode) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { start(languageMode) }
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            _snapshot.update {
                it.copy(isListening = false, errorMessage = "Speech recognition unavailable")
            }
            return
        }
        val recognizer = speechRecognizer ?: createGooglePreferredRecognizer().also {
            speechRecognizer = it
        }
        recognizer.setRecognitionListener(listener)
        val languageTag = when (languageMode) {
            LanguageMode.HINDI -> "hi-IN"
            LanguageMode.ENGLISH -> "en-US"
            LanguageMode.AUTO -> "en-IN"
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        _snapshot.value = LiveRecognizerSnapshot(isListening = true)
        recognizer.startListening(intent)
    }

    fun stop() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { stop() }
            return
        }
        runCatching { speechRecognizer?.stopListening() }
        _snapshot.update { it.copy(isListening = false, waveformBars = List(26) { 0.12f }) }
    }

    fun clearError() {
        _snapshot.update { it.copy(errorMessage = null) }
    }

    fun release() {
        runCatching { speechRecognizer?.destroy() }
        speechRecognizer = null
    }

    private fun createGooglePreferredRecognizer(): SpeechRecognizer {
        val preferredPackages = listOf(
            "com.google.android.tts",
            "com.google.android.googlequicksearchbox",
            "com.google.android.as"
        )
        val services = appContext.packageManager.queryIntentServices(
            Intent("android.speech.RecognitionService"),
            PackageManager.MATCH_ALL
        )
        for (pkg in preferredPackages) {
            val match = services.firstOrNull { it.serviceInfo.packageName == pkg }
            if (match != null) {
                val component = ComponentName(
                    match.serviceInfo.packageName,
                    match.serviceInfo.name
                )
                return SpeechRecognizer.createSpeechRecognizer(appContext, component)
            }
        }
        return SpeechRecognizer.createSpeechRecognizer(appContext)
    }
}
