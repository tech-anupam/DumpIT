package dev.dumpit.anupam.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    uiState: HomeUiState,
    bottomNavInset: Dp,
    isImeVisible: Boolean,
    isVoiceListening: Boolean,
    voiceBars: List<Float>,
    recordingDurationMs: Long,
    onAction: (HomeAction) -> Unit,
    onMicClick: () -> Unit,
    onOpenLiveVoice: () -> Unit,
    onAttachClick: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenFolder: (Long) -> Unit,
    onOpenItem: (Long) -> Unit,
    onConfirmReminder: (Long, Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var editingReminder by remember { mutableStateOf<PendingReminderConfirmation?>(null) }

    when {
        uiState.isLoading -> {
            Box(
                modifier = modifier
                    .fillMaxSize()
                    .statusBarsPadding(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        }
        uiState.errorMessage != null -> {
            Box(
                modifier = modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(20.dp),
                contentAlignment = Alignment.Center
            ) {
                HomeErrorCard(
                    message = uiState.errorMessage,
                    onRetry = { onAction(HomeAction.Retry) }
                )
            }
        }
        else -> {
            val folderRows = remember(uiState.folders) { uiState.folders.chunked(2) }
            Column(
                modifier = modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .imePadding()
            ) {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(
                        start = 20.dp,
                        end = 20.dp,
                        top = 14.dp,
                        bottom = 14.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item(key = "home_header") {
                        HomeHeader(
                            greeting = uiState.greeting,
                            dateLabel = uiState.dateLabel,
                            onOpenLiveVoice = onOpenLiveVoice,
                            onOpenSettings = onOpenSettings
                        )
                    }
                    item(key = "home_search") {
                        HomeSearchBar(
                            query = uiState.searchQuery,
                            onQueryChange = { onAction(HomeAction.UpdateSearchQuery(it)) }
                        )
                    }
                    if (uiState.pipelineBanner != null) {
                        item(key = "ai_pipeline_banner") {
                            AnimatedVisibility(
                                visible = true,
                                enter = fadeIn(),
                                exit = fadeOut()
                            ) {
                                AiOrganizingBanner(
                                    banner = uiState.pipelineBanner,
                                    isSpeaking = uiState.isSpeakingReply,
                                    onOpenItem = onOpenItem,
                                    onToggleSpeak = { onAction(HomeAction.ToggleSpeakPipeline) },
                                    onDismiss = { onAction(HomeAction.DismissPipelineBanner) }
                                )
                            }
                        }
                    }
                    if (uiState.pendingReminder != null) {
                        item(key = "pending_reminder_confirm") {
                            val pending = uiState.pendingReminder
                            ReminderConfirmationCard(
                                pending = pending,
                                onConfirm = {
                                    onConfirmReminder(pending.itemId, pending.scheduledAtMillis)
                                },
                                onChangeTime = { editingReminder = pending },
                                onSkip = { onAction(HomeAction.DismissPendingReminder(pending.itemId)) }
                            )
                        }
                    }
                    item(key = "today_header") {
                        SectionHeader(
                            title = "Today",
                            count = uiState.todayReminders.size,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                    if (uiState.todayReminders.isEmpty()) {
                        item(key = "today_empty") {
                            TodayEmptyCard()
                        }
                    } else {
                        items(
                            items = uiState.todayReminders,
                            key = { reminder -> "today_${reminder.id}" }
                        ) { reminder ->
                            TodayReminderCard(
                                reminder = reminder,
                                onDone = { onAction(HomeAction.CompleteReminder(reminder.id)) },
                                onSnooze = { onAction(HomeAction.SnoozeReminder(reminder.id)) },
                                onClick = { onOpenItem(reminder.id) }
                            )
                        }
                    }
                    item(key = "recent_header") {
                        SectionHeader(
                            title = "Recent",
                            count = uiState.recentItems.size,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                    if (uiState.recentItems.isEmpty()) {
                        item(key = "recent_empty") {
                            RecentEmptyCard()
                        }
                    } else {
                        items(
                            items = uiState.recentItems,
                            key = { item -> "recent_${item.id}" }
                        ) { item ->
                            RecentItemCard(
                                item = item,
                                onClick = { onOpenItem(item.id) }
                            )
                        }
                    }
                    item(key = "folders_header") {
                        SectionHeader(
                            title = "Folders",
                            count = uiState.folders.size,
                            onActionClick = { showCreateFolderDialog = true },
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                    if (folderRows.isEmpty() && uiState.searchQuery.isNotBlank()) {
                        item(key = "folders_search_empty") {
                            FolderSearchEmptyCard(
                                query = uiState.searchQuery,
                                onClearSearch = { onAction(HomeAction.UpdateSearchQuery("")) }
                            )
                        }
                    } else {
                        items(
                            items = folderRows,
                            key = { pair -> "folder_row_${pair.first().id}" }
                        ) { rowPair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                FolderGridCard(
                                    folder = rowPair[0],
                                    onClick = { onOpenFolder(rowPair[0].id) },
                                    modifier = Modifier.weight(1f)
                                )
                                if (rowPair.size > 1) {
                                    FolderGridCard(
                                        folder = rowPair[1],
                                        onClick = { onOpenFolder(rowPair[1].id) },
                                        modifier = Modifier.weight(1f)
                                    )
                                } else {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                CaptureInputBar(
                    draftText = uiState.draftText,
                    isVoiceListening = isVoiceListening,
                    voiceBars = voiceBars,
                    recordingDurationMs = recordingDurationMs,
                    onDraftChange = { onAction(HomeAction.UpdateDraftText(it)) },
                    onSubmit = { onAction(HomeAction.SubmitDraft) },
                    onMicClick = onMicClick,
                    onAttachClick = onAttachClick,
                    modifier = Modifier.padding(
                        start = 16.dp,
                        end = 16.dp,
                        top = 6.dp,
                        bottom = if (isImeVisible) 10.dp else bottomNavInset
                    )
                )
            }
        }
    }

    if (showCreateFolderDialog) {
        NewFolderDialog(
            onDismiss = { showCreateFolderDialog = false },
            onCreate = { name ->
                showCreateFolderDialog = false
                onAction(HomeAction.CreateFolder(name))
            }
        )
    }

    val review = uiState.pendingVoiceReview
    if (review != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { onAction(HomeAction.DiscardVoiceReview) },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Voice capture",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (review.isTranscribing) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text(
                        text = "Transcribing audio...",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    OutlinedTextField(
                        value = review.transcript,
                        onValueChange = { onAction(HomeAction.UpdateVoiceReviewTranscript(it)) },
                        label = { Text("Transcript") },
                        minLines = 2,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onAction(HomeAction.SaveVoiceReview(keepAudioFile = true)) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Keep audio")
                        }
                        OutlinedButton(
                            onClick = { onAction(HomeAction.SaveVoiceReview(keepAudioFile = false)) },
                            enabled = review.transcript.isNotBlank(),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Text only")
                        }
                    }
                    TextButton(
                        onClick = { onAction(HomeAction.DiscardVoiceReview) },
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text("Discard")
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    val reminderToEdit = editingReminder
    if (reminderToEdit != null) {
        ReminderDateTimeEditor(
            initialMillis = reminderToEdit.scheduledAtMillis,
            onDismiss = { editingReminder = null },
            onConfirm = { newMillis ->
                editingReminder = null
                onConfirmReminder(reminderToEdit.itemId, newMillis)
            }
        )
    }
}

@Composable
private fun NewFolderDialog(
    onDismiss: () -> Unit,
    onCreate: (String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New folder") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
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
                enabled = name.isNotBlank(),
                onClick = { onCreate(name.trim()) }
            ) {
                Text("Create")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReminderDateTimeEditor(
    initialMillis: Long,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit
) {
    val zone = ZoneId.systemDefault()
    val initialDateTime = Instant.ofEpochMilli(initialMillis).atZone(zone)
    val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
    val timePickerState = rememberTimePickerState(
        initialHour = initialDateTime.hour,
        initialMinute = initialDateTime.minute
    )
    var showTimeStep by remember { mutableStateOf(false) }

    if (!showTimeStep) {
        DatePickerDialog(
            onDismissRequest = onDismiss,
            confirmButton = {
                Button(onClick = { showTimeStep = true }) {
                    Text("Next")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    } else {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Pick time") },
            text = { TimePicker(state = timePickerState) },
            dismissButton = {
                TextButton(onClick = onDismiss) { Text("Cancel") }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val dateMillis = datePickerState.selectedDateMillis ?: initialMillis
                        val pickedDate = Instant.ofEpochMilli(dateMillis)
                            .atZone(ZoneId.of("UTC"))
                            .toLocalDate()
                        val combined = ZonedDateTime.of(
                            pickedDate,
                            LocalTime.of(timePickerState.hour, timePickerState.minute),
                            zone
                        ).toInstant().toEpochMilli()
                        onConfirm(combined)
                    }
                ) {
                    Text("Confirm")
                }
            }
        )
    }
}
