package dev.dumpit.anupam.domain.model

data class UserSettings(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val dynamicColor: Boolean = false,
    val customGeminiKey: String = "",
    val customGroqKey: String = "",
    val autoArchivePurgeDays: Int = 30,
    val speakAiReplies: Boolean = true,
    val speakReminders: Boolean = true,
    val languageMode: LanguageMode = LanguageMode.AUTO,
    val hasShownBatteryPrompt: Boolean = false
)
