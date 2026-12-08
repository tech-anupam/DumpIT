package dev.dumpit.anupam.domain.model

import androidx.compose.runtime.Immutable

@Immutable
data class Folder(
    val id: Long,
    val name: String,
    val parentFolderId: Long?,
    val isUserCreated: Boolean,
    val itemCount: Int,
    val createdAt: Long
)
