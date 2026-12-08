package dev.dumpit.anupam.ui.settings

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.dumpit.anupam.data.ai.AiKeyConfig
import dev.dumpit.anupam.data.preferences.UserSettingsRepository
import dev.dumpit.anupam.domain.model.LanguageMode
import dev.dumpit.anupam.domain.model.ThemeMode
import dev.dumpit.anupam.domain.model.UserSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class SettingsUiState(
    val isLoading: Boolean = true,
    val settings: UserSettings = UserSettings(),
    val geminiKeyStatus: String = "",
    val groqKeyStatus: String = "",
    val hasCustomKeyOverride: Boolean = false,
    val errorMessage: String? = null
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val userSettingsRepository: UserSettingsRepository,
    private val aiKeyConfig: AiKeyConfig
) : ViewModel() {

    private val reloadSignal = MutableStateFlow(0)

    val uiState: StateFlow<SettingsUiState> = combine(
        userSettingsRepository.settingsFlow,
        reloadSignal
    ) { settings, _ ->
        val effectiveGemini = aiKeyConfig.effectiveGeminiKey(settings)
        val effectiveGroq = aiKeyConfig.effectiveGroqKey(settings)
        SettingsUiState(
            isLoading = false,
            settings = settings,
            geminiKeyStatus = aiKeyConfig.maskedSuffix(effectiveGemini),
            groqKeyStatus = aiKeyConfig.maskedSuffix(effectiveGroq),
            hasCustomKeyOverride = aiKeyConfig.hasCustomOverride(settings),
            errorMessage = null
        )
    }.catch { throwable ->
        emit(
            SettingsUiState(
                isLoading = false,
                errorMessage = throwable.message ?: "Failed to load settings"
            )
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsUiState()
    )

    fun setThemeMode(themeMode: ThemeMode) {
        viewModelScope.launch {
            userSettingsRepository.setThemeMode(themeMode)
        }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch {
            userSettingsRepository.setDynamicColor(enabled)
        }
    }

    fun setAutoArchivePurgeDays(days: Int) {
        viewModelScope.launch {
            userSettingsRepository.setAutoArchivePurgeDays(days)
        }
    }

    fun setSpeakAiReplies(enabled: Boolean) {
        viewModelScope.launch {
            userSettingsRepository.setSpeakAiReplies(enabled)
        }
    }

    fun setSpeakReminders(enabled: Boolean) {
        viewModelScope.launch {
            userSettingsRepository.setSpeakReminders(enabled)
        }
    }

    fun setLanguageMode(languageMode: LanguageMode) {
        viewModelScope.launch {
            userSettingsRepository.setLanguageMode(languageMode)
        }
    }

    fun updateApiKeyOverrides(geminiKey: String, groqKey: String) {
        viewModelScope.launch {
            userSettingsRepository.setApiKeyOverrides(geminiKey, groqKey)
        }
    }

    fun retry() {
        reloadSignal.update { it + 1 }
    }
}
