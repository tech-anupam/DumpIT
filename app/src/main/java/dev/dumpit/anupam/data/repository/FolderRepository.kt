package dev.dumpit.anupam.data.repository

import androidx.room.withTransaction
import dev.dumpit.anupam.data.local.DumpItDatabase
import dev.dumpit.anupam.data.local.dao.FolderDao
import dev.dumpit.anupam.data.local.dao.ItemDao
import dev.dumpit.anupam.data.local.entity.FolderEntity
import dev.dumpit.anupam.data.local.mapper.toDomain
import dev.dumpit.anupam.di.IoDispatcher
import dev.dumpit.anupam.domain.model.DefaultFolder
import dev.dumpit.anupam.domain.model.Folder
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

interface FolderRepository {
    fun observeFolders(): Flow<List<Folder>>
    suspend fun ensureDefaultFolders()
    suspend fun getInboxFolder(): Folder
    suspend fun getFolderById(folderId: Long): Folder?
    suspend fun getOrCreateFolder(
        name: String,
        isUserCreated: Boolean,
        parentFolderId: Long? = null
    ): Folder
    suspend fun renameFolder(folderId: Long, newName: String): Result<Unit>
    suspend fun mergeFolders(sourceFolderId: Long, targetFolderId: Long): Result<Unit>
    suspend fun moveFolder(folderId: Long, newParentFolderId: Long?): Result<Unit>
    suspend fun deleteFolder(folderId: Long): Result<Unit>
}

