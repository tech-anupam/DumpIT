package dev.dumpit.anupam.ui.navigation

import android.Manifest
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.paging.compose.collectAsLazyPagingItems
import dev.dumpit.anupam.domain.model.UserSettings
import dev.dumpit.anupam.ui.detail.ItemDetailScreen
import dev.dumpit.anupam.ui.detail.ItemDetailViewModel
import dev.dumpit.anupam.ui.folder.FolderDetailScreen
import dev.dumpit.anupam.ui.folder.FolderDetailViewModel
import dev.dumpit.anupam.ui.home.CaptureInputBar
import dev.dumpit.anupam.ui.home.HomeAction
import dev.dumpit.anupam.ui.home.HomeScreen
import dev.dumpit.anupam.ui.home.HomeViewModel
import dev.dumpit.anupam.ui.home.LiveVoiceChatState
import dev.dumpit.anupam.ui.home.SpeechWaveformStrip
import dev.dumpit.anupam.ui.settings.SettingsScreen
import dev.dumpit.anupam.ui.settings.SettingsViewModel
import dev.dumpit.anupam.ui.tabs.ArchiveTabScreen
import dev.dumpit.anupam.ui.tabs.InboxTabScreen
import dev.dumpit.anupam.ui.tabs.SearchTabScreen
import dev.dumpit.anupam.util.LiveRecognizerSnapshot
import dev.dumpit.anupam.util.LiveVoiceRecognizer
import dev.dumpit.anupam.util.PermissionHelper

