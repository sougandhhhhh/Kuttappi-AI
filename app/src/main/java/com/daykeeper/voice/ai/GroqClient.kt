package com.daykeeper.voice.ai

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
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class KuttappiAction(
    val action: String = "clarify",
    val id: Long? = null,
    val title: String? = null,
    val description: String? = null,
    val location: String? = null,
    val date: String? = null,
    val time: String? = null,
    val end_time: String? = null,
    val repeat: String? = "none",
    val reminder_minutes_before: Int? = 0,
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
    data class Failure(val userMessageMl: String, val isConfigError: Boolean = false) : AiResult<Nothing>()
}

@Singleton
class GroqClient @Inject constructor() {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    fun hasApiKey(): Boolean {
        val key = BuildConfig.GROQ_API_KEY
        return key.isNotBlank() && !key.contains("YOUR_GROQ_API_KEY")
    }

    /**
     * Transcribes a WAV utterance with Groq Whisper.
     * Uses whisper-large-v3-turbo first; falls back to whisper-large-v3 only if primary fails.
     */
    suspend fun transcribeAudio(wavFile: File): AiResult<String> = withContext(Dispatchers.IO) {
        if (!hasApiKey()) {
            return@withContext AiResult.Failure(
                "AI കീ സെറ്റ് ചെയ്തിട്ടില്ല.",
                isConfigError = true
            )
        }

        val primary = callWhisper(wavFile, "whisper-large-v3-turbo")
        if (primary is AiResult.Success) return@withContext primary

        // Fallback only when primary fails
        return@withContext callWhisper(wavFile, "whisper-large-v3")
    }