@Singleton
class RoomFolderRepository @Inject constructor(
    private val database: DumpItDatabase,
    private val folderDao: FolderDao,
    private val itemDao: ItemDao,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : FolderRepository {

    override fun observeFolders(): Flow<List<Folder>> {
        return folderDao.observeFoldersWithCounts().map { rows ->
            rows.map { it.toDomain() }
        }
    }

    override suspend fun ensureDefaultFolders() = withContext(ioDispatcher) {
        val now = System.currentTimeMillis()
        database.withTransaction {
            DefaultFolder.entries.forEach { defaultFolder ->
                val clean = cleanDisplayName(defaultFolder.folderName)
                val normalized = normalizeName(clean)
                if (folderDao.getByNormalizedName(normalized) == null) {
                    folderDao.insertIgnore(
                        FolderEntity(
                            name = clean,
                            normalizedName = normalized,
                            parentFolderId = null,
                            isUserCreated = false,
                            createdAt = now
                        )
                    )
                }
            }
        }
    }

    override suspend fun getInboxFolder(): Folder = withContext(ioDispatcher) {
        ensureDefaultFolders()
        val inboxName = DefaultFolder.INBOX.folderName
        val entity = folderDao.getByNormalizedName(normalizeName(inboxName))
            ?: error("Inbox folder unavailable")
        entity.toEmptyDomain()
    }

    override suspend fun getFolderById(folderId: Long): Folder? = withContext(ioDispatcher) {
        folderDao.getById(folderId)?.toEmptyDomain()
    }

    override suspend fun getOrCreateFolder(
        name: String,
        isUserCreated: Boolean,
        parentFolderId: Long?
    ): Folder = withContext(ioDispatcher) {
        ensureDefaultFolders()
        val cleanName = cleanDisplayName(name)
        if (cleanName.isEmpty()) return@withContext getInboxFolder()
        val normalized = normalizeName(cleanName)

        database.withTransaction {
            val existing = folderDao.getByNormalizedName(normalized)
            if (existing != null) {
                return@withTransaction existing.toEmptyDomain()
            }

            val resolvedParentId = resolveValidParentId(parentFolderId)
            val entity = FolderEntity(
                name = cleanName,
                normalizedName = normalized,
                parentFolderId = resolvedParentId,
                isUserCreated = isUserCreated,
                createdAt = System.currentTimeMillis()
            )
            val insertedId = folderDao.insertIgnore(entity)
            val finalEntity = if (insertedId > 0L) {
                entity.copy(id = insertedId)
            } else {
                folderDao.getByNormalizedName(normalized)
                    ?: error("Folder creation conflict for $cleanName")
            }
            finalEntity.toEmptyDomain()
        }
    }

    override suspend fun renameFolder(folderId: Long, newName: String): Result<Unit> =
        withContext(ioDispatcher) {
            runCatching {
                val cleanName = cleanDisplayName(newName)
                require(cleanName.isNotEmpty()) { "Folder name cannot be blank" }
                val normalized = normalizeName(cleanName)

                database.withTransaction {
                    val existing = folderDao.getById(folderId)
                        ?: error("Folder not found")
                    require(existing.normalizedName != normalizeName(DefaultFolder.INBOX.folderName)) {
                        "Inbox cannot be renamed"
                    }
                    val duplicate = folderDao.getByNormalizedName(normalized)
                    require(duplicate == null || duplicate.id == folderId) {
                        "A folder named \"$cleanName\" already exists"
                    }
                    folderDao.update(
                        existing.copy(
                            name = cleanName,
                            normalizedName = normalized
                        )
                    )
                }
            }
        }

    override suspend fun mergeFolders(
        sourceFolderId: Long,
        targetFolderId: Long
    ): Result<Unit> = withContext(ioDispatcher) {
        runCatching {
            require(sourceFolderId != targetFolderId) { "Select a different target folder" }
            database.withTransaction {
                val source = folderDao.getById(sourceFolderId) ?: error("Source folder not found")
                val target = folderDao.getById(targetFolderId) ?: error("Target folder not found")
                require(source.normalizedName != normalizeName(DefaultFolder.INBOX.folderName)) {
                    "Inbox cannot be merged away"
                }

                itemDao.reassignFolderItems(source.id, target.id)
                val childTargetParent = target.parentFolderId ?: target.id
                folderDao.reparentChildren(source.id, childTargetParent)
                folderDao.deleteById(source.id)
            }
        }
    }

    override suspend fun moveFolder(
        folderId: Long,
        newParentFolderId: Long?
    ): Result<Unit> = withContext(ioDispatcher) {
        runCatching {
            database.withTransaction {
                val folder = folderDao.getById(folderId) ?: error("Folder not found")
                require(folder.normalizedName != normalizeName(DefaultFolder.INBOX.folderName)) {
                    "Inbox cannot be moved inside another folder"
                }
                if (newParentFolderId == null) {
                    folderDao.updateParentFolder(folderId, null)
                    return@withTransaction
                }
                require(newParentFolderId != folderId) { "Folder cannot be its own parent" }
                val childCount = folderDao.countChildren(folderId)
                require(childCount == 0) { "Only one level of subfolders is allowed" }
                val parent = folderDao.getById(newParentFolderId) ?: error("Parent folder not found")
                require(parent.parentFolderId == null) { "Only one level of subfolders is allowed" }
                folderDao.updateParentFolder(folderId, parent.id)
            }
        }
    }

    override suspend fun deleteFolder(folderId: Long): Result<Unit> = withContext(ioDispatcher) {
        runCatching {
            val inbox = getInboxFolder()
            database.withTransaction {
                val folder = folderDao.getById(folderId) ?: error("Folder not found")
                require(folder.normalizedName != normalizeName(DefaultFolder.INBOX.folderName)) {
                    "Inbox cannot be deleted"
                }
                itemDao.reassignFolderItems(folderId, inbox.id)
                folderDao.reparentChildren(folderId, null)
                folderDao.deleteById(folderId)
            }
        }
    }

    private suspend fun resolveValidParentId(parentFolderId: Long?): Long? {
        if (parentFolderId == null) return null
        val parent = folderDao.getById(parentFolderId) ?: return null
        return parent.parentFolderId ?: parent.id
    }

    private fun cleanDisplayName(raw: String): String {
        return raw.trim().replace(WhitespaceRegex, " ")
    }

    private fun normalizeName(cleanName: String): String {
        return cleanName.lowercase(Locale.ROOT)
    }

    private fun FolderEntity.toEmptyDomain(): Folder {
        return Folder(
            id = id,
            name = name,
            parentFolderId = parentFolderId,
            isUserCreated = isUserCreated,
            itemCount = 0,
            createdAt = createdAt
        )
    }

    private companion object {
        val WhitespaceRegex = Regex("\\s+")
    }
}
