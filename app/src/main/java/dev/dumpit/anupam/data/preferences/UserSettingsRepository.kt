package dev.dumpit.anupam.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import dev.dumpit.anupam.domain.model.LanguageMode
import dev.dumpit.anupam.domain.model.ThemeMode
import dev.dumpit.anupam.domain.model.UserSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

interface UserSettingsRepository {
    val settingsFlow: Flow<UserSettings>
    suspend fun setThemeMode(themeMode: ThemeMode)
    suspend fun setDynamicColor(enabled: Boolean)
    suspend fun setApiKeyOverrides(geminiKey: String, groqKey: String)
    suspend fun setAutoArchivePurgeDays(days: Int)
    suspend fun setSpeakAiReplies(enabled: Boolean)
    suspend fun setSpeakReminders(enabled: Boolean)
    suspend fun setLanguageMode(languageMode: LanguageMode)
    suspend fun markBatteryPromptShown()
}

@Singleton
class DataStoreUserSettingsRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>
) : UserSettingsRepository {

    override val settingsFlow: Flow<UserSettings> = dataStore.data.map { preferences ->
        val rawThemeMode = preferences[KEY_THEME_MODE] ?: ThemeMode.DARK.name
        val themeMode = ThemeMode.entries.firstOrNull { it.name == rawThemeMode } ?: ThemeMode.DARK
        val rawLanguage = preferences[KEY_LANGUAGE_MODE] ?: LanguageMode.AUTO.name
        val languageMode = LanguageMode.entries.firstOrNull { it.name == rawLanguage }
            ?: LanguageMode.AUTO
        UserSettings(
            themeMode = themeMode,
            dynamicColor = preferences[KEY_DYNAMIC_COLOR] ?: false,
            customGeminiKey = preferences[KEY_CUSTOM_GEMINI] ?: "",
            customGroqKey = preferences[KEY_CUSTOM_GROQ] ?: "",
            autoArchivePurgeDays = preferences[KEY_PURGE_DAYS] ?: 30,
            speakAiReplies = preferences[KEY_SPEAK_AI_REPLIES] ?: true,
            speakReminders = preferences[KEY_SPEAK_REMINDERS] ?: true,
            languageMode = languageMode,
            hasShownBatteryPrompt = preferences[KEY_BATTERY_PROMPT_SHOWN] ?: false
        )
    }

    override suspend fun setThemeMode(themeMode: ThemeMode) {
        dataStore.edit { preferences ->
            preferences[KEY_THEME_MODE] = themeMode.name
        }
    }

    override suspend fun setDynamicColor(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[KEY_DYNAMIC_COLOR] = enabled
        }
    }

    override suspend fun setApiKeyOverrides(geminiKey: String, groqKey: String) {
        dataStore.edit { preferences ->
            val trimmedGemini = geminiKey.trim()
            val trimmedGroq = groqKey.trim()
            if (trimmedGemini.isEmpty()) {
                preferences.remove(KEY_CUSTOM_GEMINI)
            } else {
                preferences[KEY_CUSTOM_GEMINI] = trimmedGemini
            }
            if (trimmedGroq.isEmpty()) {
                preferences.remove(KEY_CUSTOM_GROQ)
            } else {
                preferences[KEY_CUSTOM_GROQ] = trimmedGroq
            }
        }
    }

    override suspend fun setAutoArchivePurgeDays(days: Int) {
        dataStore.edit { preferences ->
            preferences[KEY_PURGE_DAYS] = days
        }
    }

    override suspend fun setSpeakAiReplies(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[KEY_SPEAK_AI_REPLIES] = enabled
        }
    }

    override suspend fun setSpeakReminders(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[KEY_SPEAK_REMINDERS] = enabled
        }
    }

    override suspend fun setLanguageMode(languageMode: LanguageMode) {
        dataStore.edit { preferences ->
            preferences[KEY_LANGUAGE_MODE] = languageMode.name
        }
    }

    override suspend fun markBatteryPromptShown() {
        dataStore.edit { preferences ->
            preferences[KEY_BATTERY_PROMPT_SHOWN] = true
        }
    }

    private companion object {
        val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        val KEY_DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val KEY_CUSTOM_GEMINI = stringPreferencesKey("custom_gemini_key")
        val KEY_CUSTOM_GROQ = stringPreferencesKey("custom_groq_key")
        val KEY_PURGE_DAYS = intPreferencesKey("auto_archive_purge_days")
        val KEY_SPEAK_AI_REPLIES = booleanPreferencesKey("speak_ai_replies")
        val KEY_SPEAK_REMINDERS = booleanPreferencesKey("speak_reminders")
        val KEY_LANGUAGE_MODE = stringPreferencesKey("language_mode")
        val KEY_BATTERY_PROMPT_SHOWN = booleanPreferencesKey("battery_prompt_shown")
    }
}
