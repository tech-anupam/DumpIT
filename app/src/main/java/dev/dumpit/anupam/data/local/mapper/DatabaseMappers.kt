package dev.dumpit.anupam.data.local.mapper

import dev.dumpit.anupam.data.local.dao.FolderWithCountRow
import dev.dumpit.anupam.data.local.dao.ItemWithFolderRow
import dev.dumpit.anupam.domain.model.Folder
import dev.dumpit.anupam.domain.model.Item

fun FolderWithCountRow.toDomain(): Folder {
    return Folder(
        id = folder.id,
        name = folder.name,
        parentFolderId = folder.parentFolderId,
        isUserCreated = folder.isUserCreated,
        itemCount = itemCount,
        createdAt = folder.createdAt
    )
}

fun ItemWithFolderRow.toDomain(): Item {
    return Item(
        id = item.id,
        title = item.title,
        folderId = item.folderId,
        folderName = folderName,
        tags = item.tags,
        summary = item.summary,
        rawText = item.rawText,
        transcript = item.transcript,
        audioPath = item.audioPath,
        audioDurationMs = item.audioDurationMs,
        reminderAt = item.reminderAt,
        status = item.status,
        archivedAt = item.archivedAt,
        researchText = item.researchText,
        researchSources = item.researchSources,
        researchedAt = item.researchedAt,
        createdAt = item.createdAt,
        isFolderManuallySet = item.isFolderManuallySet,
        processingStage = item.processingStage
    )
}
