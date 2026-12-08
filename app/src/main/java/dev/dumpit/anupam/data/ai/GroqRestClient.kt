package dev.dumpit.anupam.data.ai

import dev.dumpit.anupam.di.IoDispatcher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GroqRestClient @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val json: Json,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher
) {
    private val mediaTypeJson = "application/json; charset=utf-8".toMediaType()

    suspend fun analyzeCapture(prompt: String, apiKey: String): AiCaptureAnalysis? =
        withContext(ioDispatcher) {
            if (apiKey.isBlank()) return@withContext null
            val models = listOf("openai/gpt-oss-20b", "qwen/qwen3.8-27b", "openai/gpt-oss-120b")
            for (model in models) {
                val content = executeChat(
                    model = model,
                    apiKey = apiKey,
                    prompt = prompt,
                    jsonMode = true,
                    maxTokens = 520
                ) ?: continue
                val cleaned = content
                    .removePrefix("```json")
                    .removePrefix("```")
                    .removeSuffix("```")
                    .trim()
                val parsed = runCatching {
                    json.decodeFromString<AiCaptureAnalysis>(cleaned)
                }.getOrNull()
                if (parsed != null) return@withContext parsed
            }
            null
        }

    suspend fun researchTopic(prompt: String, apiKey: String): AiResearchResult? =
        withContext(ioDispatcher) {
            if (apiKey.isBlank()) return@withContext null
            val models = listOf("openai/gpt-oss-120b", "openai/gpt-oss-20b", "qwen/qwen3.8-27b")
            for (model in models) {
                val content = executeChat(
                    model = model,
                    apiKey = apiKey,
                    prompt = prompt,
                    jsonMode = false,
                    maxTokens = 700
                ) ?: continue
                return@withContext AiResearchResult(
                    summaryText = content,
                    sources = emptyList(),
                    providerName = "Groq"
                )
            }
            null
        }

    suspend fun askFollowUp(prompt: String, apiKey: String): String? =
        withContext(ioDispatcher) {
            if (apiKey.isBlank()) return@withContext null
            val models = listOf("openai/gpt-oss-20b", "qwen/qwen3.8-27b")
            for (model in models) {
                val content = executeChat(
                    model = model,
                    apiKey = apiKey,
                    prompt = prompt,
                    jsonMode = false,
                    maxTokens = 320
                )
                if (!content.isNullOrBlank()) return@withContext content
            }
            null
        }

    suspend fun liveVoiceTurn(prompt: String, apiKey: String): LiveVoiceTurnResponse? =
        withContext(ioDispatcher) {
            if (apiKey.isBlank()) return@withContext null
            val models = listOf("openai/gpt-oss-20b", "qwen/qwen3.8-27b")
            for (model in models) {
                val content = executeChat(
                    model = model,
                    apiKey = apiKey,
                    prompt = prompt,
                    jsonMode = true,
                    maxTokens = 450
                ) ?: continue
                val cleaned = content
                    .removePrefix("```json")
                    .removePrefix("```")
                    .removeSuffix("```")
                    .trim()
                val parsed = runCatching {
                    json.decodeFromString<LiveVoiceTurnResponse>(cleaned)
                }.getOrNull()
                if (parsed != null) return@withContext parsed
            }
            null
        }

    suspend fun transcribeAudio(
        audioFile: File,
        apiKey: String,
        languageCode: String?
    ): String? = withContext(ioDispatcher) {
        if (apiKey.isBlank() || !audioFile.exists() || audioFile.length() == 0L) {
            return@withContext null
        }
        val models = listOf("whisper-large-v3", "whisper-large-v3-turbo")
        for (model in models) {
            val builder = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart(
                    "file",
                    audioFile.name,
                    audioFile.asRequestBody("audio/mp4".toMediaType())
                )
                .addFormDataPart("model", model)
                .addFormDataPart("response_format", "json")
                .addFormDataPart(
                    "prompt",
                    "Accurate transcription of natural English, Hindi, or Hinglish speech."
                )
            if (!languageCode.isNullOrBlank()) {
                builder.addFormDataPart("language", languageCode)
            }
            val request = Request.Builder()
                .url("https://api.groq.com/openai/v1/audio/transcriptions")
                .addHeader("Authorization", "Bearer $apiKey")
                .post(builder.build())
                .build()

            val text = runCatching {
                okHttpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use null
                    val raw = response.body?.string().orEmpty()
                    if (raw.isBlank()) return@use null
                    val obj = json.parseToJsonElement(raw).jsonObject
                    obj["text"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
                }
            }.getOrNull()
            if (text != null) return@withContext text
        }
        null
    }

    private fun executeChat(
        model: String,
        apiKey: String,
        prompt: String,
        jsonMode: Boolean,
        maxTokens: Int
    ): String? {
        val body = buildJsonObject {
            put("model", JsonPrimitive(model))
            put(
                "messages",
                buildJsonArray {
                    add(
                        buildJsonObject {
                            put("role", JsonPrimitive("user"))
                            put("content", JsonPrimitive(prompt))
                        }
                    )
                }
            )
            put("temperature", JsonPrimitive(if (jsonMode) 0.15 else 0.35))
            put("max_tokens", JsonPrimitive(maxTokens))
            if (jsonMode) {
                put(
                    "response_format",
                    buildJsonObject { put("type", JsonPrimitive("json_object")) }
                )
            }
        }

        val request = Request.Builder()
            .url("https://api.groq.com/openai/v1/chat/completions")
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
            .post(body.toString().toRequestBody(mediaTypeJson))
            .build()

        return runCatching {
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val raw = response.body?.string().orEmpty()
                if (raw.isBlank()) return@use null
                val root = json.parseToJsonElement(raw).jsonObject
                extractMessageText(root)
            }
        }.getOrNull()
    }

    private fun extractMessageText(root: JsonObject): String? {
        val choices = root["choices"] as? JsonArray ?: return null
        val first = choices.firstOrNull()?.jsonObject ?: return null
        val message = first["message"]?.jsonObject ?: return null
        return message["content"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
    }
}
