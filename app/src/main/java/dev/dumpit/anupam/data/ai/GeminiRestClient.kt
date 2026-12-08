package dev.dumpit.anupam.data.ai

import android.util.Base64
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
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GeminiRestClient @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val json: Json,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher
) {
    private val mediaTypeJson = "application/json; charset=utf-8".toMediaType()

    suspend fun analyzeCapture(prompt: String, apiKey: String): AiCaptureAnalysis? =
        withContext(ioDispatcher) {
            if (apiKey.isBlank()) return@withContext null
            val body = buildJsonObject {
                put(
                    "contents",
                    buildJsonArray {
                        add(
                            buildJsonObject {
                                put("role", JsonPrimitive("user"))
                                put(
                                    "parts",
                                    buildJsonArray {
                                        add(buildJsonObject { put("text", JsonPrimitive(prompt)) })
                                    }
                                )
                            }
                        )
                    }
                )
                put(
                    "generationConfig",
                    buildJsonObject {
                        put("responseMimeType", JsonPrimitive("application/json"))
                        put("temperature", JsonPrimitive(0.2))
                        put("maxOutputTokens", JsonPrimitive(512))
                    }
                )
            }
            val models = listOf("gemini-3.5-flash-lite", "gemini-3.5-flash", "gemini-flash-lite-latest")
            for (model in models) {
                val root = executeRequest(model, apiKey, body) ?: continue
                val text = extractCandidateText(root)
                val parsed = parseJson<AiCaptureAnalysis>(text)
                if (parsed != null) return@withContext parsed
            }
            null
        }

    suspend fun liveVoiceTurn(prompt: String, apiKey: String): LiveVoiceTurnResponse? =
        withContext(ioDispatcher) {
            if (apiKey.isBlank()) return@withContext null
            val body = buildJsonObject {
                put(
                    "contents",
                    buildJsonArray {
                        add(
                            buildJsonObject {
                                put("role", JsonPrimitive("user"))
                                put(
                                    "parts",
                                    buildJsonArray {
                                        add(buildJsonObject { put("text", JsonPrimitive(prompt)) })
                                    }
                                )
                            }
                        )
                    }
                )
                put(
                    "generationConfig",
                    buildJsonObject {
                        put("responseMimeType", JsonPrimitive("application/json"))
                        put("temperature", JsonPrimitive(0.35))
                        put("maxOutputTokens", JsonPrimitive(450))
                    }
                )
            }
            val models = listOf("gemini-3.5-flash-lite", "gemini-3.5-flash")
            for (model in models) {
                val root = executeRequest(model, apiKey, body) ?: continue
                val text = extractCandidateText(root)
                val parsed = parseJson<LiveVoiceTurnResponse>(text)
                if (parsed != null) return@withContext parsed
            }
            null
        }

    suspend fun researchTopic(prompt: String, apiKey: String): AiResearchResult? =
        withContext(ioDispatcher) {
            if (apiKey.isBlank()) return@withContext null
            val body = buildJsonObject {
                put(
                    "contents",
                    buildJsonArray {
                        add(
                            buildJsonObject {
                                put("role", JsonPrimitive("user"))
                                put(
                                    "parts",
                                    buildJsonArray {
                                        add(buildJsonObject { put("text", JsonPrimitive(prompt)) })
                                    }
                                )
                            }
                        )
                    }
                )
                put(
                    "generationConfig",
                    buildJsonObject {
                        put("temperature", JsonPrimitive(0.3))
                        put("maxOutputTokens", JsonPrimitive(768))
                    }
                )
            }
            val models = listOf("gemini-3.5-flash-lite", "gemini-3.5-flash")
            for (model in models) {
                val root = executeRequest(model, apiKey, body) ?: continue
                val text = extractCandidateText(root)
                if (text.isNotEmpty()) {
                    return@withContext AiResearchResult(
                        summaryText = text,
                        sources = emptyList(),
                        providerName = "Gemini"
                    )
                }
            }
            null
        }

    suspend fun askFollowUp(prompt: String, apiKey: String): String? =
        withContext(ioDispatcher) {
            if (apiKey.isBlank()) return@withContext null
            val body = buildJsonObject {
                put(
                    "contents",
                    buildJsonArray {
                        add(
                            buildJsonObject {
                                put("role", JsonPrimitive("user"))
                                put(
                                    "parts",
                                    buildJsonArray {
                                        add(buildJsonObject { put("text", JsonPrimitive(prompt)) })
                                    }
                                )
                            }
                        )
                    }
                )
                put(
                    "generationConfig",
                    buildJsonObject {
                        put("temperature", JsonPrimitive(0.4))
                        put("maxOutputTokens", JsonPrimitive(320))
                    }
                )
            }
            val models = listOf("gemini-3.5-flash-lite", "gemini-3.5-flash")
            for (model in models) {
                val root = executeRequest(model, apiKey, body) ?: continue
                val text = extractCandidateText(root)
                if (text.isNotEmpty()) return@withContext text
            }
            null
        }

    suspend fun transcribeAudio(audioFile: File, apiKey: String): String? =
        withContext(ioDispatcher) {
            if (apiKey.isBlank() || !audioFile.exists() || audioFile.length() == 0L) {
                return@withContext null
            }
            val encoded = runCatching {
                Base64.encodeToString(audioFile.readBytes(), Base64.NO_WRAP)
            }.getOrNull() ?: return@withContext null

            val body = buildJsonObject {
                put(
                    "contents",
                    buildJsonArray {
                        add(
                            buildJsonObject {
                                put("role", JsonPrimitive("user"))
                                put(
                                    "parts",
                                    buildJsonArray {
                                        add(
                                            buildJsonObject {
                                                put(
                                                    "text",
                                                    JsonPrimitive("Transcribe this audio accurately in plain text without commentary.")
                                                )
                                            }
                                        )
                                        add(
                                            buildJsonObject {
                                                put(
                                                    "inlineData",
                                                    buildJsonObject {
                                                        put("mimeType", JsonPrimitive("audio/mp4"))
                                                        put("data", JsonPrimitive(encoded))
                                                    }
                                                )
                                            }
                                        )
                                    }
                                )
                            }
                        )
                    }
                )
                put(
                    "generationConfig",
                    buildJsonObject {
                        put("temperature", JsonPrimitive(0.1))
                        put("maxOutputTokens", JsonPrimitive(512))
                    }
                )
            }
            val models = listOf("gemini-3.5-transcribe", "gemini-3.5-flash")
            for (model in models) {
                val root = executeRequest(model, apiKey, body) ?: continue
                val text = extractCandidateText(root)
                if (text.isNotEmpty()) return@withContext text
            }
            null
        }

    private fun executeRequest(model: String, apiKey: String, payload: JsonObject): JsonObject? {
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent"
        val request = Request.Builder()
            .url(url)
            .addHeader("x-goog-api-key", apiKey)
            .addHeader("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(mediaTypeJson))
            .build()

        return runCatching {
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val raw = response.body?.string().orEmpty()
                if (raw.isBlank()) return@use null
                json.parseToJsonElement(raw).jsonObject
            }
        }.getOrNull()
    }

    private fun extractCandidateText(root: JsonObject): String {
        val candidates = root["candidates"] as? JsonArray ?: return ""
        val first = candidates.firstOrNull()?.jsonObject ?: return ""
        val content = first["content"]?.jsonObject ?: return ""
        val parts = content["parts"]?.jsonArray ?: return ""
        return parts.mapNotNull { part ->
            part.jsonObject["text"]?.jsonPrimitive?.contentOrNull
        }.joinToString("\n").trim()
    }

    private inline fun <reified T> parseJson(rawText: String): T? {
        if (rawText.isBlank()) return null
        val cleaned = rawText
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        return runCatching { json.decodeFromString<T>(cleaned) }.getOrNull()
    }
}
