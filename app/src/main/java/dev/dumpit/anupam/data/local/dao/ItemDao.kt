package dev.dumpit.anupam.data.local.dao

import androidx.paging.PagingSource
import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import dev.dumpit.anupam.data.local.entity.ItemEntity
import dev.dumpit.anupam.domain.model.ProcessingStage
import dev.dumpit.anupam.domain.model.ResearchSource
import kotlinx.coroutines.flow.Flow

data class ItemWithFolderRow(
    @Embedded val item: ItemEntity,
    val folderName: String
)

@Dao
interface ItemDao {

    @Query(
        """
        SELECT i.*, f.name AS folderName
        FROM items i
        INNER JOIN folders f ON f.id = i.folderId
        WHERE i.status = 'ACTIVE' AND i.reminderAt IS NOT NULL AND i.reminderAt <= :endOfDayMillis
        ORDER BY i.reminderAt ASC
        """
    )
    fun observeTodayReminders(endOfDayMillis: Long): Flow<List<ItemWithFolderRow>>

    @Query(
        """
        SELECT i.*, f.name AS folderName
        FROM items i
        INNER JOIN folders f ON f.id = i.folderId
        WHERE i.status = 'ACTIVE'
        ORDER BY i.createdAt DESC
        LIMIT :limit
        """
    )
    fun observeRecentActive(limit: Int): Flow<List<ItemWithFolderRow>>

    @Query(
        """
        SELECT i.*, f.name AS folderName
        FROM items i
        INNER JOIN folders f ON f.id = i.folderId
        WHERE i.status = 'ACTIVE' AND i.folderId = :folderId
        ORDER BY i.createdAt DESC
        """
    )
    fun observeActiveByFolder(folderId: Long): Flow<List<ItemWithFolderRow>>

    @Query(
        """
        SELECT i.*, f.name AS folderName
        FROM items i
        INNER JOIN folders f ON f.id = i.folderId
        WHERE i.status = 'ACTIVE' AND i.folderId = :folderId
        ORDER BY i.createdAt DESC
        """
    )
    fun pagingActiveByFolder(folderId: Long): PagingSource<Int, ItemWithFolderRow>

    @Query(
        """
        SELECT i.*, f.name AS folderName
        FROM items i
        INNER JOIN folders f ON f.id = i.folderId
        WHERE i.status = 'ACTIVE' AND (
            :query = '' OR
            i.title LIKE '%' || :query || '%' OR
            i.summary LIKE '%' || :query || '%' OR
            i.rawText LIKE '%' || :query || '%' OR
            i.transcript LIKE '%' || :query || '%' OR
            i.tags LIKE '%' || :query || '%' OR
            f.name LIKE '%' || :query || '%'
        )
        ORDER BY i.createdAt DESC
        """
    )
    fun pagingSearchActive(query: String): PagingSource<Int, ItemWithFolderRow>

    @Query(
        """
        SELECT i.*, f.name AS folderName
        FROM items i
        INNER JOIN folders f ON f.id = i.folderId
        WHERE i.status = 'ARCHIVED' AND (
            :query = '' OR
            i.title LIKE '%' || :query || '%' OR
            i.summary LIKE '%' || :query || '%' OR
            i.rawText LIKE '%' || :query || '%' OR
            f.name LIKE '%' || :query || '%'
        )
        ORDER BY COALESCE(i.archivedAt, i.createdAt) DESC
        """
    )
    fun pagingArchived(query: String): PagingSource<Int, ItemWithFolderRow>

    @Query(
        """
        SELECT i.*, f.name AS folderName
        FROM items i
        INNER JOIN folders f ON f.id = i.folderId
        WHERE i.status = 'ARCHIVED'
        ORDER BY COALESCE(i.archivedAt, i.createdAt) DESC
        """
    )
    fun observeArchived(): Flow<List<ItemWithFolderRow>>

    @Query(
        """
        SELECT i.*, f.name AS folderName
        FROM items i
        INNER JOIN folders f ON f.id = i.folderId
        WHERE i.id = :itemId
        LIMIT 1
        """
    )
    fun observeById(itemId: Long): Flow<ItemWithFolderRow?>

    @Query("SELECT * FROM items WHERE id = :itemId LIMIT 1")
    suspend fun getById(itemId: Long): ItemEntity?

    @Query("SELECT * FROM items WHERE status = 'ACTIVE' AND reminderAt IS NOT NULL AND reminderAt > :nowMillis")
    suspend fun getActiveFutureReminders(nowMillis: Long): List<ItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: ItemEntity): Long

    @Query("UPDATE items SET folderId = :targetFolderId, isFolderManuallySet = :manualOverride WHERE id = :itemId")
    suspend fun updateFolder(itemId: Long, targetFolderId: Long, manualOverride: Boolean)

    @Query("UPDATE items SET folderId = :targetFolderId WHERE folderId = :sourceFolderId")
    suspend fun reassignFolderItems(sourceFolderId: Long, targetFolderId: Long)

    @Query("UPDATE items SET processingStage = :stage WHERE id = :itemId")
    suspend fun updateProcessingStage(itemId: Long, stage: ProcessingStage)

    @Query(
        """
        UPDATE items
        SET title = :title,
            folderId = :folderId,
            tags = :tags,
            summary = :summary,
            reminderAt = :reminderAt,
            processingStage = :stage
        WHERE id = :itemId
        """
    )
    suspend fun updateAnalysis(
        itemId: Long,
        title: String,
        folderId: Long,
        tags: List<String>,
        summary: String,
        reminderAt: Long?,
        stage: ProcessingStage
    )

    @Query(
        """
        UPDATE items
        SET researchText = :researchText,
            researchSources = :researchSources,
            researchedAt = :researchedAt,
            processingStage = :stage
        WHERE id = :itemId
        """
    )
    suspend fun updateResearch(
        itemId: Long,
        researchText: String,
        researchSources: List<ResearchSource>,
        researchedAt: Long,
        stage: ProcessingStage
    )

    @Query("UPDATE items SET status = 'ARCHIVED', archivedAt = :archivedAt WHERE id = :itemId")
    suspend fun markArchived(itemId: Long, archivedAt: Long)

    @Query("UPDATE items SET status = 'ACTIVE', archivedAt = NULL WHERE id = :itemId")
    suspend fun restoreToActive(itemId: Long)

    @Query("UPDATE items SET reminderAt = :reminderAt WHERE id = :itemId")
    suspend fun updateReminder(itemId: Long, reminderAt: Long?)

    @Query(
        """
        UPDATE items
        SET status = 'ARCHIVED', archivedAt = :nowMillis
        WHERE status = 'ACTIVE' AND reminderAt IS NOT NULL AND reminderAt < :nowMillis
        """
    )
    suspend fun archiveExpiredReminders(nowMillis: Long): Int

    @Query("SELECT * FROM items WHERE status = 'ARCHIVED' AND archivedAt IS NOT NULL AND archivedAt < :cutoffMillis")
    suspend fun getArchivedBefore(cutoffMillis: Long): List<ItemEntity>

    @Query("DELETE FROM items WHERE id = :itemId")
    suspend fun deleteById(itemId: Long)
}
