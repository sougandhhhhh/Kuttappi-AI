package com.daykeeper.voice.ai

import android.util.Base64
import android.util.Log
import com.daykeeper.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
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
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class KuttappiAction(
    val transcript: String? = null,
    val action: String = "clarify",
    val id: Long? = null,
    val title: String? = null,
    val description: String? = null,
    val location: String? = null,
    val date: String? = null,
    val time: String? = null,
    val end_time: String? = null,
    val repeat: String? = "none",
    val alarm_enabled: Boolean? = null,
    val alarm_minutes_before: Int? = null,
    val notification_enabled: Boolean? = null,
    val reminder_minutes_before: Int? = 0,
    val confirmed: Boolean = false,
    val needs_clarification: Boolean = false,
    val clarification_question: String? = null,
    val spoken_response: String? = null
)

data class ConversationTurn(
    val role: String, // "user" or "assistant"
    val content: String
)

sealed class AiResult<out T> {
    data class Success<T>(val data: T) : AiResult<T>()
    data class Failure(val userMessage: String, val isConfigError: Boolean = false) : AiResult<Nothing>()
}

/**
 * Gemini-only AI client with a centralized 3-level automatic failover priority manager:
 * Priority 1: gemini-3-flash-preview
 * Priority 2: gemini-3.1-flash-lite-preview
 * Priority 3: gemini-3.5-flash
 *
 * Every model receives the exact same canonical [KuttappiInstructions].
 * Sends raw WAV audio directly to Gemini (no separate Whisper/Groq transcription step).
 * Never logs or exposes the Gemini API key.
 */
@Singleton
class GeminiClient @Inject constructor() {

    private val tag = "GeminiAI"
    private val translationCache = ConcurrentHashMap<String, String>()

    @Volatile
    var activeModelId: String = GeminiModelConfig.priorityModels.first().modelId
        private set

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    private val baseClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    fun hasApiKey(): Boolean {
        val key = BuildConfig.GEMINI_API_KEY
        return key.isNotBlank() && !key.contains("YOUR_GEMINI_API_KEY")
    }

    /**
     * Native multimodal audio command understanding: sends raw Malayalam/Manglish/English WAV
     * directly to Gemini with automatic 3-level failover.
     */
    suspend fun understandAudioCommand(
        wavFile: File,
        history: List<ConversationTurn>,
        currentDateTimeIso: String,
        currentDayOfWeek: String,
        pendingDraftSummary: String? = null,
        scheduleSummary: String? = null
    ): AiResult<KuttappiAction> = withContext(Dispatchers.IO) {
        if (!hasApiKey()) {
            return@withContext AiResult.Failure(
                "Gemini API കീ സെറ്റ് ചെയ്തിട്ടില്ല.",
                isConfigError = true
            )
        }

        val audioBytes = runCatching { wavFile.readBytes() }.getOrElse {
            return@withContext AiResult.Failure("ശബ്ദം വായിക്കാൻ കഴിഞ്ഞില്ല.")
        }
        val audioBase64 = Base64.encodeToString(audioBytes, Base64.NO_WRAP)

        val systemPrompt = KuttappiInstructions.buildSystemPrompt(
            currentDateTimeIso = currentDateTimeIso,
            currentDayOfWeek = currentDayOfWeek,
            pendingDraftSummary = pendingDraftSummary,
            scheduleSummary = scheduleSummary
        )

        val contents = buildJsonArray {
            history.takeLast(10).forEach { turn ->
                val geminiRole = if (turn.role == "assistant") "model" else "user"
                add(buildJsonObject {
                    put("role", JsonPrimitive(geminiRole))
                    put("parts", buildJsonArray {
                        add(buildJsonObject { put("text", JsonPrimitive(turn.content)) })
                    })
                })
            }
            add(buildJsonObject {
                put("role", JsonPrimitive("user"))
                put("parts", buildJsonArray {
                    add(buildJsonObject {
                        put("inlineData", buildJsonObject {
                            put("mimeType", JsonPrimitive("audio/wav"))
                            put("data", JsonPrimitive(audioBase64))
                        })
                    })
                    add(buildJsonObject {
                        put(
                            "text",
                            JsonPrimitive(
                                "Listen carefully to this audio (may be Malayalam, Kozhikode/Malabar slang, Manglish, or English). " +
                                    "Understand the user's intent and return ONLY the required JSON object."
                            )
                        )
                    })
                })
            })
        }

        val payload = buildJsonObject {
            put("systemInstruction", buildJsonObject {
                put("parts", buildJsonArray {
                    add(buildJsonObject { put("text", JsonPrimitive(systemPrompt)) })
                })
            })
            put("contents", contents)
            put("generationConfig", buildJsonObject {
                put("temperature", JsonPrimitive(0.2))
                put("responseMimeType", JsonPrimitive("application/json"))
            })
        }

        return@withContext executeWithFailover(payload) { content ->
            val clean = stripCodeFences(content)
            json.decodeFromString<KuttappiAction>(clean)
        }
    }

