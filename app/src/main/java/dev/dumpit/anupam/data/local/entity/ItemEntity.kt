package dev.dumpit.anupam.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import dev.dumpit.anupam.domain.model.ItemStatus
import dev.dumpit.anupam.domain.model.ProcessingStage
import dev.dumpit.anupam.domain.model.ResearchSource

@Entity(
    tableName = "items",
    foreignKeys = [
        ForeignKey(
            entity = FolderEntity::class,
            parentColumns = ["id"],
            childColumns = ["folderId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["status"]),
        Index(value = ["reminderAt"]),
        Index(value = ["folderId"]),
        Index(value = ["status", "createdAt"]),
        Index(value = ["status", "archivedAt"])
    ]
)
data class ItemEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val title: String,
    val folderId: Long,
    val tags: List<String> = emptyList(),
    val summary: String = "",
    val rawText: String,
    val transcript: String = "",
    val audioPath: String? = null,
    val audioDurationMs: Long? = null,
    val reminderAt: Long? = null,
    val status: ItemStatus = ItemStatus.ACTIVE,
    val archivedAt: Long? = null,
    val researchText: String? = null,
    val researchSources: List<ResearchSource> = emptyList(),
    val researchedAt: Long? = null,
    val createdAt: Long,
    val isFolderManuallySet: Boolean = false,
    val processingStage: ProcessingStage = ProcessingStage.IDLE
)
