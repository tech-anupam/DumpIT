package dev.dumpit.anupam.data.ai

import dev.dumpit.anupam.data.preferences.UserSettingsRepository
import dev.dumpit.anupam.data.repository.FolderRepository
import dev.dumpit.anupam.domain.model.DefaultFolder
import dev.dumpit.anupam.domain.model.Item
import dev.dumpit.anupam.domain.model.LanguageMode
import kotlinx.coroutines.flow.first
import java.io.File
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CaptureAiCoordinator @Inject constructor(
    private val firebaseAiClientProvider: FirebaseAiClientProvider,
    private val geminiRestClient: GeminiRestClient,
    private val groqRestClient: GroqRestClient,
    private val localFallbackAnalyzer: LocalFallbackAnalyzer,
    private val userSettingsRepository: UserSettingsRepository,
    private val folderRepository: FolderRepository,
    private val aiKeyConfig: AiKeyConfig
) {

    suspend fun warmUpLazily() {
        firebaseAiClientProvider.warmUp()
    }

    suspend fun analyzeCapture(rawText: String): ParsedCaptureAnalysis {
        val now = ZonedDateTime.now()
        val settings = userSettingsRepository.settingsFlow.first()
        val geminiKey = aiKeyConfig.effectiveGeminiKey(settings)
        val groqKey = aiKeyConfig.effectiveGroqKey(settings)
        val folders = folderRepository.observeFolders().first()
        val existingFolders = folders.filter { it.parentFolderId == null }.map { it.name }
        val existingSubfolders = folders.filter { it.parentFolderId != null }.map { it.name }
        val prompt = buildAnalysisPrompt(
            rawText = rawText,
            now = now,
            existingFolders = existingFolders,
            existingSubfolders = existingSubfolders,
            languageMode = settings.languageMode
        )

        groqRestClient.analyzeCapture(prompt, groqKey)?.let {
            return normalizeAnalysis(it, now, existingFolders, existingSubfolders, "Groq")
        }
        geminiRestClient.analyzeCapture(prompt, geminiKey)?.let {
            return normalizeAnalysis(it, now, existingFolders, existingSubfolders, "Gemini")
        }
        firebaseAiClientProvider.analyzeCapture(prompt)?.let {
            return normalizeAnalysis(it, now, existingFolders, existingSubfolders, "Firebase AI")
        }
        return localFallbackAnalyzer.analyze(rawText, now)
    }

    suspend fun runLiveVoiceTurn(
        spokenText: String,
        recentHistory: String
    ): LiveVoiceOutcome {
        val now = ZonedDateTime.now()
        val settings = userSettingsRepository.settingsFlow.first()
        val geminiKey = aiKeyConfig.effectiveGeminiKey(settings)
        val groqKey = aiKeyConfig.effectiveGroqKey(settings)
        val folders = folderRepository.observeFolders().first()
        val topFolders = folders.filter { it.parentFolderId == null }.map { it.name }
        val subFolders = folders.filter { it.parentFolderId != null }.map { it.name }
        val prompt = buildLiveVoicePrompt(
            spokenText = spokenText,
            recentHistory = recentHistory,
            now = now,
            topFolders = topFolders,
            subFolders = subFolders,
            languageMode = settings.languageMode
        )

        val response = geminiRestClient.liveVoiceTurn(prompt, geminiKey)
            ?: groqRestClient.liveVoiceTurn(prompt, groqKey)

        if (response == null) {
            val fallback = localFallbackAnalyzer.analyze(spokenText, now)
            return LiveVoiceOutcome(
                spokenReply = fallback.assistantReply,
                savedCapture = fallback
            )
        }

        val parsedCapture = if (response.shouldSave) {
            normalizeAnalysis(
                raw = AiCaptureAnalysis(
                    title = response.title,
                    folder = response.folder,
                    subfolder = response.subfolder,
                    tags = response.tags,
                    summary = response.summary,
                    reminderIso = response.reminderIso,
                    confidence = 0.9f,
                    assistantReply = response.reply,
                    shouldResearch = response.shouldResearch
                ),
                now = now,
                existingFolders = topFolders,
                existingSubfolders = subFolders,
                provider = "Gemini Voice"
            )
        } else {
            null
        }

        return LiveVoiceOutcome(
            spokenReply = response.reply.trim().ifEmpty { "Got it." },
            savedCapture = parsedCapture
        )
    }

    suspend fun researchItem(item: Item): AiResearchResult? {
        if (item.researchedAt != null && !item.researchText.isNullOrBlank()) {
            return AiResearchResult(
                summaryText = item.researchText,
                sources = item.researchSources,
                providerName = "Cached"
            )
        }
        val settings = userSettingsRepository.settingsFlow.first()
        val geminiKey = aiKeyConfig.effectiveGeminiKey(settings)
        val groqKey = aiKeyConfig.effectiveGroqKey(settings)
        val queryText = item.rawText.ifBlank { item.transcript.ifBlank { item.title } }
        val langInstruction = when (settings.languageMode) {
            LanguageMode.HINDI -> "Write clear research notes in natural Hindi."
            LanguageMode.ENGLISH, LanguageMode.AUTO -> "Write clear research notes in clean English."
        }
        val prompt = buildString {
            appendLine(langInstruction)
            appendLine("Format cleanly using Markdown bullet points (`- `) and **bold** key terms for fast scanning.")
            appendLine("Cover practical insights, feasibility, options, and concrete next steps in 4 to 6 crisp points.")
            appendLine("Topic: ${item.title}")
            appendLine("Details: $queryText")
        }

        groqRestClient.researchTopic(prompt, groqKey)?.let { return it }
        geminiRestClient.researchTopic(prompt, geminiKey)?.let { return it }
        return firebaseAiClientProvider.researchTopic(prompt)
    }

    suspend fun transcribeAudioFile(audioFile: File): String? {
        val settings = userSettingsRepository.settingsFlow.first()
        val groqKey = aiKeyConfig.effectiveGroqKey(settings)
        val geminiKey = aiKeyConfig.effectiveGeminiKey(settings)

        groqRestClient.transcribeAudio(
            audioFile = audioFile,
            apiKey = groqKey,
            languageCode = settings.languageMode.speechTag
        )?.let { return it }

        return geminiRestClient.transcribeAudio(audioFile, geminiKey)
    }

    suspend fun askAssistant(item: Item?, userPrompt: String): String {
        val settings = userSettingsRepository.settingsFlow.first()
        val geminiKey = aiKeyConfig.effectiveGeminiKey(settings)
        val groqKey = aiKeyConfig.effectiveGroqKey(settings)
        val replyLang = when (settings.languageMode) {
            LanguageMode.HINDI -> "Reply in natural Hindi."
            LanguageMode.ENGLISH -> "Reply in natural English."
            LanguageMode.AUTO -> "Reply in natural English (or Hindi if the user spoke in Hindi)."
        }

        val prompt = buildString {
            appendLine("You are DumpIT, a helpful personal voice assistant.")
            appendLine("$replyLang Keep it concise in 1 to 3 spoken-friendly sentences.")
            if (item != null) {
                appendLine("Note title: ${item.title}")
                appendLine("Folder: ${item.folderName}")
                appendLine("Summary: ${item.summary}")
                appendLine("Content: ${item.rawText.ifBlank { item.transcript }}")
                if (!item.researchText.isNullOrBlank()) {
                    appendLine("Research: ${item.researchText.take(600)}")
                }
            }
            appendLine("User says: $userPrompt")
        }

        geminiRestClient.askFollowUp(prompt, geminiKey)?.let { return it }
        firebaseAiClientProvider.askFollowUp(prompt)?.let { return it }
        groqRestClient.askFollowUp(prompt, groqKey)?.let { return it }
        return if (item != null) {
            "Saved in ${item.folderName}. ${item.summary}"
        } else {
            "Saved locally while offline."
        }
    }

    private fun buildAnalysisPrompt(
        rawText: String,
        now: ZonedDateTime,
        existingFolders: List<String>,
        existingSubfolders: List<String>,
        languageMode: LanguageMode
    ): String {
        val isoNow = now.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
        val zoneId = now.zone.id
        val outputLanguageRule = when (languageMode) {
            LanguageMode.HINDI -> "Write title, summary, and assistantReply in clean natural Hindi."
            LanguageMode.ENGLISH, LanguageMode.AUTO ->
                "Translate any Hinglish/Hindi/slang into crisp, direct English for title, summary, and assistantReply (e.g. \"merko sbji lene jaana hai aaj\" -> title \"Buy vegetables today\", folder \"Tasks\", subfolder \"Errands\", summary \"Go out and buy vegetables today.\")."
        }
        return """
            You organize personal captures into clean structured JSON.
            Return ONLY valid JSON with these exact keys:
            {
              "title": "clean 2-5 word title",
              "folder": "exact match from top-level folders",
              "subfolder": "concise 1-2 word subfolder inside that folder or null",
              "tags": ["word1", "word2"],
              "summary": "one clean direct sentence without # symbols or 'User says'",
              "reminderIso": "ISO-8601 datetime with offset or null",
              "confidence": 0.0 to 1.0,
              "assistantReply": "warm natural 1-sentence confirmation",
              "shouldResearch": true or false
            }
            Current date/time: $isoNow
            Timezone: $zoneId
            Top-level folders: ${existingFolders.joinToString(", ")}
            Existing subfolders: ${existingSubfolders.joinToString(", ")}
            Rules:
            - $outputLanguageRule
            - folder MUST be one of: Ideas, Tasks, Reminders, Research, Personal, Inbox.
            - Always assign a fitting 1-2 word subfolder when folder is Ideas, Tasks, Reminders, Research, or Personal (prefer matching an existing subfolder when applicable; set subfolder to null if folder is Inbox).
            - Set shouldResearch=true ONLY when folder is Ideas or Research. For Tasks, Reminders, Personal, or Inbox, ALWAYS set shouldResearch=false.
            - Never include # in tags, title, or summary.
            - If confidence < 0.55, set folder to "Inbox" and subfolder to null.
            - Never invent reminderIso unless the user mentions a time, date, or reminder intent.
            Input: $rawText
        """.trimIndent()
    }

    private fun buildLiveVoicePrompt(
        spokenText: String,
        recentHistory: String,
        now: ZonedDateTime,
        topFolders: List<String>,
        subFolders: List<String>,
        languageMode: LanguageMode
    ): String {
        val isoNow = now.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
        val langRule = when (languageMode) {
            LanguageMode.HINDI -> "Respond in natural conversational Hindi."
            LanguageMode.ENGLISH -> "Respond in natural conversational English."
            LanguageMode.AUTO -> "Respond naturally in the user's language (English or Hindi/Hinglish)."
        }
        return """
            You are DumpIT's real-time voice AI assistant.
            Return ONLY valid JSON:
            {
              "reply": "natural spoken response in 1-2 short sentences",
              "shouldSave": true or false,
              "title": "clean 2-5 word English title if shouldSave=true",
              "folder": "Ideas, Tasks, Reminders, Research, Personal, or Inbox",
              "subfolder": "1-2 word subfolder or null",
              "summary": "one clean direct sentence if shouldSave=true",
              "tags": ["word1", "word2"],
              "reminderIso": "ISO-8601 datetime with offset or null",
              "shouldResearch": true or false
            }
            Current date/time: $isoNow (${now.zone.id})
            Top-level folders: ${topFolders.joinToString(", ")}
            Existing subfolders: ${subFolders.joinToString(", ")}
            Recent conversation:
            $recentHistory
            Rules:
            - $langRule
            - If the user expresses a task, errand, idea, note, or reminder, set shouldSave=true, organize it cleanly into folder + subfolder, and confirm naturally in reply.
            - If the user is only greeting or asking a quick conversational question with nothing to file, set shouldSave=false and answer directly.
            - shouldResearch=true ONLY when folder is Ideas or Research.
            User spoke: $spokenText
        """.trimIndent()
    }

    private fun normalizeAnalysis(
        raw: AiCaptureAnalysis,
        now: ZonedDateTime,
        existingFolders: List<String>,
        existingSubfolders: List<String>,
        provider: String
    ): ParsedCaptureAnalysis {
        val confidence = raw.confidence.coerceIn(0f, 1f)
        val candidateFolder = raw.folder.trim()
        val matchedTop = existingFolders.firstOrNull {
            it.equals(candidateFolder, ignoreCase = true)
        }
        val finalFolder = when {
            confidence < 0.55f || candidateFolder.isEmpty() -> DefaultFolder.INBOX.folderName
            matchedTop != null -> matchedTop
            else -> DefaultFolder.INBOX.folderName
        }

        val rawSub = raw.subfolder?.trim()?.removePrefix("#").orEmpty()
        val finalSubfolder = if (
            finalFolder.equals(DefaultFolder.INBOX.folderName, ignoreCase = true) ||
            rawSub.isEmpty() ||
            rawSub.equals("null", ignoreCase = true) ||
            rawSub.equals(finalFolder, ignoreCase = true)
        ) {
            null
        } else {
            existingSubfolders.firstOrNull { it.equals(rawSub, ignoreCase = true) } ?: rawSub
        }

        val reminderMillis = parseReminderIso(raw.reminderIso, now.zone, now.toInstant().toEpochMilli())
        val isIdeaOrResearch = finalFolder.equals(DefaultFolder.IDEAS.folderName, ignoreCase = true) ||
            finalFolder.equals(DefaultFolder.RESEARCH.folderName, ignoreCase = true)

        val reply = raw.assistantReply.trim().ifEmpty {
            val location = if (finalSubfolder != null) "$finalFolder / $finalSubfolder" else finalFolder
            if (reminderMillis != null) {
                "Filed under $location with a reminder ready to confirm."
            } else {
                "Filed under $location."
            }
        }
        val cleanTags = raw.tags
            .map { it.trim().removePrefix("#").lowercase() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(4)

        return ParsedCaptureAnalysis(
            title = raw.title.trim().removePrefix("#").ifEmpty { "Captured note" },
            folderName = finalFolder,
            subfolderName = finalSubfolder,
            tags = cleanTags,
            summary = raw.summary.trim().removePrefix("#"),
            parsedReminderAtMillis = reminderMillis,
            confidence = confidence,
            assistantReply = reply,
            shouldResearch = isIdeaOrResearch,
            providerName = provider
        )
    }

    private fun parseReminderIso(iso: String?, zone: ZoneId, minFutureMillis: Long): Long? {
        val value = iso?.trim().orEmpty()
        if (value.isEmpty() || value.equals("null", ignoreCase = true)) return null
        val epoch = runCatching { OffsetDateTime.parse(value).toInstant().toEpochMilli() }.getOrNull()
            ?: runCatching { ZonedDateTime.parse(value).toInstant().toEpochMilli() }.getOrNull()
            ?: runCatching { Instant.parse(value).toEpochMilli() }.getOrNull()
            ?: runCatching { LocalDateTime.parse(value).atZone(zone).toInstant().toEpochMilli() }.getOrNull()
            ?: return null
        return if (epoch > minFutureMillis - 60_000L) epoch else null
    }
}