    /**
     * Translates short event titles/locations between English and Malayalam with clean grammar & Title Case.
     * Results are cached in memory so toggling language mode is instant after the first lookup.
     */
    suspend fun translateBatch(
        texts: List<String>,
        toMalayalam: Boolean
    ): Map<String, String> = withContext(Dispatchers.IO) {
        val prefix = if (toMalayalam) "ml:" else "en:"
        val unique = texts.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (unique.isEmpty()) return@withContext emptyMap()

        val result = mutableMapOf<String, String>()
        val missing = mutableListOf<String>()
        for (t in unique) {
            val cached = translationCache[prefix + t]
            if (cached != null) result[t] = cached else missing.add(t)
        }
        if (missing.isEmpty() || !hasApiKey()) return@withContext result

        val target = if (toMalayalam) "natural Malayalam script" else "clean Title Case English with proper spelling & acronyms"
        val payload = buildJsonObject {
            put("systemInstruction", buildJsonObject {
                put("parts", buildJsonArray {
                    add(buildJsonObject {
                        put(
                            "text",
                            JsonPrimitive(
                                "Translate each input string into $target. Keep proper place names accurate. " +
                                    "Return ONLY a JSON object mapping each exact original string key to its translated string value."
                            )
                        )
                    })
                })
            })
            put("contents", buildJsonArray {
                add(buildJsonObject {
                    put("role", JsonPrimitive("user"))
                    put("parts", buildJsonArray {
                        add(buildJsonObject {
                            put("text", JsonPrimitive(buildJsonArray { missing.forEach { add(JsonPrimitive(it)) } }.toString()))
                        })
                    })
                })
            })
            put("generationConfig", buildJsonObject {
                put("temperature", JsonPrimitive(0.1))
                put("responseMimeType", JsonPrimitive("application/json"))
            })
        }

        val translated = executeWithFailover(payload) { content ->
            val clean = stripCodeFences(content)
            json.parseToJsonElement(clean).jsonObject
        }

        if (translated is AiResult.Success) {
            translated.data.forEach { (k, v) ->
                val text = v.jsonPrimitive.contentOrNull?.takeIf { it.isNotBlank() } ?: return@forEach
                translationCache[prefix + k] = text
                result[k] = text
            }
        }
        return@withContext result
    }

