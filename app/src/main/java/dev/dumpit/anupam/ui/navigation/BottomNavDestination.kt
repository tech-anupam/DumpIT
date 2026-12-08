package dev.dumpit.anupam.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Search
import androidx.compose.ui.graphics.vector.ImageVector

enum class BottomNavDestination(
    val route: DumpItRoute?,
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector
) {
    HOME(
        route = DumpItRoute.Home,
        label = "Home",
        icon = Icons.Outlined.Home,
        selectedIcon = Icons.Rounded.Home
    ),
    SEARCH(
        route = DumpItRoute.Search,
        label = "Search",
        icon = Icons.Rounded.Search,
        selectedIcon = Icons.Rounded.Search
    ),
    CREATE(
        route = null,
        label = "Create",
        icon = Icons.Rounded.Add,
        selectedIcon = Icons.Rounded.Add
    ),
    INBOX(
        route = DumpItRoute.Inbox,
        label = "Inbox",
        icon = Icons.Outlined.Inbox,
        selectedIcon = Icons.Rounded.Inbox
    ),
    ARCHIVE(
        route = DumpItRoute.Archive,
        label = "Saved",
        icon = Icons.Outlined.Inventory2,
        selectedIcon = Icons.Rounded.Inventory2
    )
}
