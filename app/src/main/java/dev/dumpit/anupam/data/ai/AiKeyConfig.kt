package dev.dumpit.anupam.data.ai

import dev.dumpit.anupam.BuildConfig
import dev.dumpit.anupam.domain.model.UserSettings
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AiKeyConfig @Inject constructor() {

    fun effectiveGeminiKey(settings: UserSettings): String {
        return settings.customGeminiKey.trim().ifEmpty { BuildConfig.DEFAULT_GEMINI_KEY }
    }

    fun effectiveGroqKey(settings: UserSettings): String {
        return settings.customGroqKey.trim().ifEmpty { BuildConfig.DEFAULT_GROQ_KEY }
    }

    fun hasCustomOverride(settings: UserSettings): Boolean {
        return settings.customGeminiKey.isNotBlank() || settings.customGroqKey.isNotBlank()
    }

    fun maskedSuffix(key: String): String {
        if (key.isBlank()) return "Not set"
        if (key.length <= 4) return "Set"
        return "••••" + key.takeLast(4)
    }
}
