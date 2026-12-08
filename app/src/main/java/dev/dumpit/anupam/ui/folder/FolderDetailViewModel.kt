package dev.dumpit.anupam.ui.folder

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import androidx.paging.PagingData
import androidx.paging.cachedIn
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.dumpit.anupam.data.repository.FolderRepository
import dev.dumpit.anupam.data.repository.ItemRepository
import dev.dumpit.anupam.domain.model.DefaultFolder
import dev.dumpit.anupam.domain.model.Folder
import dev.dumpit.anupam.domain.model.Item
import dev.dumpit.anupam.ui.navigation.DumpItRoute
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class FolderDetailUiState(
    val isLoading: Boolean = true,
    val folder: Folder? = null,
    val subfolders: List<Folder> = emptyList(),
    val allFolders: List<Folder> = emptyList(),
    val canCreateSubfolder: Boolean = false,
    val canMutateFolder: Boolean = false,
    val statusNotice: String? = null,
    val deleted: Boolean = false,
    val errorMessage: String? = null
)

@HiltViewModel
class FolderDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val folderRepository: FolderRepository,
    private val itemRepository: ItemRepository
) : ViewModel() {

    private val route = savedStateHandle.toRoute<DumpItRoute.FolderDetail>()
    val folderId: Long = route.folderId

    private val statusNotice = MutableStateFlow<String?>(null)
    private val deletedFlag = MutableStateFlow(false)

    val pagedItems: Flow<PagingData<Item>> = itemRepository
        .pagedItemsByFolder(folderId)
        .cachedIn(viewModelScope)

    val uiState: StateFlow<FolderDetailUiState> = combine(
        folderRepository.observeFolders(),
        statusNotice,
        deletedFlag
    ) { folders, notice, deleted ->
        val current = folders.firstOrNull { it.id == folderId }
        val children = folders.filter { it.parentFolderId == folderId }
        val isInbox = current?.name.equals(DefaultFolder.INBOX.folderName, ignoreCase = true)
        FolderDetailUiState(
            isLoading = false,
            folder = current,
            subfolders = children,
            allFolders = folders,
            canCreateSubfolder = current != null && current.parentFolderId == null && !isInbox,
            canMutateFolder = current != null && !isInbox,
            statusNotice = notice,
            deleted = deleted,
            errorMessage = if (current == null && !deleted) "Folder not found" else null
        )
    }.catch { throwable ->
        emit(
            FolderDetailUiState(
                isLoading = false,
                errorMessage = throwable.message ?: "Unable to load folder"
            )
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = FolderDetailUiState()
    )

    fun createSubfolder(name: String) {
        val current = uiState.value.folder ?: return
        if (current.parentFolderId != null) {
            statusNotice.value = "Only one level of subfolders is allowed"
            return
        }
        viewModelScope.launch {
            runCatching {
                folderRepository.getOrCreateFolder(
                    name = name,
                    isUserCreated = true,
                    parentFolderId = current.id
                )
            }.onSuccess { created ->
                statusNotice.value = "Folder \"${created.name}\" ready"
            }.onFailure { error ->
                statusNotice.value = error.message ?: "Could not create subfolder"
            }
        }
    }

    fun renameFolder(newName: String) {
        viewModelScope.launch {
            folderRepository.renameFolder(folderId, newName)
                .onSuccess { statusNotice.value = "Folder renamed" }
                .onFailure { statusNotice.value = it.message ?: "Rename failed" }
        }
    }

    fun mergeInto(targetFolderId: Long) {
        viewModelScope.launch {
            folderRepository.mergeFolders(folderId, targetFolderId)
                .onSuccess {
                    statusNotice.value = "Folders merged"
                    deletedFlag.value = true
                }
                .onFailure { statusNotice.value = it.message ?: "Merge failed" }
        }
    }

    fun moveToParent(parentFolderId: Long?) {
        viewModelScope.launch {
            folderRepository.moveFolder(folderId, parentFolderId)
                .onSuccess { statusNotice.value = "Folder moved" }
                .onFailure { statusNotice.value = it.message ?: "Move failed" }
        }
    }

    fun deleteFolder() {
        viewModelScope.launch {
            folderRepository.deleteFolder(folderId)
                .onSuccess {
                    statusNotice.value = "Moved items to Inbox"
                    deletedFlag.value = true
                }
                .onFailure { statusNotice.value = it.message ?: "Delete failed" }
        }
    }

    fun dismissNotice() {
        statusNotice.value = null
    }
}
