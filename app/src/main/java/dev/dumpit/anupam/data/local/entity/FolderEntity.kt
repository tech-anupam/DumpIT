package dev.dumpit.anupam.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "folders",
    indices = [
        Index(value = ["normalizedName"], unique = true),
        Index(value = ["parentFolderId"])
    ]
)
data class FolderEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val name: String,
    val normalizedName: String,
    val parentFolderId: Long? = null,
    val isUserCreated: Boolean,
    val createdAt: Long
)
