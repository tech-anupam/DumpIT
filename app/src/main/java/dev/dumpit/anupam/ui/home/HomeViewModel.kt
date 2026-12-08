package dev.dumpit.anupam.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.dumpit.anupam.data.ai.CaptureAiCoordinator
import dev.dumpit.anupam.data.ai.ParsedCaptureAnalysis
import dev.dumpit.anupam.data.alarm.ReminderScheduler
import dev.dumpit.anupam.data.preferences.UserSettingsRepository
import dev.dumpit.anupam.data.repository.FolderRepository
import dev.dumpit.anupam.data.repository.ItemRepository
import dev.dumpit.anupam.domain.model.Folder
import dev.dumpit.anupam.domain.model.Item
import dev.dumpit.anupam.domain.model.LanguageMode
import dev.dumpit.anupam.domain.model.ProcessingStage
import dev.dumpit.anupam.domain.model.UserSettings
import dev.dumpit.anupam.util.AiSpeechSpeaker
import dev.dumpit.anupam.util.GreetingClock
import dev.dumpit.anupam.util.VoiceRecorderManager
import dev.dumpit.anupam.util.VoiceRecordingSnapshot
import dev.dumpit.anupam.worker.WorkScheduler
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val folderRepository: FolderRepository,
    private val itemRepository: ItemRepository,
    private val captureAiCoordinator: CaptureAiCoordinator,
    private val workScheduler: WorkScheduler,
    private val reminderScheduler: ReminderScheduler,
    private val aiSpeechSpeaker: AiSpeechSpeaker,
    private val voiceRecorderManager: VoiceRecorderManager,
    private val userSettingsRepository: UserSettingsRepository,
    private val greetingClock: GreetingClock
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val archiveSearchQuery = MutableStateFlow("")
    private val draftText = MutableStateFlow("")
    private val pipelineBanner = MutableStateFlow<AiPipelineBannerState?>(null)
    private val pendingReminder = MutableStateFlow<PendingReminderConfirmation?>(null)
    private val pendingVoiceReview = MutableStateFlow<PendingVoiceReview?>(null)
    private val liveVoiceChat = MutableStateFlow(LiveVoiceChatState())
    private val liveVoiceHistory = mutableListOf<String>()
    private val statusNotice = MutableStateFlow<String?>(null)
    private val reloadSignal = MutableStateFlow(0)

    val voiceRecordingState: StateFlow<VoiceRecordingSnapshot> = voiceRecorderManager.snapshot

    init {
        viewModelScope.launch {
            folderRepository.ensureDefaultFolders()
            workScheduler.ensureDailyCleanupScheduled()
        }
    }

    val uiState: StateFlow<HomeUiState> = combine(
        folderRepository.observeFolders(),
        itemRepository.observeTodayReminders(greetingClock.endOfTodayMillis()),
        itemRepository.observeRecentItems(limit = 20),
        userSettingsRepository.settingsFlow,
        searchQuery,
        draftText,
        pipelineBanner,
        pendingReminder,
        pendingVoiceReview,
        liveVoiceChat,
        aiSpeechSpeaker.isSpeaking,
        statusNotice,
        reloadSignal
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val folders = values[0] as List<Folder>
        @Suppress("UNCHECKED_CAST")
        val today = values[1] as List<Item>
        @Suppress("UNCHECKED_CAST")
        val recent = values[2] as List<Item>
        val settings = values[3] as UserSettings
        val query = values[4] as String
        val draft = values[5] as String
        val banner = values[6] as AiPipelineBannerState?
        val reminderPrompt = values[7] as PendingReminderConfirmation?
        val voiceReview = values[8] as PendingVoiceReview?
        val liveChat = values[9] as LiveVoiceChatState
        val speaking = values[10] as Boolean
        val notice = values[11] as String?

        val normalizedQuery = query.trim()
        val topLevelFolders = folders.filter { it.parentFolderId == null }
        val filteredFolders = if (normalizedQuery.isEmpty()) {
            topLevelFolders
        } else {
            folders.filter { it.name.contains(normalizedQuery, ignoreCase = true) }
        }.map { folder ->
            HomeFolderSummary(
                id = folder.id,
                name = folder.name,
                itemCount = folder.itemCount,
                isUserCreated = folder.isUserCreated
            )
        }

        val filteredRecent = if (normalizedQuery.isEmpty()) {
            recent
        } else {
            recent.filter { item ->
                item.title.contains(normalizedQuery, ignoreCase = true) ||
                    item.summary.contains(normalizedQuery, ignoreCase = true) ||
                    item.folderName.contains(normalizedQuery, ignoreCase = true) ||
                    item.tags.any { tag -> tag.contains(normalizedQuery, ignoreCase = true) }
            }
        }.map { item ->
            HomeRecentItem(
                id = item.id,
                title = item.title,
                summary = item.summary,
                folderName = item.folderName,
                createdLabel = greetingClock.formatShortDateTime(item.createdAt),
                hasAudio = !item.audioPath.isNullOrBlank(),
                processingStage = item.processingStage
            )
        }

        val todayCards = today.map { item ->
            val dueMillis = item.reminderAt ?: item.createdAt
            HomeTodayReminder(
                id = item.id,
                title = item.title,
                folderName = item.folderName,
                dueLabel = greetingClock.formatShortTime(dueMillis)
            )
        }

        HomeUiState(
            isLoading = false,
            errorMessage = null,
            greeting = greetingClock.currentGreeting(),
            dateLabel = greetingClock.formattedDate(),
            searchQuery = query,
            draftText = draft,
            todayReminders = todayCards,
            recentItems = filteredRecent,
            folders = filteredFolders,
            pipelineBanner = banner,
            pendingReminder = reminderPrompt,
            pendingVoiceReview = voiceReview,
            liveVoiceChat = liveChat.copy(
                isSpeaking = speaking,
                languageMode = settings.languageMode
            ),
            isSpeakingReply = speaking,
            statusNotice = notice
        )
    }.catch { throwable ->
        emit(
            HomeUiState(
                isLoading = false,
                errorMessage = throwable.message ?: "Failed to load workspace",
                greeting = greetingClock.currentGreeting(),
                dateLabel = greetingClock.formattedDate()
            )
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState(
            isLoading = true,
            greeting = greetingClock.currentGreeting(),
            dateLabel = greetingClock.formattedDate()
        )
    )

    val inboxItems: StateFlow<List<Item>> = itemRepository.observeInboxItems()
        .catch { emit(emptyList()) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    val pagedSearchResults: Flow<PagingData<Item>> = searchQuery
        .flatMapLatest { query -> itemRepository.pagedSearchActive(query) }
        .cachedIn(viewModelScope)

    val pagedArchivedResults: Flow<PagingData<Item>> = archiveSearchQuery
        .flatMapLatest { query -> itemRepository.pagedArchivedItems(query) }
        .cachedIn(viewModelScope)

    val currentArchiveQuery: StateFlow<String> = archiveSearchQuery

    fun updateArchiveSearchQuery(query: String) {
        archiveSearchQuery.value = query
    }

    fun onAction(action: HomeAction) {
        when (action) {
            is HomeAction.UpdateSearchQuery -> searchQuery.value = action.query
            is HomeAction.UpdateDraftText -> draftText.value = action.text
            is HomeAction.AppendAttachment -> {
                val incoming = action.text.trim()
                if (incoming.isNotEmpty()) {
                    val existing = draftText.value.trim()
                    draftText.value = if (existing.isEmpty()) incoming else "$existing $incoming"
                }
            }
            is HomeAction.NotifyMessage -> statusNotice.value = action.message
            HomeAction.SubmitDraft -> submitTextDraft()
            HomeAction.StartVoiceRecording -> startVoiceRecording()
            HomeAction.StopVoiceRecording -> stopVoiceRecording()
            is HomeAction.UpdateVoiceReviewTranscript -> {
                pendingVoiceReview.update { it?.copy(transcript = action.text) }
            }
            is HomeAction.SaveVoiceReview -> saveVoiceCapture(action.keepAudioFile)
            HomeAction.DiscardVoiceReview -> discardVoiceReview()
            HomeAction.OpenLiveVoiceChat -> {
                liveVoiceHistory.clear()
                liveVoiceChat.update {
                    LiveVoiceChatState(
                        isOpen = true,
                        lastAiReply = "Speak naturally — I'll listen, reply, and organize anything you share."
                    )
                }
            }
            HomeAction.CloseLiveVoiceChat -> {
                aiSpeechSpeaker.stop()
                liveVoiceChat.value = LiveVoiceChatState(isOpen = false)
            }
            is HomeAction.SubmitLiveVoiceUtterance -> {
                handleLiveVoiceTurn(action.spokenText, action.onResumeListening)
            }
            HomeAction.InterruptLiveVoiceSpeech -> {
                aiSpeechSpeaker.stop()
            }
            is HomeAction.ConfirmReminder -> confirmReminder(action.itemId, action.scheduledAtMillis)
            is HomeAction.DismissPendingReminder -> pendingReminder.value = null
            is HomeAction.CreateFolder -> createTopLevelFolder(action.name)
            is HomeAction.CompleteReminder -> {
                viewModelScope.launch {
                    reminderScheduler.cancelReminder(action.itemId)
                    itemRepository.completeAndArchive(action.itemId)
                    statusNotice.value = "Done"
                }
            }
            is HomeAction.SnoozeReminder -> {
                viewModelScope.launch {
                    val snoozedTo = System.currentTimeMillis() + 15L * 60L * 1000L
                    itemRepository.snoozeReminder(action.itemId, snoozedTo)
                    reminderScheduler.scheduleReminder(action.itemId, snoozedTo)
                    statusNotice.value = "Snoozed 15m"
                }
            }
            is HomeAction.RestoreItem -> {
                viewModelScope.launch {
                    itemRepository.restoreFromArchive(action.itemId)
                    statusNotice.value = "Restored"
                }
            }
            is HomeAction.DeleteItemPermanently -> {
                viewModelScope.launch {
                    reminderScheduler.cancelReminder(action.itemId)
                    itemRepository.permanentlyDeleteItem(action.itemId)
                    statusNotice.value = "Deleted"
                }
            }
            HomeAction.ToggleSpeakPipeline -> {
                if (aiSpeechSpeaker.isSpeaking.value) {
                    aiSpeechSpeaker.stop()
                } else {
                    val text = pipelineBanner.value?.detailText ?: return
                    viewModelScope.launch {
                        val settings = userSettingsRepository.settingsFlow.first()
                        aiSpeechSpeaker.speak(text, speechLocaleFor(settings.languageMode))
                    }
                }
            }
            HomeAction.DismissPipelineBanner -> pipelineBanner.value = null
            HomeAction.DismissStatusNotice -> statusNotice.value = null
            HomeAction.Retry -> reloadSignal.update { it + 1 }
        }
    }

    private fun startVoiceRecording() {
        aiSpeechSpeaker.stop()
        voiceRecorderManager.startRecording()
    }

    private fun stopVoiceRecording() {
        val clip = voiceRecorderManager.stopRecording()
        if (clip == null) {
            statusNotice.value = "Recording too short"
            return
        }
        pendingVoiceReview.value = PendingVoiceReview(
            audioPath = clip.file.absolutePath,
            durationMs = clip.durationMs,
            transcript = "",
            isTranscribing = true
        )
        viewModelScope.launch {
            val transcript = captureAiCoordinator.transcribeAudioFile(clip.file).orEmpty()
            pendingVoiceReview.update { current ->
                current?.copy(transcript = transcript, isTranscribing = false)
            }
        }
    }

    private fun discardVoiceReview() {
        val current = pendingVoiceReview.value
        pendingVoiceReview.value = null
        if (current != null) {
            voiceRecorderManager.deleteAudioFile(current.audioPath)
        }
    }

    private fun saveVoiceCapture(keepAudioFile: Boolean) {
        val review = pendingVoiceReview.value ?: return
        pendingVoiceReview.value = null
        val transcript = review.transcript.trim()
        val finalAudioPath = if (keepAudioFile) {
            review.audioPath
        } else {
            voiceRecorderManager.deleteAudioFile(review.audioPath)
            null
        }
        val finalDuration = if (keepAudioFile) review.durationMs else null
        if (transcript.isEmpty() && finalAudioPath == null) {
            statusNotice.value = "Nothing captured"
            return
        }
        viewModelScope.launch {
            val itemId = itemRepository.createVoiceCapture(
                transcript = transcript,
                audioPath = finalAudioPath,
                audioDurationMs = finalDuration
            )
            val analysisInput = transcript.ifEmpty { "Voice memo recorded" }
            processItemWithAi(itemId = itemId, textForAi = analysisInput, speakFeedback = true)
        }
    }

    private fun submitTextDraft() {
        val cleaned = draftText.value.trim()
        if (cleaned.isEmpty()) return
        draftText.value = ""
        viewModelScope.launch {
            runCatching {
                itemRepository.createTextCapture(cleaned)
            }.onSuccess { itemId ->
                processItemWithAi(itemId = itemId, textForAi = cleaned, speakFeedback = false)
            }.onFailure { throwable ->
                draftText.value = cleaned
                statusNotice.value = throwable.message ?: "Save failed"
            }
        }
    }

    private fun handleLiveVoiceTurn(
        spokenText: String,
        onResumeListening: () -> Unit
    ) {
        val cleaned = spokenText.trim()
        if (cleaned.isEmpty()) {
            onResumeListening()
            return
        }
        liveVoiceChat.update {
            it.copy(
                isThinking = true,
                lastUserUtterance = cleaned,
                lastFiledBadge = null
            )
        }
        viewModelScope.launch {
            val historySnapshot = liveVoiceHistory.takeLast(6).joinToString("\n")
            val outcome = captureAiCoordinator.runLiveVoiceTurn(cleaned, historySnapshot)
            liveVoiceHistory.add("User: $cleaned")
            liveVoiceHistory.add("AI: ${outcome.spokenReply}")

            var filedLabel: String? = null
            val capture = outcome.savedCapture
            if (capture != null) {
                val itemId = itemRepository.createTextCapture(cleaned)
                val targetFolder = resolveTargetFolder(capture)
                val nextStage = if (capture.shouldResearch) {
                    ProcessingStage.RESEARCHING
                } else {
                    ProcessingStage.READY
                }
                itemRepository.applyAiAnalysis(
                    itemId = itemId,
                    title = capture.title,
                    targetFolderId = targetFolder.id,
                    tags = capture.tags,
                    summary = capture.summary,
                    reminderAt = null,
                    nextStage = nextStage
                )
                if (capture.shouldResearch) {
                    workScheduler.enqueueResearch(itemId)
                }
                if (capture.parsedReminderAtMillis != null) {
                    pendingReminder.value = PendingReminderConfirmation(
                        itemId = itemId,
                        title = capture.title,
                        folderName = targetFolder.name,
                        scheduledAtMillis = capture.parsedReminderAtMillis
                    )
                }
                filedLabel = if (capture.subfolderName != null) {
                    "${capture.folderName} / ${capture.subfolderName}"
                } else {
                    capture.folderName
                }
            }

            liveVoiceChat.update {
                it.copy(
                    isThinking = false,
                    lastAiReply = outcome.spokenReply,
                    lastFiledBadge = filedLabel
                )
            }

            val settings = userSettingsRepository.settingsFlow.first()
            if (liveVoiceChat.value.isOpen) {
                aiSpeechSpeaker.speak(
                    rawText = outcome.spokenReply,
                    locale = speechLocaleFor(settings.languageMode),
                    onFinished = {
                        if (liveVoiceChat.value.isOpen) {
                            onResumeListening()
                        }
                    }
                )
            }
        }
    }

    private fun processItemWithAi(
        itemId: Long,
        textForAi: String,
        speakFeedback: Boolean
    ) {
        viewModelScope.launch {
            itemRepository.updateProcessingStage(itemId, ProcessingStage.ANALYZING)
            pipelineBanner.value = AiPipelineBannerState(
                itemId = itemId,
                stageTitle = "Analyzing capture",
                detailText = "Translating and detecting intent...",
                folderName = null,
                isInProgress = true
            )

            val analysis = captureAiCoordinator.analyzeCapture(textForAi)
            val folderLabel = if (analysis.subfolderName != null) {
                "${analysis.folderName} / ${analysis.subfolderName}"
            } else {
                analysis.folderName
            }

            pipelineBanner.value = AiPipelineBannerState(
                itemId = itemId,
                stageTitle = "Organizing",
                detailText = "Filing into $folderLabel...",
                folderName = folderLabel,
                isInProgress = true
            )
            delay(180L)

            val targetFolder = resolveTargetFolder(analysis)
            val nextStage = if (analysis.shouldResearch) {
                ProcessingStage.RESEARCHING
            } else {
                ProcessingStage.READY
            }
            itemRepository.applyAiAnalysis(
                itemId = itemId,
                title = analysis.title,
                targetFolderId = targetFolder.id,
                tags = analysis.tags,
                summary = analysis.summary,
                reminderAt = null,
                nextStage = nextStage
            )

            if (analysis.shouldResearch) {
                workScheduler.enqueueResearch(itemId)
            }

            if (analysis.parsedReminderAtMillis != null) {
                pendingReminder.value = PendingReminderConfirmation(
                    itemId = itemId,
                    title = analysis.title,
                    folderName = targetFolder.name,
                    scheduledAtMillis = analysis.parsedReminderAtMillis
                )
            }

            pipelineBanner.value = AiPipelineBannerState(
                itemId = itemId,
                stageTitle = if (analysis.shouldResearch) {
                    "Filed · Researching"
                } else {
                    "Organized · $folderLabel"
                },
                detailText = analysis.assistantReply,
                folderName = folderLabel,
                isInProgress = false
            )

            val settings = userSettingsRepository.settingsFlow.first()
            if (speakFeedback && settings.speakAiReplies) {
                aiSpeechSpeaker.speak(analysis.assistantReply, speechLocaleFor(settings.languageMode))
            }
        }
    }

    private suspend fun resolveTargetFolder(analysis: ParsedCaptureAnalysis): Folder {
        val parentFolder = folderRepository.getOrCreateFolder(
            name = analysis.folderName,
            isUserCreated = false,
            parentFolderId = null
        )
        val subName = analysis.subfolderName
        if (subName.isNullOrBlank()) return parentFolder
        return folderRepository.getOrCreateFolder(
            name = subName,
            isUserCreated = false,
            parentFolderId = parentFolder.id
        )
    }

    private fun confirmReminder(itemId: Long, scheduledAtMillis: Long) {
        pendingReminder.value = null
        viewModelScope.launch {
            itemRepository.snoozeReminder(itemId, scheduledAtMillis)
            reminderScheduler.scheduleReminder(itemId, scheduledAtMillis)
            statusNotice.value = "Reminder scheduled"
        }
    }

    private fun createTopLevelFolder(name: String) {
        viewModelScope.launch {
            runCatching {
                folderRepository.getOrCreateFolder(name = name, isUserCreated = true)
            }.onSuccess { folder ->
                statusNotice.value = "Folder \"${folder.name}\" ready"
            }.onFailure { error ->
                statusNotice.value = error.message ?: "Could not create folder"
            }
        }
    }

    private fun speechLocaleFor(languageMode: LanguageMode): Locale {
        return when (languageMode) {
            LanguageMode.HINDI -> Locale.forLanguageTag("hi-IN")
            LanguageMode.ENGLISH -> Locale.US
            LanguageMode.AUTO -> Locale.forLanguageTag("en-IN")
        }
    }
}
