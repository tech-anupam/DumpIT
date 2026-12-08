package dev.dumpit.anupam.data.ai

import android.content.Context
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.GoogleSearch
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.generationConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.dumpit.anupam.di.IoDispatcher
import dev.dumpit.anupam.domain.model.ResearchSource
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FirebaseAiClientProvider @Inject constructor(
    @ApplicationContext private val context: Context,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    private val json: Json
) {
    private val initMutex = Mutex()
    @Volatile
    private var initializationChecked = false
    @Volatile
    private var firebaseAvailable = false
    @Volatile
    private var structuredModel: GenerativeModel? = null
    @Volatile
    private var searchModel: GenerativeModel? = null
    @Volatile
    private var chatModel: GenerativeModel? = null

    suspend fun warmUp(): Boolean = withContext(ioDispatcher) {
        ensureModelsInitialized()
    }

    suspend fun analyzeCapture(prompt: String): AiCaptureAnalysis? = withContext(ioDispatcher) {
        if (!ensureModelsInitialized()) return@withContext null
        val model = structuredModel ?: return@withContext null
        runCatching {
            val response = model.generateContent(prompt)
            val text = response.text?.trim().orEmpty()
            if (text.isEmpty()) return@runCatching null
            json.decodeFromString<AiCaptureAnalysis>(text)
        }.getOrNull()
    }

    suspend fun researchTopic(prompt: String): AiResearchResult? = withContext(ioDispatcher) {
        if (!ensureModelsInitialized()) return@withContext null
        val model = searchModel ?: return@withContext null
        runCatching {
            val response = model.generateContent(prompt)
            val text = response.text?.trim().orEmpty()
            if (text.isEmpty()) return@runCatching null
            val chunks = response.candidates.firstOrNull()
                ?.groundingMetadata
                ?.groundingChunks
                .orEmpty()
            val sources = chunks.mapNotNull { chunk ->
                val web = chunk.web ?: return@mapNotNull null
                val uri = web.uri?.trim().orEmpty()
                if (uri.isEmpty()) return@mapNotNull null
                ResearchSource(
                    title = web.title?.trim()?.ifEmpty { uri } ?: uri,
                    url = uri
                )
            }.distinctBy { it.url }
            AiResearchResult(
                summaryText = text,
                sources = sources,
                providerName = "Firebase AI"
            )
        }.getOrNull()
    }

    suspend fun askFollowUp(prompt: String): String? = withContext(ioDispatcher) {
        if (!ensureModelsInitialized()) return@withContext null
        val model = chatModel ?: return@withContext null
        runCatching {
            model.generateContent(prompt).text?.trim()?.takeIf { it.isNotEmpty() }
        }.getOrNull()
    }

    private suspend fun ensureModelsInitialized(): Boolean {
        if (initializationChecked) return firebaseAvailable
        return initMutex.withLock {
            if (initializationChecked) return@withLock firebaseAvailable
            val ready = runCatching {
                val appReady = FirebaseApp.getApps(context).isNotEmpty() ||
                    FirebaseApp.initializeApp(context) != null
                if (!appReady) return@runCatching false

                val ai = Firebase.ai(backend = GenerativeBackend.googleAI())
                val analysisSchema = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(),
                        "folder" to Schema.string(),
                        "tags" to Schema.array(Schema.string()),
                        "summary" to Schema.string(),
                        "reminderIso" to Schema.string(),
                        "confidence" to Schema.float(),
                        "assistantReply" to Schema.string(),
                        "shouldResearch" to Schema.boolean()
                    ),
                    optionalProperties = listOf("reminderIso")
                )

                structuredModel = ai.generativeModel(
                    modelName = "gemini-2.5-flash-lite",
                    generationConfig = generationConfig {
                        responseMimeType = "application/json"
                        responseSchema = analysisSchema
                        temperature = 0.2f
                    }
                )
                searchModel = ai.generativeModel(
                    modelName = "gemini-2.5-flash",
                    tools = listOf(Tool.googleSearch())
                )
                chatModel = ai.generativeModel(
                    modelName = "gemini-2.5-flash-lite",
                    generationConfig = generationConfig {
                        temperature = 0.4f
                    }
                )
                true
            }.getOrDefault(false)
            firebaseAvailable = ready
            initializationChecked = true
            ready
        }
    }
}
