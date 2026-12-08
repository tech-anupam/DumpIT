package dev.dumpit.anupam.ui.home

import androidx.compose.runtime.Immutable
import dev.dumpit.anupam.domain.model.LanguageMode
import dev.dumpit.anupam.domain.model.ProcessingStage

@Immutable
data class HomeTodayReminder(
    val id: Long,
    val title: String,
    val folderName: String,
    val dueLabel: String
)

@Immutable
data class HomeRecentItem(
    val id: Long,
    val title: String,
    val summary: String,
    val folderName: String,
    val createdLabel: String,
    val hasAudio: Boolean,
    val processingStage: ProcessingStage = ProcessingStage.IDLE
)

@Immutable
data class HomeFolderSummary(
    val id: Long,
    val name: String,
    val itemCount: Int,
    val isUserCreated: Boolean
)

@Immutable
data class AiPipelineBannerState(
    val itemId: Long,
    val stageTitle: String,
    val detailText: String,
    val folderName: String?,
    val isInProgress: Boolean
)

@Immutable
data class PendingReminderConfirmation(
    val itemId: Long,
    val title: String,
    val folderName: String,
    val scheduledAtMillis: Long
)

@Immutable
data class PendingVoiceReview(
    val audioPath: String,
    val durationMs: Long,
    val transcript: String,
    val isTranscribing: Boolean
)

@Immutable
data class LiveVoiceChatState(
    val isOpen: Boolean = false,
    val isThinking: Boolean = false,
    val isSpeaking: Boolean = false,
    val lastUserUtterance: String = "",
    val lastAiReply: String = "",
    val lastFiledBadge: String? = null,
    val languageMode: LanguageMode = LanguageMode.AUTO
)

@Immutable
data class HomeUiState(
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val greeting: String = "",
    val dateLabel: String = "",
    val searchQuery: String = "",
    val draftText: String = "",
    val todayReminders: List<HomeTodayReminder> = emptyList(),
    val recentItems: List<HomeRecentItem> = emptyList(),
    val folders: List<HomeFolderSummary> = emptyList(),
    val pipelineBanner: AiPipelineBannerState? = null,
    val pendingReminder: PendingReminderConfirmation? = null,
    val pendingVoiceReview: PendingVoiceReview? = null,
    val liveVoiceChat: LiveVoiceChatState = LiveVoiceChatState(),
    val isSpeakingReply: Boolean = false,
    val statusNotice: String? = null
)

sealed interface HomeAction {
    data class UpdateSearchQuery(val query: String) : HomeAction
    data class UpdateDraftText(val text: String) : HomeAction
    data class AppendAttachment(val text: String) : HomeAction
    data class NotifyMessage(val message: String) : HomeAction
    data object SubmitDraft : HomeAction
    data object StartVoiceRecording : HomeAction
    data object StopVoiceRecording : HomeAction
    data class UpdateVoiceReviewTranscript(val text: String) : HomeAction
    data class SaveVoiceReview(val keepAudioFile: Boolean) : HomeAction
    data object DiscardVoiceReview : HomeAction
    data object OpenLiveVoiceChat : HomeAction
    data object CloseLiveVoiceChat : HomeAction
    data class SubmitLiveVoiceUtterance(
        val spokenText: String,
        val onResumeListening: () -> Unit
    ) : HomeAction
    data object InterruptLiveVoiceSpeech : HomeAction
    data class ConfirmReminder(val itemId: Long, val scheduledAtMillis: Long) : HomeAction
    data class DismissPendingReminder(val itemId: Long) : HomeAction
    data class CreateFolder(val name: String) : HomeAction
    data class CompleteReminder(val itemId: Long) : HomeAction
    data class SnoozeReminder(val itemId: Long) : HomeAction
    data class RestoreItem(val itemId: Long) : HomeAction
    data class DeleteItemPermanently(val itemId: Long) : HomeAction
    data object ToggleSpeakPipeline : HomeAction
    data object DismissPipelineBanner : HomeAction
    data object DismissStatusNotice : HomeAction
    data object Retry : HomeAction
}