    private fun callWhisper(wavFile: File, model: String): AiResult<String> {
        val apiKey = BuildConfig.GROQ_API_KEY
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart(
                "file",
                wavFile.name,
                wavFile.asRequestBody("audio/wav".toMediaType())
            )
            .addFormDataPart("model", model)
            .addFormDataPart("language", "ml")
            .addFormDataPart(
                "prompt",
                "Malayalam, Manglish, English voice command about alarm, reminder, meeting, event, time, date."
            )
            .addFormDataPart("response_format", "json")
            .build()

        val request = Request.Builder()
            .url("https://api.groq.com/openai/v1/audio/transcriptions")
            .header("Authorization", "Bearer $apiKey")
            .post(body)
            .build()

        return try {
            client.newCall(request).execute().use { response ->
                when {
                    response.code == 401 -> AiResult.Failure("AI കീ ശരിയല്ല.", isConfigError = true)
                    response.code == 429 -> AiResult.Failure("ദയവായി അൽപ്പം കഴിഞ്ഞ് ശ്രമിക്കുക.")
                    !response.isSuccessful -> AiResult.Failure("ശബ്ദം മനസ്സിലാക്കാൻ കഴിഞ്ഞില്ല.")
                    else -> {
                        val raw = response.body?.string().orEmpty()
                        val text = json.parseToJsonElement(raw).jsonObject["text"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                        if (text.isBlank()) AiResult.Failure("ശബ്ദം കേട്ടില്ല, വീണ്ടും പറയൂ.")
                        else AiResult.Success(text)
                    }
                }
            }
        } catch (e: IOException) {
            AiResult.Failure("ഇന്റർനെറ്റ് കണക്ഷൻ പരിശോധിക്കുക.")
        } catch (e: Exception) {
            AiResult.Failure("ശബ്ദം മനസ്സിലാക്കാൻ കഴിഞ്ഞില്ല.")
        }
    }

    /**
     * Understands a Malayalam / Manglish / mixed command with conversation context
     * and returns a strict validated KuttappiAction JSON proposal.
     */
    suspend fun understandCommand(
        userText: String,
        history: List<ConversationTurn>,
        currentDateTimeIso: String,
        currentDayOfWeek: String,
        scheduleSummary: String? = null
    ): AiResult<KuttappiAction> = withContext(Dispatchers.IO) {
        if (!hasApiKey()) {
            return@withContext AiResult.Failure("AI കീ സെറ്റ് ചെയ്തിട്ടില്ല.", isConfigError = true)
        }

        val systemPrompt = """
            You are Kuttappi (കുട്ടാപ്പി), a warm, friendly Malayalam voice assistant for a busy father.
            Current local date/time (Asia/Kolkata): $currentDateTimeIso ($currentDayOfWeek).
            ${if (!scheduleSummary.isNullOrBlank()) "Relevant schedule items:\n$scheduleSummary\n" else ""}
            Understand Malayalam, Manglish, and mixed Malayalam-English naturally.
            Maintain context across turns. If the user previously asked to create an alarm and now only says "ആറ് മണിക്ക്", keep the create_alarm intent and resolve AM/PM carefully.
            Rules:
            - Calculate dates dynamically from the current Asia/Kolkata date.
            - "രാവിലെ ആറുമണി" = 06:00, "വൈകിട്ട് ആറുമണി" = 18:00, "ഉച്ചയ്ക്ക് 2" = 14:00, "രാത്രി 9" = 21:00.
            - If the user says only "ആറ് മണി" and AM/PM is genuinely ambiguous, set needs_clarification=true and ask a SHORT natural Malayalam question.
            - Never invent missing time/date; ask a short Malayalam clarification question instead.
            - Keep spoken_response and clarification_question short, warm, and natural in Malayalam (NO JSON, NO technical words).
            - Respond ONLY with a valid JSON object matching this exact schema:
            {
              "action": "create_alarm|create_reminder|create_event|edit_alarm|edit_reminder|edit_event|delete_alarm|delete_reminder|delete_event|get_calendar_events|get_upcoming_events|get_current_date_time|cancel|clarify",
              "id": null,
              "title": "short label or null",
              "description": "optional details or null",
              "location": "optional location or null",
              "date": "YYYY-MM-DD or null",
              "time": "HH:mm or null",
              "end_time": "HH:mm or null",
              "repeat": "none|daily|weekdays|weekends|weekly|monthly|yearly",
              "reminder_minutes_before": 0,
              "needs_clarification": false,
              "clarification_question": "short Malayalam question or null",
              "spoken_response": "short natural Malayalam response or null"
            }
        """.trimIndent()

        val messages: JsonArray = buildJsonArray {
            add(buildJsonObject {
                put("role", JsonPrimitive("system"))
                put("content", JsonPrimitive(systemPrompt))
            })
            history.takeLast(8).forEach { turn ->
                add(buildJsonObject {
                    put("role", JsonPrimitive(turn.role))
                    put("content", JsonPrimitive(turn.content))
                })
            }
            add(buildJsonObject {
                put("role", JsonPrimitive("user"))
                put("content", JsonPrimitive(userText))
            })
        }

        val payload = buildJsonObject {
            put("model", JsonPrimitive("llama-3.3-70b-versatile"))
            put("temperature", JsonPrimitive(0.2))
            put("response_format", buildJsonObject { put("type", JsonPrimitive("json_object")) })
            put("messages", messages)
        }

        val request = Request.Builder()
            .url("https://api.groq.com/openai/v1/chat/completions")
            .header("Authorization", "Bearer ${BuildConfig.GROQ_API_KEY}")
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()

        return@withContext try {
            client.newCall(request).execute().use { response ->
                when {
                    response.code == 401 -> AiResult.Failure("AI കീ ശരിയല്ല.", isConfigError = true)
                    response.code == 429 -> AiResult.Failure("ദയവായി അൽപ്പം കഴിഞ്ഞ് ശ്രമിക്കുക.")
                    !response.isSuccessful -> AiResult.Failure("ക്ഷമിക്കണം, വീണ്ടും ശ്രമിക്കാമോ?")
                    else -> {
                        val raw = response.body?.string().orEmpty()
                        val content = json.parseToJsonElement(raw)
                            .jsonObject["choices"]?.jsonArray?.firstOrNull()
                            ?.jsonObject?.get("message")
                            ?.jsonObject?.get("content")
                            ?.jsonPrimitive?.contentOrNull
                            ?: return@use AiResult.Failure("മനസ്സിലായില്ല, വീണ്ടും പറയൂ.")

                        val action = json.decodeFromString<KuttappiAction>(content)
                        AiResult.Success(action)
                    }
                }
            }
        } catch (e: IOException) {
            AiResult.Failure("ഇന്റർനെറ്റ് കണക്ഷൻ പരിശോധിക്കുക.")
        } catch (e: Exception) {
            AiResult.Failure("ക്ഷമിക്കണം, എനിക്ക് മനസ്സിലായില്ല. വീണ്ടും പറയൂ.")
        }
    }
}
