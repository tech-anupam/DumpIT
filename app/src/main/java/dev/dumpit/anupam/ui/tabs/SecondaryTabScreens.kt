package dev.dumpit.anupam.ui.tabs

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.itemKey
import dev.dumpit.anupam.domain.model.Item
import dev.dumpit.anupam.ui.home.FolderGridCard
import dev.dumpit.anupam.ui.home.FolderSearchEmptyCard
import dev.dumpit.anupam.ui.home.HomeFolderSummary
import dev.dumpit.anupam.ui.home.HomeRecentItem
import dev.dumpit.anupam.ui.home.HomeSearchBar
import dev.dumpit.anupam.ui.home.RecentItemCard
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun SearchTabScreen(
    searchQuery: String,
    folders: List<HomeFolderSummary>,
    pagedResults: LazyPagingItems<Item>,
    bottomNavInset: Dp,
    onQueryChange: (String) -> Unit,
    onSelectFolder: (Long) -> Unit,
    onSelectItem: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val folderRows = folders.chunked(2)

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(
            start = 20.dp,
            end = 20.dp,
            top = 16.dp,
            bottom = bottomNavInset + 16.dp
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "search_title") {
            Text(
                text = "Search",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }
        item(key = "search_input") {
            HomeSearchBar(
                query = searchQuery,
                onQueryChange = onQueryChange,
                placeholder = "Notes, folders, tags"
            )
        }
        if (searchQuery.isNotBlank() && pagedResults.itemCount > 0) {
            item(key = "search_items_heading") {
                Text(
                    text = "Captures",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            items(
                count = pagedResults.itemCount,
                key = pagedResults.itemKey { item -> "search_item_${item.id}" }
            ) { index ->
                val item = pagedResults[index]
                if (item != null) {
                    RecentItemCard(
                        item = HomeRecentItem(
                            id = item.id,
                            title = item.title,
                            summary = item.summary,
                            folderName = item.folderName,
                            createdLabel = formatItemTime(item.createdAt),
                            hasAudio = !item.audioPath.isNullOrBlank()
                        ),
                        onClick = { onSelectItem(item.id) }
                    )
                }
            }
        }
        if (folderRows.isEmpty() && pagedResults.itemCount == 0 && searchQuery.isNotBlank()) {
            item(key = "search_empty") {
                FolderSearchEmptyCard(
                    query = searchQuery,
                    onClearSearch = { onQueryChange("") }
                )
            }
        } else if (folderRows.isNotEmpty()) {
            item(key = "search_folders_heading") {
                Text(
                    text = "Folders",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            items(
                items = folderRows,
                key = { pair -> "search_folder_row_${pair.first().id}" }
            ) { rowPair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FolderGridCard(
                        folder = rowPair[0],
                        onClick = { onSelectFolder(rowPair[0].id) },
                        modifier = Modifier.weight(1f)
                    )
                    if (rowPair.size > 1) {
                        FolderGridCard(
                            folder = rowPair[1],
                            onClick = { onSelectFolder(rowPair[1].id) },
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
fun InboxTabScreen(
    inboxItems: List<Item>,
    bottomNavInset: Dp,
    onSelectItem: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(
            start = 20.dp,
            end = 20.dp,
            top = 16.dp,
            bottom = bottomNavInset + 16.dp
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "inbox_title") {
            Text(
                text = "Inbox",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }
        if (inboxItems.isEmpty()) {
            item(key = "inbox_empty") {
                Text(
                    text = "Inbox clear",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            }
        } else {
            items(
                items = inboxItems,
                key = { item -> "inbox_${item.id}" }
            ) { item ->
                RecentItemCard(
                    item = HomeRecentItem(
                        id = item.id,
                        title = item.title,
                        summary = item.summary,
                        folderName = item.folderName,
                        createdLabel = formatItemTime(item.createdAt),
                        hasAudio = !item.audioPath.isNullOrBlank()
                    ),
                    onClick = { onSelectItem(item.id) }
                )
            }
        }
    }
}

@Composable
fun ArchiveTabScreen(
    searchQuery: String,
    pagedArchived: LazyPagingItems<Item>,
    bottomNavInset: Dp,
    onQueryChange: (String) -> Unit,
    onRestore: (Long) -> Unit,
    onDeletePermanently: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(
            start = 20.dp,
            end = 20.dp,
            top = 16.dp,
            bottom = bottomNavInset + 16.dp
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "archive_title") {
            Text(
                text = "Archive",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }
        item(key = "archive_search") {
            HomeSearchBar(
                query = searchQuery,
                onQueryChange = onQueryChange,
                placeholder = "Search archive"
            )
        }
        if (pagedArchived.itemCount == 0) {
            item(key = "archive_empty") {
                Text(
                    text = if (searchQuery.isBlank()) "No archived items" else "No archive matches",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            }
        } else {
            items(
                count = pagedArchived.itemCount,
                key = pagedArchived.itemKey { item -> "archive_${item.id}" }
            ) { index ->
                val item = pagedArchived[index]
                if (item != null) {
                    ArchivedItemRow(
                        item = item,
                        onRestore = { onRestore(item.id) },
                        onDelete = { onDeletePermanently(item.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ArchivedItemRow(
    item: Item,
    onRestore: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = item.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            IconButton(
                onClick = onRestore,
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Restore,
                    contentDescription = "Restore",
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(18.dp)
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = "Delete permanently",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

private fun formatItemTime(epochMillis: Long): String {
    val formatter = DateTimeFormatter.ofPattern("MMM d · h:mm a", Locale.getDefault())
    return Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).format(formatter)
}
