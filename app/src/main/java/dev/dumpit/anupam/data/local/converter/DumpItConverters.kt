package dev.dumpit.anupam.data.local.converter

import androidx.room.TypeConverter
import dev.dumpit.anupam.domain.model.ItemStatus
import dev.dumpit.anupam.domain.model.ProcessingStage
import dev.dumpit.anupam.domain.model.ResearchSource
import kotlinx.serialization.json.Json

class DumpItConverters {

    private val json = Json { ignoreUnknownKeys = true }

    @TypeConverter
    fun fromStringList(value: List<String>): String {
        return json.encodeToString(value)
    }

    @TypeConverter
    fun toStringList(raw: String): List<String> {
        if (raw.isBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<String>>(raw) }.getOrDefault(emptyList())
    }

    @TypeConverter
    fun fromResearchSources(value: List<ResearchSource>): String {
        return json.encodeToString(value)
    }

    @TypeConverter
    fun toResearchSources(raw: String): List<ResearchSource> {
        if (raw.isBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<ResearchSource>>(raw) }
            .getOrDefault(emptyList())
    }

    @TypeConverter
    fun fromItemStatus(value: ItemStatus): String = value.name

    @TypeConverter
    fun toItemStatus(raw: String): ItemStatus {
        return ItemStatus.entries.firstOrNull { it.name == raw } ?: ItemStatus.ACTIVE
    }

    @TypeConverter
    fun fromProcessingStage(value: ProcessingStage): String = value.name

    @TypeConverter
    fun toProcessingStage(raw: String): ProcessingStage {
        return ProcessingStage.entries.firstOrNull { it.name == raw } ?: ProcessingStage.IDLE
    }
}
