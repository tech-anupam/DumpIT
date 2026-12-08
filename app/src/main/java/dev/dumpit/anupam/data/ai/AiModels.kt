package dev.dumpit.anupam.data.ai

import dev.dumpit.anupam.domain.model.ResearchSource
import kotlinx.serialization.Serializable

@Serializable
data class AiCaptureAnalysis(
    val title: String = "",
    val folder: String = "Inbox",
    val subfolder: String? = null,
    val tags: List<String> = emptyList(),
    val summary: String = "",
    val reminderIso: String? = null,
    val confidence: Float = 0.5f,
    val assistantReply: String = "",
    val shouldResearch: Boolean = false
)

@Serializable
data class LiveVoiceTurnResponse(
    val reply: String = "",
    val shouldSave: Boolean = false,
    val title: String = "",
    val folder: String = "Inbox",
    val subfolder: String? = null,
    val summary: String = "",
    val tags: List<String> = emptyList(),
    val reminderIso: String? = null,
    val shouldResearch: Boolean = false
)

data class ParsedCaptureAnalysis(
    val title: String,
    val folderName: String,
    val subfolderName: String?,
    val tags: List<String>,
    val summary: String,
    val parsedReminderAtMillis: Long?,
    val confidence: Float,
    val assistantReply: String,
    val shouldResearch: Boolean,
    val providerName: String
)

data class AiResearchResult(
    val summaryText: String,
    val sources: List<ResearchSource>,
    val providerName: String
)

data class LiveVoiceOutcome(
    val spokenReply: String,
    val savedCapture: ParsedCaptureAnalysis?
)