    /**
     * Executes a Gemini generateContent request with strict 3-level automatic failover:
     * Priority 1 -> Priority 2 -> Priority 3.
     * Immediately stops on HTTP 401/403 (invalid API key) without wasting retries.
     */
    private fun <T> executeWithFailover(
        payload: JsonObject,
        parser: (String) -> T
    ): AiResult<T> {
        val slots = GeminiModelConfig.priorityModels.filter { it.enabled }.sortedBy { it.priority }
        if (slots.isEmpty()) {
            return AiResult.Failure("No Gemini models configured.", isConfigError = true)
        }

        val bodyString = payload.toString()
        var lastError = "മനസ്സിലായില്ല, ഒന്നുകൂടി പറയാമോ?"

        for (slot in slots) {
            val client = baseClient.newBuilder()
                .readTimeout(slot.timeoutSeconds, TimeUnit.SECONDS)
                .build()

            val request = Request.Builder()
                .url("${GeminiModelConfig.BASE_URL}/${slot.modelId}:generateContent")
                .header("x-goog-api-key", BuildConfig.GEMINI_API_KEY)
                .header("Content-Type", "application/json")
                .post(bodyString.toRequestBody("application/json".toMediaType()))
                .build()

            Log.d(tag, "Trying ${slot.displayName} [${slot.modelId}] (instructions=${KuttappiInstructions.VERSION})")

            try {
                client.newCall(request).execute().use { response ->
                    when {
                        response.code == 401 || response.code == 403 -> {
                            Log.e(tag, "Auth error HTTP ${response.code} on ${slot.modelId} — stopping failover")
                            return AiResult.Failure("Gemini API കീ ശരിയല്ല.", isConfigError = true)
                        }
                        response.code == 429 || response.code == 404 || response.code >= 500 -> {
                            Log.w(tag, "Recoverable HTTP ${response.code} on ${slot.modelId} — failing over to next priority")
                            lastError = "ദയവായി അൽപ്പം കഴിഞ്ഞ് ശ്രമിക്കുക."
                        }
                        !response.isSuccessful -> {
                            Log.w(tag, "HTTP ${response.code} on ${slot.modelId} — failing over")
                            lastError = "മനസ്സിലായില്ല, ഒന്നുകൂടി പറയാമോ?"
                        }
                        else -> {
                            val raw = response.body?.string().orEmpty()
                            val text = extractCandidateText(raw)
                            if (text.isNullOrBlank()) {
                                Log.w(tag, "Empty candidate text from ${slot.modelId} — failing over")
                                lastError = "മനസ്സിലായില്ല, ഒന്നുകൂടി പറയാമോ?"
                            } else {
                                val parsed = runCatching { parser(text) }
                                if (parsed.isSuccess) {
                                    activeModelId = slot.modelId
                                    Log.i(tag, "Success via ${slot.modelId} (priority ${slot.priority})")
                                    return AiResult.Success(parsed.getOrThrow())
                                } else {
                                    Log.w(tag, "Malformed JSON from ${slot.modelId}: ${parsed.exceptionOrNull()?.message}")
                                    lastError = "മനസ്സിലായില്ല, ഒന്നുകൂടി പറയാമോ?"
                                }
                            }
                        }
                    }
                }
            } catch (e: IOException) {
                Log.w(tag, "Network error on ${slot.modelId}: ${e.message}")
                lastError = "ഇന്റർനെറ്റ് കണക്ഷൻ പരിശോധിക്കുക."
            } catch (e: Exception) {
                Log.w(tag, "Unexpected error on ${slot.modelId}: ${e.message}")
                lastError = "മനസ്സിലായില്ല, ഒന്നുകൂടി പറയാമോ?"
            }
        }

        return AiResult.Failure(lastError)
    }

    private fun extractCandidateText(raw: String): String? = runCatching {
        val root = json.parseToJsonElement(raw).jsonObject
        val candidates = root["candidates"]?.jsonArray ?: return@runCatching null
        val parts = candidates.firstOrNull()?.jsonObject?.get("content")?.jsonObject?.get("parts")?.jsonArray
            ?: return@runCatching null
        parts.firstOrNull()?.jsonObject?.get("text")?.jsonPrimitive?.contentOrNull?.trim()
    }.getOrNull()

    private fun stripCodeFences(content: String): String =
        content.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
}
