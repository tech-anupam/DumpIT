package dev.dumpit.anupam.ui.folder

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.itemKey
import dev.dumpit.anupam.domain.model.DefaultFolder
import dev.dumpit.anupam.domain.model.Folder
import dev.dumpit.anupam.domain.model.Item
import dev.dumpit.anupam.ui.home.HomeRecentItem
import dev.dumpit.anupam.ui.home.RecentItemCard
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FolderDetailScreen(
    uiState: FolderDetailUiState,
    pagedItems: LazyPagingItems<Item>,
    onBack: () -> Unit,
    onOpenFolder: (Long) -> Unit,
    onOpenItem: (Long) -> Unit,
    onCreateSubfolder: (String) -> Unit,
    onRenameFolder: (String) -> Unit,
    onMergeInto: (Long) -> Unit,
    onMoveToParent: (Long?) -> Unit,
    onDeleteFolder: () -> Unit,
    onDismissNotice: () -> Unit,
    modifier: Modifier = Modifier
) {
    val snackbarHostState = remember { SnackbarHostState() }
    var showMenu by remember { mutableStateOf(false) }
    var showSubfolderDialog by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showMergeDialog by remember { mutableStateOf(false) }
    var showMoveDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.deleted) {
        if (uiState.deleted) onBack()
    }

    LaunchedEffect(uiState.statusNotice) {
        val notice = uiState.statusNotice ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(notice)
        onDismissNotice()
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = uiState.folder?.name ?: "Folder",
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                actions = {
                    if (uiState.canCreateSubfolder) {
                        IconButton(onClick = { showSubfolderDialog = true }) {
                            Icon(
                                imageVector = Icons.Outlined.CreateNewFolder,
                                contentDescription = "New subfolder"
                            )
                        }
                    }
                    if (uiState.canMutateFolder) {
                        Box {
                            IconButton(onClick = { showMenu = true }) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = "Folder actions"
                                )
                            }
                            DropdownMenu(
                                expanded = showMenu,
                                onDismissRequest = { showMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Rename") },
                                    onClick = {
                                        showMenu = false
                                        showRenameDialog = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Merge into...") },
                                    onClick = {
                                        showMenu = false
                                        showMergeDialog = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Move folder") },
                                    onClick = {
                                        showMenu = false
                                        showMoveDialog = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Delete") },
                                    onClick = {
                                        showMenu = false
                                        showDeleteConfirm = true
                                    }
                                )
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        when {
            uiState.isLoading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }
            uiState.errorMessage != null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = uiState.errorMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
            else -> {
                val isRefreshing = pagedItems.loadState.refresh is LoadState.Loading
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (uiState.subfolders.isNotEmpty()) {
                        item(key = "subfolders_row") {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(bottom = 4.dp)
                            ) {
                                items(
                                    items = uiState.subfolders,
                                    key = { sub -> "sub_${sub.id}" }
                                ) { subfolder ->
                                    SubfolderChip(
                                        folder = subfolder,
                                        onClick = { onOpenFolder(subfolder.id) }
                                    )
                                }
                            }
                        }
                    }

                    if (isRefreshing && pagedItems.itemCount == 0) {
                        item(key = "folder_loading") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 32.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator()
                            }
                        }
                    } else if (pagedItems.itemCount == 0) {
                        item(key = "folder_empty") {
                            Text(
                                text = "No items in ${uiState.folder?.name ?: "folder"}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        }
                    } else {
                        items(
                            count = pagedItems.itemCount,
                            key = pagedItems.itemKey { item -> "folder_item_${item.id}" }
                        ) { index ->
                            val item = pagedItems[index]
                            if (item != null) {
                                RecentItemCard(
                                    item = HomeRecentItem(
                                        id = item.id,
                                        title = item.title,
                                        summary = item.summary,
                                        folderName = item.folderName,
                                        createdLabel = formatFolderItemTime(item.createdAt),
                                        hasAudio = !item.audioPath.isNullOrBlank()
                                    ),
                                    onClick = { onOpenItem(item.id) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSubfolderDialog) {
        FolderNameDialog(
            title = "New subfolder",
            initialValue = "",
            confirmLabel = "Create",
            onDismiss = { showSubfolderDialog = false },
            onConfirm = { name ->
                showSubfolderDialog = false
                onCreateSubfolder(name)
            }
        )
    }

    if (showRenameDialog) {
        FolderNameDialog(
            title = "Rename folder",
            initialValue = uiState.folder?.name ?: "",
            confirmLabel = "Save",
            onDismiss = { showRenameDialog = false },
            onConfirm = { name ->
                showRenameDialog = false
                onRenameFolder(name)
            }
        )
    }

    if (showMergeDialog) {
        val targets = uiState.allFolders.filter { it.id != uiState.folder?.id }
        FolderPickerDialog(
            title = "Merge into",
            folders = targets,
            includeTopLevelOption = false,
            onDismiss = { showMergeDialog = false },
            onSelect = { targetId ->
                showMergeDialog = false
                if (targetId != null) onMergeInto(targetId)
            }
        )
    }

    if (showMoveDialog) {
        val eligibleParents = uiState.allFolders.filter {
            it.id != uiState.folder?.id &&
                it.parentFolderId == null &&
                !it.name.equals(DefaultFolder.INBOX.folderName, ignoreCase = true)
        }
        FolderPickerDialog(
            title = "Move folder",
            folders = eligibleParents,
            includeTopLevelOption = true,
            onDismiss = { showMoveDialog = false },
            onSelect = { parentId ->
                showMoveDialog = false
                onMoveToParent(parentId)
            }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete folder?") },
            text = { Text("Items inside move to Inbox.") },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteFolder()
                    }
                ) {
                    Text("Delete")
                }
            }
        )
    }
}

@Composable
private fun SubfolderChip(
    folder: Folder,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Outlined.Folder,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "${folder.name} (${folder.itemCount})",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun FolderNameDialog(
    title: String,
    initialValue: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var input by remember { mutableStateOf(initialValue) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                singleLine = true,
                placeholder = { Text("Folder name") },
                modifier = Modifier.fillMaxWidth()
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
        confirmButton = {
            Button(
                enabled = input.isNotBlank(),
                onClick = { onConfirm(input.trim()) }
            ) {
                Text(confirmLabel)
            }
        }
    )
}

@Composable
private fun FolderPickerDialog(
    title: String,
    folders: List<Folder>,
    includeTopLevelOption: Boolean,
    onDismiss: () -> Unit,
    onSelect: (Long?) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (includeTopLevelOption) {
                    Text(
                        text = "Top level",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onSelect(null) }
                            .padding(horizontal = 10.dp, vertical = 10.dp)
                    )
                }
                folders.forEach { folder ->
                    Text(
                        text = "${folder.name} (${folder.itemCount})",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onSelect(folder.id) }
                            .padding(horizontal = 10.dp, vertical = 10.dp)
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

private fun formatFolderItemTime(epochMillis: Long): String {
    val formatter = DateTimeFormatter.ofPattern("MMM d · h:mm a", Locale.getDefault())
    return Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).format(formatter)
}
