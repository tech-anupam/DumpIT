package dev.dumpit.anupam.data.local.dao

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import dev.dumpit.anupam.data.local.entity.FolderEntity
import kotlinx.coroutines.flow.Flow

data class FolderWithCountRow(
    @Embedded val folder: FolderEntity,
    val itemCount: Int
)

@Dao
interface FolderDao {

    @Query(
        """
        SELECT f.*, COUNT(DISTINCT i.id) AS itemCount
        FROM folders f
        LEFT JOIN folders child ON child.parentFolderId = f.id
        LEFT JOIN items i ON (i.folderId = f.id OR i.folderId = child.id) AND i.status = 'ACTIVE'
        GROUP BY f.id
        ORDER BY f.isUserCreated ASC, f.id ASC
        """
    )
    fun observeFoldersWithCounts(): Flow<List<FolderWithCountRow>>

    @Query("SELECT * FROM folders WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): FolderEntity?

    @Query("SELECT * FROM folders WHERE normalizedName = :normalizedName LIMIT 1")
    suspend fun getByNormalizedName(normalizedName: String): FolderEntity?

    @Query("SELECT COUNT(*) FROM folders WHERE parentFolderId = :folderId")
    suspend fun countChildren(folderId: Long): Int

    @Query("UPDATE folders SET parentFolderId = :newParentId WHERE parentFolderId = :oldParentId")
    suspend fun reparentChildren(oldParentId: Long, newParentId: Long?)

    @Query("UPDATE folders SET parentFolderId = :newParentId WHERE id = :folderId")
    suspend fun updateParentFolder(folderId: Long, newParentId: Long?)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(folder: FolderEntity): Long

    @Update
    suspend fun update(folder: FolderEntity)

    @Query("DELETE FROM folders WHERE id = :folderId")
    suspend fun deleteById(folderId: Long)
}
