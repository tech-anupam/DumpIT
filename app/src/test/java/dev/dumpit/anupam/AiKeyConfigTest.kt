package dev.dumpit.anupam

import dev.dumpit.anupam.data.ai.AiKeyConfig
import dev.dumpit.anupam.domain.model.UserSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiKeyConfigTest {

    private val config = AiKeyConfig()

    @Test
    fun defaultsAreUsedWhenCustomKeysBlank() {
        val settings = UserSettings()
        assertFalse(config.hasCustomOverride(settings))
        assertEquals(BuildConfig.DEFAULT_GEMINI_KEY, config.effectiveGeminiKey(settings))
        assertEquals(BuildConfig.DEFAULT_GROQ_KEY, config.effectiveGroqKey(settings))
    }

    @Test
    fun customKeysOverrideDefaults() {
        val settings = UserSettings(
            customGeminiKey = "  custom-gem-key  ",
            customGroqKey = "custom-groq-key"
        )
        assertTrue(config.hasCustomOverride(settings))
        assertEquals("custom-gem-key", config.effectiveGeminiKey(settings))
        assertEquals("custom-groq-key", config.effectiveGroqKey(settings))
    }
}
