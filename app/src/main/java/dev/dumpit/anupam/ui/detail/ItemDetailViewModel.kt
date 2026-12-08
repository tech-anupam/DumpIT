package dev.dumpit.anupam.ui.detail

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.dumpit.anupam.data.ai.CaptureAiCoordinator
import dev.dumpit.anupam.data.alarm.ReminderScheduler
import dev.dumpit.anupam.data.preferences.UserSettingsRepository
import dev.dumpit.anupam.data.repository.FolderRepository
import dev.dumpit.anupam.data.repository.ItemRepository
import dev.dumpit.anupam.domain.model.Folder
import dev.dumpit.anupam.domain.model.Item
import dev.dumpit.anupam.domain.model.ItemStatus
import dev.dumpit.anupam.ui.navigation.DumpItRoute
import dev.dumpit.anupam.util.AiSpeechSpeaker
import dev.dumpit.anupam.util.AudioPlaybackState
import dev.dumpit.anupam.util.AudioPlayerController
import dev.dumpit.anupam.worker.WorkScheduler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class ItemDetailUiState(
    val isLoading: Boolean = true,
    val item: Item? = null,
    val folders: List<Folder> = emptyList(),
    val audioPlayback: AudioPlaybackState = AudioPlaybackState(),
    val assistantQuestion: String = "",
    val assistantAnswer: String? = null,
    val isAskingAssistant: Boolean = false,
    val isSpeaking: Boolean = false,
    val statusNotice: String? = null,
    val deleted: Boolean = false,
    val errorMessage: String? = null
)

@HiltViewModel
class ItemDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val itemRepository: ItemRepository,
    folderRepository: FolderRepository,
    private val captureAiCoordinator: CaptureAiCoordinator,
    private val workScheduler: WorkScheduler,
    private val reminderScheduler: ReminderScheduler,
    private val audioPlayerController: AudioPlayerController,
    private val aiSpeechSpeaker: AiSpeechSpeaker,
    private val userSettingsRepository: UserSettingsRepository
) : ViewModel() {

    private val route = savedStateHandle.toRoute<DumpItRoute.ItemDetail>()
    val itemId: Long = route.itemId

    private val assistantQuestion = MutableStateFlow("")
    private val assistantAnswer = MutableStateFlow<String?>(null)
    private val isAskingAssistant = MutableStateFlow(false)
    private val statusNotice = MutableStateFlow<String?>(null)
    private val deletedFlag = MutableStateFlow(false)

    val uiState: StateFlow<ItemDetailUiState> = combine(
        itemRepository.observeItem(itemId),
        folderRepository.observeFolders(),
        audioPlayerController.state,
        assistantQuestion,
        assistantAnswer,
        isAskingAssistant,
        aiSpeechSpeaker.isSpeaking,
        statusNotice,
        deletedFlag
    ) { values ->
        val item = values[0] as Item?
        @Suppress("UNCHECKED_CAST")
        val folders = values[1] as List<Folder>
        val playback = values[2] as AudioPlaybackState
        val question = values[3] as String
        val answer = values[4] as String?
        val asking = values[5] as Boolean
        val speaking = values[6] as Boolean
        val notice = values[7] as String?
        val deleted = values[8] as Boolean

        ItemDetailUiState(
            isLoading = false,
            item = item,
            folders = folders,
            audioPlayback = playback,
            assistantQuestion = question,
            assistantAnswer = answer,
            isAskingAssistant = asking,
            isSpeaking = speaking,
            statusNotice = notice,
            deleted = deleted,
            errorMessage = if (item == null && !deleted) "Item not found" else null
        )
    }.catch { throwable ->
        emit(
            ItemDetailUiState(
                isLoading = false,
                errorMessage = throwable.message ?: "Unable to load item"
            )
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ItemDetailUiState()
    )

    fun moveToFolder(targetFolderId: Long) {
        viewModelScope.launch {
            itemRepository.moveItemToFolder(itemId, targetFolderId)
            statusNotice.value = "Moved"
        }
    }

    fun toggleAudioPlayback() {
        val path = uiState.value.item?.audioPath ?: return
        audioPlayerController.togglePlay(path)
    }

    fun seekAudio(positionMs: Long) {
        audioPlayerController.seekTo(positionMs)
    }

    fun refreshResearch() {
        val item = uiState.value.item ?: return
        if (item.researchedAt != null && !item.researchText.isNullOrBlank()) {
            workScheduler.enqueueResearch(item.id, replaceExisting = true)
            statusNotice.value = "Refreshing research"
        } else {
            workScheduler.enqueueResearch(item.id, replaceExisting = false)
            statusNotice.value = "Research queued"
        }
    }

    fun scheduleReminder(epochMillis: Long) {
        viewModelScope.launch {
            itemRepository.restoreFromArchive(itemId)
            itemRepository.snoozeReminder(itemId, epochMillis)
            reminderScheduler.scheduleReminder(itemId, epochMillis)
            statusNotice.value = "Reminder set"
        }
    }

    fun completeReminder() {
        viewModelScope.launch {
            reminderScheduler.cancelReminder(itemId)
            itemRepository.completeAndArchive(itemId)
            statusNotice.value = "Archived"
        }
    }

    fun restoreItem() {
        viewModelScope.launch {
            itemRepository.restoreFromArchive(itemId)
            statusNotice.value = "Restored"
        }
    }

    fun deletePermanently() {
        viewModelScope.launch {
            audioPlayerController.stop()
            reminderScheduler.cancelReminder(itemId)
            itemRepository.permanentlyDeleteItem(itemId)
            deletedFlag.value = true
        }
    }

    fun updateAssistantQuestion(text: String) {
        assistantQuestion.value = text
    }

    fun askAssistant() {
        val query = assistantQuestion.value.trim()
        val item = uiState.value.item ?: return
        if (query.isEmpty() || isAskingAssistant.value) return
        assistantQuestion.value = ""
        isAskingAssistant.value = true
        viewModelScope.launch {
            val reply = captureAiCoordinator.askAssistant(item, query)
            assistantAnswer.value = reply
            isAskingAssistant.value = false
            val settings = userSettingsRepository.settingsFlow.first()
            if (settings.speakAiReplies) {
                aiSpeechSpeaker.speak(reply)
            }
        }
    }

    fun speakSummaryOrAnswer() {
        if (uiState.value.isSpeaking) {
            aiSpeechSpeaker.stop()
            return
        }
        val text = assistantAnswer.value
            ?: uiState.value.item?.researchText
            ?: uiState.value.item?.summary
            ?: return
        aiSpeechSpeaker.speak(text)
    }

    fun toggleArchiveState() {
        val current = uiState.value.item ?: return
        if (current.status == ItemStatus.ARCHIVED) {
            restoreItem()
        } else {
            completeReminder()
        }
    }

    fun dismissNotice() {
        statusNotice.value = null
    }

    override fun onCleared() {
        super.onCleared()
        audioPlayerController.stop()
    }
}
