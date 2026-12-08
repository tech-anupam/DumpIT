package dev.dumpit.anupam.data.repository

import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.map
import dev.dumpit.anupam.data.local.dao.ItemDao
import dev.dumpit.anupam.data.local.entity.ItemEntity
import dev.dumpit.anupam.data.local.mapper.toDomain
import dev.dumpit.anupam.di.IoDispatcher
import dev.dumpit.anupam.domain.model.Item
import dev.dumpit.anupam.domain.model.ItemStatus
import dev.dumpit.anupam.domain.model.ProcessingStage
import dev.dumpit.anupam.domain.model.ResearchSource
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

interface ItemRepository {
    fun observeTodayReminders(endOfDayMillis: Long): Flow<List<Item>>
    fun observeRecentItems(limit: Int = 20): Flow<List<Item>>
    fun observeInboxItems(): Flow<List<Item>>
    fun observeArchivedItems(): Flow<List<Item>>
    fun pagedItemsByFolder(folderId: Long): Flow<PagingData<Item>>
    fun pagedSearchActive(query: String): Flow<PagingData<Item>>
    fun pagedArchivedItems(query: String): Flow<PagingData<Item>>
    fun observeItem(itemId: Long): Flow<Item?>
    suspend fun getItemById(itemId: Long): Item?
    suspend fun getActiveFutureReminders(nowMillis: Long): List<Item>
    suspend fun createTextCapture(rawText: String, nowMillis: Long = System.currentTimeMillis()): Long
    suspend fun createVoiceCapture(
        transcript: String,
        audioPath: String?,
        audioDurationMs: Long?,
        nowMillis: Long = System.currentTimeMillis()
    ): Long
    suspend fun updateProcessingStage(itemId: Long, stage: ProcessingStage)
    suspend fun applyAiAnalysis(
        itemId: Long,
        title: String,
        targetFolderId: Long,
        tags: List<String>,
        summary: String,
        reminderAt: Long?,
        nextStage: ProcessingStage
    )
    suspend fun saveResearchResult(
        itemId: Long,
        researchText: String,
        researchSources: List<ResearchSource>,
        researchedAt: Long = System.currentTimeMillis()
    )
    suspend fun moveItemToFolder(itemId: Long, folderId: Long)
    suspend fun completeAndArchive(itemId: Long, nowMillis: Long = System.currentTimeMillis())
    suspend fun snoozeReminder(itemId: Long, newReminderAt: Long)
    suspend fun restoreFromArchive(itemId: Long)
    suspend fun permanentlyDeleteItem(itemId: Long)
    suspend fun archiveExpiredReminders(nowMillis: Long = System.currentTimeMillis()): Int
    suspend fun purgeArchivedBefore(cutoffMillis: Long): Int
}

