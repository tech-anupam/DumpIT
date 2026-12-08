package dev.dumpit.anupam

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.dumpit.anupam.data.alarm.ReminderScheduler
import dev.dumpit.anupam.data.preferences.UserSettingsRepository
import dev.dumpit.anupam.domain.model.ThemeMode
import dev.dumpit.anupam.domain.model.UserSettings
import dev.dumpit.anupam.ui.navigation.DumpItNavHost
import dev.dumpit.anupam.ui.theme.DumpItTheme
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class MainViewModel @Inject constructor(
    private val userSettingsRepository: UserSettingsRepository
) : ViewModel() {

    val userSettings: StateFlow<UserSettings> = userSettingsRepository.settingsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = UserSettings()
        )

    fun markBatteryPromptShown() {
        viewModelScope.launch {
            userSettingsRepository.markBatteryPromptShown()
        }
    }
}

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val deepLinkItemId = mutableStateOf<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        readDeepLink(intent)

        setContent {
            val mainViewModel: MainViewModel = hiltViewModel()
            val settings by mainViewModel.userSettings.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val useDarkTheme = when (settings.themeMode) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> systemDark
            }

            DumpItTheme(
                darkTheme = useDarkTheme,
                dynamicColor = settings.dynamicColor
            ) {
                DumpItNavHost(
                    settings = settings,
                    initialItemId = deepLinkItemId.value,
                    onConsumeInitialItem = { deepLinkItemId.value = null },
                    onMarkBatteryPromptShown = mainViewModel::markBatteryPromptShown
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        readDeepLink(intent)
    }

    private fun readDeepLink(intent: Intent?) {
        val itemId = intent?.getLongExtra(ReminderScheduler.EXTRA_ITEM_ID, -1L) ?: -1L
        if (itemId > 0L) {
            deepLinkItemId.value = itemId
        }
    }
}
