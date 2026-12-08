package dev.dumpit.anupam.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
sealed interface DumpItRoute {
    @Serializable
    data object Home : DumpItRoute

    @Serializable
    data object Search : DumpItRoute

    @Serializable
    data object Inbox : DumpItRoute

    @Serializable
    data object Archive : DumpItRoute

    @Serializable
    data object Settings : DumpItRoute

    @Serializable
    data class FolderDetail(val folderId: Long) : DumpItRoute

    @Serializable
    data class ItemDetail(val itemId: Long) : DumpItRoute
}