@Singleton
class RoomItemRepository @Inject constructor(
    private val itemDao: ItemDao,
    private val folderRepository: FolderRepository,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : ItemRepository {

    override fun observeTodayReminders(endOfDayMillis: Long): Flow<List<Item>> {
        return itemDao.observeTodayReminders(endOfDayMillis).map { rows ->
            rows.map { it.toDomain() }
        }
    }

    override fun observeRecentItems(limit: Int): Flow<List<Item>> {
        return itemDao.observeRecentActive(limit).map { rows ->
            rows.map { it.toDomain() }
        }
    }

    override fun observeInboxItems(): Flow<List<Item>> {
        return kotlinx.coroutines.flow.flow {
            val inbox = folderRepository.getInboxFolder()
            itemDao.observeActiveByFolder(inbox.id).collect { rows ->
                emit(rows.map { it.toDomain() })
            }
        }
    }

    override fun observeArchivedItems(): Flow<List<Item>> {
        return itemDao.observeArchived().map { rows ->
            rows.map { it.toDomain() }
        }
    }

    override fun pagedItemsByFolder(folderId: Long): Flow<PagingData<Item>> {
        return Pager(
            config = PagingConfig(pageSize = 30, enablePlaceholders = false),
            pagingSourceFactory = { itemDao.pagingActiveByFolder(folderId) }
        ).flow.map { pagingData -> pagingData.map { it.toDomain() } }
    }

    override fun pagedSearchActive(query: String): Flow<PagingData<Item>> {
        return Pager(
            config = PagingConfig(pageSize = 30, enablePlaceholders = false),
            pagingSourceFactory = { itemDao.pagingSearchActive(query.trim()) }
        ).flow.map { pagingData -> pagingData.map { it.toDomain() } }
    }

    override fun pagedArchivedItems(query: String): Flow<PagingData<Item>> {
        return Pager(
            config = PagingConfig(pageSize = 30, enablePlaceholders = false),
            pagingSourceFactory = { itemDao.pagingArchived(query.trim()) }
        ).flow.map { pagingData -> pagingData.map { it.toDomain() } }
    }

    override fun observeItem(itemId: Long): Flow<Item?> {
        return itemDao.observeById(itemId).map { it?.toDomain() }
    }

    override suspend fun getItemById(itemId: Long): Item? = withContext(ioDispatcher) {
        val entity = itemDao.getById(itemId) ?: return@withContext null
        val folderName = folderRepository.getFolderById(entity.folderId)?.name ?: "Inbox"
        Item(
            id = entity.id,
            title = entity.title,
            folderId = entity.folderId,
            folderName = folderName,
            tags = entity.tags,
            summary = entity.summary,
            rawText = entity.rawText,
            transcript = entity.transcript,
            audioPath = entity.audioPath,
            audioDurationMs = entity.audioDurationMs,
            reminderAt = entity.reminderAt,
            status = entity.status,
            archivedAt = entity.archivedAt,
            researchText = entity.researchText,
            researchSources = entity.researchSources,
            researchedAt = entity.researchedAt,
            createdAt = entity.createdAt,
            isFolderManuallySet = entity.isFolderManuallySet,
            processingStage = entity.processingStage
        )
    }

    override suspend fun getActiveFutureReminders(nowMillis: Long): List<Item> =
        withContext(ioDispatcher) {
            itemDao.getActiveFutureReminders(nowMillis).map { entity ->
                val folderName = folderRepository.getFolderById(entity.folderId)?.name ?: "Reminders"
                Item(
                    id = entity.id,
                    title = entity.title,
                    folderId = entity.folderId,
                    folderName = folderName,
                    tags = entity.tags,
                    summary = entity.summary,
                    rawText = entity.rawText,
                    transcript = entity.transcript,
                    audioPath = entity.audioPath,
                    audioDurationMs = entity.audioDurationMs,
                    reminderAt = entity.reminderAt,
                    status = entity.status,
                    archivedAt = entity.archivedAt,
                    researchText = entity.researchText,
                    researchSources = entity.researchSources,
                    researchedAt = entity.researchedAt,
                    createdAt = entity.createdAt,
                    isFolderManuallySet = entity.isFolderManuallySet,
                    processingStage = entity.processingStage
                )
            }
        }

    override suspend fun createTextCapture(rawText: String, nowMillis: Long): Long =
        withContext(ioDispatcher) {
            val cleaned = rawText.trim()
            require(cleaned.isNotEmpty()) { "Capture text cannot be blank" }
            val inbox = folderRepository.getInboxFolder()
            val derivedTitle = deriveTitle(cleaned)
            itemDao.insert(
                ItemEntity(
                    title = derivedTitle,
                    folderId = inbox.id,
                    summary = cleaned,
                    rawText = cleaned,
                    status = ItemStatus.ACTIVE,
                    createdAt = nowMillis,
                    processingStage = ProcessingStage.IDLE
                )
            )
        }

    override suspend fun createVoiceCapture(
        transcript: String,
        audioPath: String?,
        audioDurationMs: Long?,
        nowMillis: Long
    ): Long = withContext(ioDispatcher) {
        val cleaned = transcript.trim()
        val inbox = folderRepository.getInboxFolder()
        val fallbackTitle = if (cleaned.isNotEmpty()) deriveTitle(cleaned) else "Voice note"
        itemDao.insert(
            ItemEntity(
                title = fallbackTitle,
                folderId = inbox.id,
                summary = cleaned.ifEmpty { "Audio recording" },
                rawText = cleaned,
                transcript = cleaned,
                audioPath = audioPath,
                audioDurationMs = audioDurationMs,
                status = ItemStatus.ACTIVE,
                createdAt = nowMillis,
                processingStage = ProcessingStage.IDLE
            )
        )
    }

    override suspend fun updateProcessingStage(itemId: Long, stage: ProcessingStage) =
        withContext(ioDispatcher) {
            itemDao.updateProcessingStage(itemId, stage)
        }

    override suspend fun applyAiAnalysis(
        itemId: Long,
        title: String,
        targetFolderId: Long,
        tags: List<String>,
        summary: String,
        reminderAt: Long?,
        nextStage: ProcessingStage
    ) = withContext(ioDispatcher) {
        val existing = itemDao.getById(itemId) ?: return@withContext
        val resolvedFolderId = if (existing.isFolderManuallySet) {
            existing.folderId
        } else {
            targetFolderId
        }
        itemDao.updateAnalysis(
            itemId = itemId,
            title = title.trim().ifEmpty { existing.title },
            folderId = resolvedFolderId,
            tags = tags.map { it.trim() }.filter { it.isNotEmpty() }.distinct(),
            summary = summary.trim().ifEmpty { existing.summary },
            reminderAt = reminderAt,
            stage = nextStage
        )
    }

    override suspend fun saveResearchResult(
        itemId: Long,
        researchText: String,
        researchSources: List<ResearchSource>,
        researchedAt: Long
    ) = withContext(ioDispatcher) {
        itemDao.updateResearch(
            itemId = itemId,
            researchText = researchText,
            researchSources = researchSources,
            researchedAt = researchedAt,
            stage = ProcessingStage.READY
        )
    }

    override suspend fun moveItemToFolder(itemId: Long, folderId: Long) = withContext(ioDispatcher) {
        itemDao.updateFolder(itemId = itemId, targetFolderId = folderId, manualOverride = true)
    }

    override suspend fun completeAndArchive(itemId: Long, nowMillis: Long) =
        withContext(ioDispatcher) {
            itemDao.markArchived(itemId = itemId, archivedAt = nowMillis)
        }

    override suspend fun snoozeReminder(itemId: Long, newReminderAt: Long) =
        withContext(ioDispatcher) {
            itemDao.updateReminder(itemId = itemId, reminderAt = newReminderAt)
        }

    override suspend fun restoreFromArchive(itemId: Long) = withContext(ioDispatcher) {
        itemDao.restoreToActive(itemId)
    }

    override suspend fun permanentlyDeleteItem(itemId: Long) = withContext(ioDispatcher) {
        val existing = itemDao.getById(itemId) ?: return@withContext
        deleteAudioFileIfExists(existing.audioPath)
        itemDao.deleteById(itemId)
    }

    override suspend fun archiveExpiredReminders(nowMillis: Long): Int =
        withContext(ioDispatcher) {
            itemDao.archiveExpiredReminders(nowMillis)
        }

    override suspend fun purgeArchivedBefore(cutoffMillis: Long): Int =
        withContext(ioDispatcher) {
            val expiredItems = itemDao.getArchivedBefore(cutoffMillis)
            expiredItems.forEach { entity ->
                deleteAudioFileIfExists(entity.audioPath)
                itemDao.deleteById(entity.id)
            }
            expiredItems.size
        }

    private fun deleteAudioFileIfExists(audioPath: String?) {
        if (audioPath.isNullOrBlank()) return
        runCatching {
            val file = File(audioPath)
            if (file.exists()) {
                file.delete()
            }
        }
    }

    private fun deriveTitle(text: String): String {
        val firstLine = text.lineSequence().firstOrNull()?.trim().orEmpty()
        if (firstLine.length <= 48) return firstLine
        return firstLine.take(45).trimEnd() + "..."
    }
}