private val SmoothEaseOut = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun DumpItNavHost(
    settings: UserSettings,
    initialItemId: Long?,
    onConsumeInitialItem: () -> Unit,
    onMarkBatteryPromptShown: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val destination = backStackEntry?.destination
    val homeViewModel: HomeViewModel = hiltViewModel()
    val homeState by homeViewModel.uiState.collectAsStateWithLifecycle()
    val voiceRecording by homeViewModel.voiceRecordingState.collectAsStateWithLifecycle()
    val inboxItems by homeViewModel.inboxItems.collectAsStateWithLifecycle()
    val archiveQuery by homeViewModel.currentArchiveQuery.collectAsStateWithLifecycle()
    val pagedSearchResults = homeViewModel.pagedSearchResults.collectAsLazyPagingItems()
    val pagedArchivedResults = homeViewModel.pagedArchivedResults.collectAsLazyPagingItems()
    val snackbarHostState = remember { SnackbarHostState() }
    var showCreateSheet by remember { mutableStateOf(false) }
    var showMicFallbackDialog by remember { mutableStateOf(false) }
    var showExactAlarmPrompt by remember { mutableStateOf(false) }
    var showBatteryPrompt by remember { mutableStateOf(false) }
    var pendingReminderPair by remember { mutableStateOf<Pair<Long, Long>?>(null) }
    var pendingMicPurposeIsLive by remember { mutableStateOf(false) }
    val isImeVisible = WindowInsets.isImeVisible

    val currentLiveOpen by rememberUpdatedState(homeState.liveVoiceChat.isOpen)
    val currentLanguageMode by rememberUpdatedState(settings.languageMode)
    val recognizerHolder = remember { arrayOfNulls<LiveVoiceRecognizer>(1) }
    val liveRecognizer = remember(context) {
        LiveVoiceRecognizer(context) { spokenText ->
            homeViewModel.onAction(
                HomeAction.SubmitLiveVoiceUtterance(
                    spokenText = spokenText,
                    onResumeListening = {
                        if (currentLiveOpen) {
                            recognizerHolder[0]?.start(currentLanguageMode)
                        }
                    }
                )
            )
        }.also { recognizerHolder[0] = it }
    }
    val liveRecognizerState by liveRecognizer.snapshot.collectAsStateWithLifecycle()

    DisposableEffect(liveRecognizer) {
        onDispose { liveRecognizer.release() }
    }

    LaunchedEffect(liveRecognizerState.errorMessage) {
        val err = liveRecognizerState.errorMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(err)
        liveRecognizer.clearError()
    }

    LaunchedEffect(initialItemId) {
        if (initialItemId != null && initialItemId > 0L) {
            navController.navigate(DumpItRoute.ItemDetail(initialItemId)) {
                launchSingleTop = true
            }
            onConsumeInitialItem()
        }
    }

    LaunchedEffect(voiceRecording.errorMessage) {
        val error = voiceRecording.errorMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(error)
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            if (pendingMicPurposeIsLive) {
                homeViewModel.onAction(HomeAction.OpenLiveVoiceChat)
                liveRecognizer.start(settings.languageMode)
            } else {
                homeViewModel.onAction(HomeAction.StartVoiceRecording)
            }
        } else {
            showMicFallbackDialog = true
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        val pair = pendingReminderPair
        pendingReminderPair = null
        if (pair != null) {
            homeViewModel.onAction(HomeAction.ConfirmReminder(pair.first, pair.second))
            if (!PermissionHelper.canScheduleExactAlarms(context)) {
                showExactAlarmPrompt = true
            } else if (!settings.hasShownBatteryPrompt && PermissionHelper.shouldSuggestBatteryWhitelist(context)) {
                onMarkBatteryPromptShown()
                showBatteryPrompt = true
            }
        }
    }

    val attachLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val attachedText = readAttachmentSnippet(context, uri)
            homeViewModel.onAction(HomeAction.AppendAttachment(attachedText))
        }
    }

    val toggleMicCapture: () -> Unit = {
        if (voiceRecording.isRecording) {
            homeViewModel.onAction(HomeAction.StopVoiceRecording)
        } else if (PermissionHelper.hasRecordAudioPermission(context)) {
            homeViewModel.onAction(HomeAction.StartVoiceRecording)
        } else {
            pendingMicPurposeIsLive = false
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val openLiveVoiceMode: () -> Unit = {
        if (PermissionHelper.hasRecordAudioPermission(context)) {
            homeViewModel.onAction(HomeAction.OpenLiveVoiceChat)
            liveRecognizer.start(settings.languageMode)
        } else {
            pendingMicPurposeIsLive = true
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val openAttachmentPicker: () -> Unit = {
        attachLauncher.launch(arrayOf("text/*", "image/*", "audio/*", "application/pdf"))
    }

    val confirmReminderWithPermissions: (Long, Long) -> Unit = { itemId, triggerAtMillis ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !PermissionHelper.hasNotificationPermission(context)
        ) {
            pendingReminderPair = itemId to triggerAtMillis
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            homeViewModel.onAction(HomeAction.ConfirmReminder(itemId, triggerAtMillis))
            if (!PermissionHelper.canScheduleExactAlarms(context)) {
                showExactAlarmPrompt = true
            } else if (!settings.hasShownBatteryPrompt && PermissionHelper.shouldSuggestBatteryWhitelist(context)) {
                onMarkBatteryPromptShown()
                showBatteryPrompt = true
            }
        }
    }

    LaunchedEffect(homeState.statusNotice) {
        val notice = homeState.statusNotice ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(notice)
        homeViewModel.onAction(HomeAction.DismissStatusNotice)
    }

    val selectedTab = when {
        destination?.hasRoute<DumpItRoute.Search>() == true -> BottomNavDestination.SEARCH
        destination?.hasRoute<DumpItRoute.Inbox>() == true -> BottomNavDestination.INBOX
        destination?.hasRoute<DumpItRoute.Archive>() == true -> BottomNavDestination.ARCHIVE
        else -> BottomNavDestination.HOME
    }

    val isTopLevelDestination = destination == null ||
        destination.hasRoute<DumpItRoute.Home>() ||
        destination.hasRoute<DumpItRoute.Search>() ||
        destination.hasRoute<DumpItRoute.Inbox>() ||
        destination.hasRoute<DumpItRoute.Archive>()

    val navigateTab: (DumpItRoute) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.startDestinationId) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    val onSelectBottomDestination: (BottomNavDestination) -> Unit = { target ->
        val route = target.route
        if (route == null) {
            showCreateSheet = true
        } else {
            navigateTab(route)
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(bottom = if (isTopLevelDestination && !isImeVisible) 76.dp else 12.dp)
            )
        }
    ) { _ ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            val useRail = maxWidth >= 600.dp
            val bottomNavInset = if (useRail) 12.dp else 84.dp

            Box(modifier = Modifier.fillMaxSize()) {
                Row(modifier = Modifier.fillMaxSize()) {
                    if (isTopLevelDestination && useRail) {
                        NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                            BottomNavDestination.entries.forEach { item ->
                                val isSelected = item == selectedTab && item.route != null
                                NavigationRailItem(
                                    selected = isSelected,
                                    onClick = { onSelectBottomDestination(item) },
                                    icon = {
                                        Icon(
                                            imageVector = if (isSelected) item.selectedIcon else item.icon,
                                            contentDescription = item.label
                                        )
                                    },
                                    label = { Text(item.label) }
                                )
                            }
                        }
                    }

                    NavHost(
                        navController = navController,
                        startDestination = DumpItRoute.Home,
                        modifier = Modifier.weight(1f)
                    ) {
                        composable<DumpItRoute.Home>(
                            enterTransition = { tabEnterTransition() },
                            exitTransition = { tabExitTransition() }
                        ) {
                            HomeScreen(
                                uiState = homeState,
                                bottomNavInset = bottomNavInset,
                                isImeVisible = isImeVisible,
                                isVoiceListening = voiceRecording.isRecording,
                                voiceBars = voiceRecording.waveformBars,
                                recordingDurationMs = voiceRecording.elapsedMs,
                                onAction = homeViewModel::onAction,
                                onMicClick = toggleMicCapture,
                                onOpenLiveVoice = openLiveVoiceMode,
                                onAttachClick = openAttachmentPicker,
                                onOpenSettings = {
                                    navController.navigate(DumpItRoute.Settings) {
                                        launchSingleTop = true
                                    }
                                },
                                onOpenFolder = { folderId ->
                                    navController.navigate(DumpItRoute.FolderDetail(folderId))
                                },
                                onOpenItem = { itemId ->
                                    navController.navigate(DumpItRoute.ItemDetail(itemId))
                                },
                                onConfirmReminder = confirmReminderWithPermissions,
                                modifier = Modifier.navigationBarsPadding()
                            )
                        }

                        composable<DumpItRoute.Search>(
                            enterTransition = { tabEnterTransition() },
                            exitTransition = { tabExitTransition() }
                        ) {
                            SearchTabScreen(
                                searchQuery = homeState.searchQuery,
                                folders = homeState.folders,
                                pagedResults = pagedSearchResults,
                                bottomNavInset = bottomNavInset,
                                onQueryChange = { query ->
                                    homeViewModel.onAction(HomeAction.UpdateSearchQuery(query))
                                },
                                onSelectFolder = { folderId ->
                                    navController.navigate(DumpItRoute.FolderDetail(folderId))
                                },
                                onSelectItem = { itemId ->
                                    navController.navigate(DumpItRoute.ItemDetail(itemId))
                                },
                                modifier = Modifier.navigationBarsPadding()
                            )
                        }

                        composable<DumpItRoute.Inbox>(
                            enterTransition = { tabEnterTransition() },
                            exitTransition = { tabExitTransition() }
                        ) {
                            InboxTabScreen(
                                inboxItems = inboxItems,
                                bottomNavInset = bottomNavInset,
                                onSelectItem = { itemId ->
                                    navController.navigate(DumpItRoute.ItemDetail(itemId))
                                },
                                modifier = Modifier.navigationBarsPadding()
                            )
                        }

                        composable<DumpItRoute.Archive>(
                            enterTransition = { tabEnterTransition() },
                            exitTransition = { tabExitTransition() }
                        ) {
                            ArchiveTabScreen(
                                searchQuery = archiveQuery,
                                pagedArchived = pagedArchivedResults,
                                bottomNavInset = bottomNavInset,
                                onQueryChange = homeViewModel::updateArchiveSearchQuery,
                                onRestore = { itemId ->
                                    homeViewModel.onAction(HomeAction.RestoreItem(itemId))
                                },
                                onDeletePermanently = { itemId ->
                                    homeViewModel.onAction(HomeAction.DeleteItemPermanently(itemId))
                                },
                                modifier = Modifier.navigationBarsPadding()
                            )
                        }

                        composable<DumpItRoute.FolderDetail>(
                            enterTransition = {
                                slideInHorizontally(tween(260, easing = SmoothEaseOut)) { it / 5 } +
                                    fadeIn(tween(240, easing = SmoothEaseOut))
                            },
                            exitTransition = {
                                slideOutHorizontally(tween(220, easing = SmoothEaseOut)) { it / 5 } +
                                    fadeOut(tween(180))
                            }
                        ) {
                            val viewModel: FolderDetailViewModel = hiltViewModel()
                            val state by viewModel.uiState.collectAsStateWithLifecycle()
                            val items = viewModel.pagedItems.collectAsLazyPagingItems()
                            FolderDetailScreen(
                                uiState = state,
                                pagedItems = items,
                                onBack = { navController.popBackStack() },
                                onOpenFolder = { subId ->
                                    navController.navigate(DumpItRoute.FolderDetail(subId))
                                },
                                onOpenItem = { itemId ->
                                    navController.navigate(DumpItRoute.ItemDetail(itemId))
                                },
                                onCreateSubfolder = viewModel::createSubfolder,
                                onRenameFolder = viewModel::renameFolder,
                                onMergeInto = viewModel::mergeInto,
                                onMoveToParent = viewModel::moveToParent,
                                onDeleteFolder = viewModel::deleteFolder,
                                onDismissNotice = viewModel::dismissNotice
                            )
                        }

                        composable<DumpItRoute.ItemDetail>(
                            enterTransition = {
                                slideInHorizontally(tween(260, easing = SmoothEaseOut)) { it / 5 } +
                                    fadeIn(tween(240, easing = SmoothEaseOut))
                            },
                            exitTransition = {
                                slideOutHorizontally(tween(220, easing = SmoothEaseOut)) { it / 5 } +
                                    fadeOut(tween(180))
                            }
                        ) {
                            val viewModel: ItemDetailViewModel = hiltViewModel()
                            val state by viewModel.uiState.collectAsStateWithLifecycle()
                            ItemDetailScreen(
                                uiState = state,
                                onBack = { navController.popBackStack() },
                                onMoveToFolder = viewModel::moveToFolder,
                                onToggleAudio = viewModel::toggleAudioPlayback,
                                onSeekAudio = viewModel::seekAudio,
                                onRefreshResearch = viewModel::refreshResearch,
                                onToggleArchive = viewModel::toggleArchiveState,
                                onDeletePermanently = viewModel::deletePermanently,
                                onQuestionChange = viewModel::updateAssistantQuestion,
                                onAskAssistant = viewModel::askAssistant,
                                onSpeakToggle = viewModel::speakSummaryOrAnswer,
                                onDismissNotice = viewModel::dismissNotice
                            )
                        }

                        composable<DumpItRoute.Settings>(
                            enterTransition = {
                                slideInHorizontally(tween(260, easing = SmoothEaseOut)) { it / 5 } +
                                    fadeIn(tween(240, easing = SmoothEaseOut))
                            },
                            exitTransition = {
                                slideOutHorizontally(tween(220, easing = SmoothEaseOut)) { it / 5 } +
                                    fadeOut(tween(180))
                            }
                        ) {
                            val settingsViewModel: SettingsViewModel = hiltViewModel()
                            val settingsState by settingsViewModel.uiState.collectAsStateWithLifecycle()
                            SettingsScreen(
                                uiState = settingsState,
                                onBack = { navController.popBackStack() },
                                onSelectThemeMode = settingsViewModel::setThemeMode,
                                onToggleDynamicColor = settingsViewModel::setDynamicColor,
                                onSelectAutoPurgeDays = settingsViewModel::setAutoArchivePurgeDays,
                                onSelectLanguageMode = settingsViewModel::setLanguageMode,
                                onToggleSpeakAiReplies = settingsViewModel::setSpeakAiReplies,
                                onToggleSpeakReminders = settingsViewModel::setSpeakReminders,
                                onUpdateApiKeys = settingsViewModel::updateApiKeyOverrides,
                                onRetry = settingsViewModel::retry
                            )
                        }
                    }
                }

                AnimatedVisibility(
                    visible = isTopLevelDestination && !useRail && !isImeVisible,
                    enter = fadeIn(tween(180, easing = SmoothEaseOut)) +
                        slideInVertically(tween(220, easing = SmoothEaseOut)) { it / 2 },
                    exit = fadeOut(tween(140)) +
                        slideOutVertically(tween(160)) { it / 2 },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    DumpItPillNavBar(
                        selectedDestination = selectedTab,
                        useDynamicColors = settings.dynamicColor,
                        onBrandClick = { navigateTab(DumpItRoute.Home) },
                        onSelectDestination = onSelectBottomDestination
                    )
                }
            }
        }
    }

    if (showCreateSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = {
                if (voiceRecording.isRecording) homeViewModel.onAction(HomeAction.StopVoiceRecording)
                showCreateSheet = false
            },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Quick capture",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    TextButton(
                        onClick = {
                            showCreateSheet = false
                            openLiveVoiceMode()
                        }
                    ) {
                        Text("Live AI Voice")
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                CaptureInputBar(
                    draftText = homeState.draftText,
                    isVoiceListening = voiceRecording.isRecording,
                    voiceBars = voiceRecording.waveformBars,
                    recordingDurationMs = voiceRecording.elapsedMs,
                    onDraftChange = { homeViewModel.onAction(HomeAction.UpdateDraftText(it)) },
                    onSubmit = {
                        homeViewModel.onAction(HomeAction.SubmitDraft)
                        showCreateSheet = false
                    },
                    onMicClick = toggleMicCapture,
                    onAttachClick = openAttachmentPicker
                )
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }

    if (homeState.liveVoiceChat.isOpen) {
        LiveVoiceTalkSheet(
            chatState = homeState.liveVoiceChat,
            recognizerState = liveRecognizerState,
            onToggleMic = {
                when {
                    homeState.liveVoiceChat.isSpeaking -> {
                        homeViewModel.onAction(HomeAction.InterruptLiveVoiceSpeech)
                        liveRecognizer.start(settings.languageMode)
                    }
                    liveRecognizerState.isListening -> liveRecognizer.stop()
                    else -> liveRecognizer.start(settings.languageMode)
                }
            },
            onClose = {
                liveRecognizer.stop()
                homeViewModel.onAction(HomeAction.CloseLiveVoiceChat)
            }
        )
    }

    if (showMicFallbackDialog) {
        AlertDialog(
            onDismissRequest = { showMicFallbackDialog = false },
            title = { Text("Microphone unavailable") },
            text = { Text("Type your note directly in the capture box.") },
            confirmButton = {
                Button(onClick = { showMicFallbackDialog = false }) { Text("OK") }
            }
        )
    }

    if (showExactAlarmPrompt) {
        AlertDialog(
            onDismissRequest = { showExactAlarmPrompt = false },
            title = { Text("Exact reminder timing") },
            text = { Text("Allow Alarms & reminders in system settings so alerts fire on the exact minute.") },
            dismissButton = {
                TextButton(onClick = { showExactAlarmPrompt = false }) { Text("Later") }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showExactAlarmPrompt = false
                        PermissionHelper.openExactAlarmSettings(context)
                    }
                ) {
                    Text("Open settings")
                }
            }
        )
    }

    if (showBatteryPrompt) {
        AlertDialog(
            onDismissRequest = { showBatteryPrompt = false },
            title = { Text("Reliable background reminders") },
            text = { Text("Battery restrictions on this device can delay scheduled alarms. Allow unrestricted battery usage for timely alerts.") },
            dismissButton = {
                TextButton(onClick = { showBatteryPrompt = false }) { Text("Not now") }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showBatteryPrompt = false
                        PermissionHelper.openBatteryOptimizationSettings(context)
                    }
                ) {
                    Text("Allow")
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LiveVoiceTalkSheet(
    chatState: LiveVoiceChatState,
    recognizerState: LiveRecognizerSnapshot,
    onToggleMic: () -> Unit,
    onClose: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Gemini Live Voice",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = chatState.languageMode.label,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "End"
                    )
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SpeechWaveformStrip(
                        bars = recognizerState.waveformBars,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(34.dp)
                    )
                    if (chatState.isThinking) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                    val spokenLive = recognizerState.partialTranscript.ifBlank {
                        chatState.lastUserUtterance
                    }
                    if (spokenLive.isNotBlank()) {
                        Text(
                            text = spokenLive,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(
                        text = chatState.lastAiReply,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (!chatState.lastFiledBadge.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = "Saved · ${chatState.lastFiledBadge}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledIconButton(
                    onClick = onToggleMic,
                    modifier = Modifier.size(54.dp),
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Icon(
                        imageVector = if (recognizerState.isListening || chatState.isSpeaking) {
                            Icons.Rounded.Stop
                        } else {
                            Icons.Rounded.Mic
                        },
                        contentDescription = "Voice toggle"
                    )
                }
                Spacer(modifier = Modifier.width(16.dp))
                OutlinedButton(onClick = onClose) {
                    Text("End")
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

private fun AnimatedContentTransitionScope<NavBackStackEntry>.tabEnterTransition(): EnterTransition {
    val fromIndex = tabOrder(initialState)
    val toIndex = tabOrder(targetState)
    if (fromIndex < 0 || toIndex < 0) {
        return fadeIn(tween(220, easing = SmoothEaseOut))
    }
    val direction = if (toIndex >= fromIndex) 1 else -1
    return slideInHorizontally(tween(260, easing = SmoothEaseOut)) { width ->
        (width * 0.08f * direction).toInt()
    } + fadeIn(tween(240, easing = SmoothEaseOut))
}

private fun AnimatedContentTransitionScope<NavBackStackEntry>.tabExitTransition(): ExitTransition {
    val fromIndex = tabOrder(initialState)
    val toIndex = tabOrder(targetState)
    if (fromIndex < 0 || toIndex < 0) {
        return fadeOut(tween(180))
    }
    val direction = if (toIndex >= fromIndex) -1 else 1
    return slideOutHorizontally(tween(220, easing = SmoothEaseOut)) { width ->
        (width * 0.06f * direction).toInt()
    } + fadeOut(tween(180))
}

private fun tabOrder(entry: NavBackStackEntry): Int {
    val destination = entry.destination
    return when {
        destination.hasRoute<DumpItRoute.Home>() -> 0
        destination.hasRoute<DumpItRoute.Search>() -> 1
        destination.hasRoute<DumpItRoute.Inbox>() -> 2
        destination.hasRoute<DumpItRoute.Archive>() -> 3
        else -> -1
    }
}

private fun readAttachmentSnippet(context: Context, uri: Uri): String {
    val mimeType = context.contentResolver.getType(uri).orEmpty()
    if (mimeType.startsWith("text/")) {
        val content = runCatching {
            context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { reader ->
                reader.readText().trim().take(400)
            }
        }.getOrNull().orEmpty()
        if (content.isNotEmpty()) return content
    }
    var displayName = "Attachment"
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) {
                    displayName = cursor.getString(index) ?: displayName
                }
            }
        }
    return "[$displayName]"
}
