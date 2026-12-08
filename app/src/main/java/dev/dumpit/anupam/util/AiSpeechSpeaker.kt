package dev.dumpit.anupam.util

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AiSpeechSpeaker @Inject constructor(
    @ApplicationContext context: Context
) {
    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = null
    @Volatile
    private var isReady = false
    private var pendingText: String? = null
    private var pendingLocale: Locale = Locale.getDefault()
    private var onDoneCallback: (() -> Unit)? = null
    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    fun speak(
        rawText: String,
        locale: Locale = Locale.getDefault(),
        onFinished: (() -> Unit)? = null
    ) {
        val cleaned = sanitizeForSpeech(rawText)
        if (cleaned.isEmpty()) {
            onFinished?.invoke()
            return
        }
        onDoneCallback = onFinished
        pendingLocale = locale
        if (tts == null) {
            pendingText = cleaned
            initTts()
            return
        }
        if (!isReady) {
            pendingText = cleaned
            return
        }
        enqueueUtterance(cleaned, locale)
    }

    fun stop() {
        pendingText = null
        onDoneCallback = null
        runCatching { tts?.stop() }
        _isSpeaking.value = false
    }

    private fun initTts() {
        val listener = TextToSpeech.OnInitListener { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.setSpeechRate(1.04f)
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        _isSpeaking.value = true
                    }

                    override fun onDone(utteranceId: String?) {
                        _isSpeaking.value = false
                        val cb = onDoneCallback
                        onDoneCallback = null
                        cb?.invoke()
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        _isSpeaking.value = false
                        val cb = onDoneCallback
                        onDoneCallback = null
                        cb?.invoke()
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        _isSpeaking.value = false
                        val cb = onDoneCallback
                        onDoneCallback = null
                        cb?.invoke()
                    }
                })
                isReady = true
                val queued = pendingText
                pendingText = null
                if (!queued.isNullOrBlank()) {
                    enqueueUtterance(queued, pendingLocale)
                }
            } else {
                onDoneCallback?.invoke()
                onDoneCallback = null
            }
        }
        tts = runCatching {
            TextToSpeech(appContext, listener, "com.google.android.tts")
        }.getOrElse {
            TextToSpeech(appContext, listener)
        }
    }

    private fun enqueueUtterance(text: String, locale: Locale) {
        runCatching { tts?.language = locale }
        val id = UUID.randomUUID().toString()
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, id)
    }

    private fun sanitizeForSpeech(input: String): String {
        return input
            .replace(MarkdownRegex, " ")
            .replace(WhitespaceRegex, " ")
            .trim()
            .take(500)
    }

    private companion object {
        val MarkdownRegex = Regex("[*_`#>]+")
        val WhitespaceRegex = Regex("\\s+")
    }
}
