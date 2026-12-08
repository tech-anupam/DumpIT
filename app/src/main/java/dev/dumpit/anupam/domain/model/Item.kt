package dev.dumpit.anupam.domain.model

import androidx.compose.runtime.Immutable

@Immutable
data class Item(
    val id: Long,
    val title: String,
    val folderId: Long,
    val folderName: String,
    val tags: List<String>,
    val summary: String,
    val rawText: String,
    val transcript: String,
    val audioPath: String?,
    val audioDurationMs: Long?,
    val reminderAt: Long?,
    val status: ItemStatus,
    val archivedAt: Long?,
    val researchText: String?,
    val researchSources: List<ResearchSource>,
    val researchedAt: Long?,
    val createdAt: Long,
    val isFolderManuallySet: Boolean,
    val processingStage: ProcessingStage
)
