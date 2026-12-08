package dev.dumpit.anupam.domain.model

enum class LanguageMode(val label: String, val speechTag: String?) {
    AUTO("Auto (English & Hinglish)", null),
    ENGLISH("English", "en"),
    HINDI("Hindi", "hi")
}
