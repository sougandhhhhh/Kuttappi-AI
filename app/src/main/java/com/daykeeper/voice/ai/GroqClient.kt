package com.daykeeper.voice.ai

import com.daykeeper.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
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

    // Verified live models on Groq API (primary + fallback)
    private val primaryChatModel = "openai/gpt-oss-120b"
    private val fallbackChatModel = "qwen/qwen3.8-27b"

    fun hasApiKey(): Boolean {
        val key = BuildConfig.GROQ_API_KEY
        return key.isNotBlank() && !key.contains("YOUR_GROQ_API_KEY")
    }

    /**
     * Transcribes a WAV utterance with Groq Whisper.
     * Uses full whisper-large-v3 with language=ml as primary because it is dramatically more
     * accurate for Malayalam than turbo. Falls back to whisper-large-v3-turbo only if primary fails.
     */
    suspend fun transcribeAudio(
        wavFile: File,
        isMalayalam: Boolean = true
    ): AiResult<String> = withContext(Dispatchers.IO) {
        if (!hasApiKey()) {
            return@withContext AiResult.Failure(
                if (isMalayalam) "AI കീ സെറ്റ് ചെയ്തിട്ടില്ല." else "AI key not configured.",
                isConfigError = true
            )
        }

        val primary = callWhisper(wavFile, "whisper-large-v3", isMalayalam = true)
        if (primary is AiResult.Success) return@withContext primary

        // Fallback only when primary fails
        return@withContext callWhisper(wavFile, "whisper-large-v3-turbo", isMalayalam = true)
    }

    private fun callWhisper(
        wavFile: File,
        model: String,
        isMalayalam: Boolean
    ): AiResult<String> {
        val apiKey = BuildConfig.GROQ_API_KEY
        val formBuilder = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart(
                "file",
                wavFile.name,
                wavFile.asRequestBody("audio/wav".toMediaType())
            )
            .addFormDataPart("model", model)
            .addFormDataPart("language", "ml")
            .addFormDataPart("temperature", "0")
            .addFormDataPart(
                "prompt",
                "മലയാളം സംഭാഷണം: നാളെ, ഇന്ന്, മറ്റന്നാൾ, രാവിലെ, കാലത്ത്, ഉച്ചയ്ക്ക്, വൈകിട്ട്, വൈകുന്നേരം, രാത്രി, മണിക്ക്, അര, ഒന്നര, രണ്ടര, മൂന്നര, നാലര, അഞ്ചര, ആറര, ഏഴര, എട്ടര, ഒമ്പതര, പത്തര, പതിനൊന്നര, പന്ത്രണ്ടര, കാൽ, ആറേ കാൽ, മുക്കാൽ, ആറേ മുക്കാൽ, അരമണിക്കൂർ മുമ്പ്, കാൽമണിക്കൂർ മുമ്പ്, അലാറം, നോട്ടിഫിക്കേഷൻ, പരിപാടി, മീറ്റിംഗ്, ഡോക്ടർ, സ്ഥലം, ഹോസ്പിറ്റൽ, വേണം, വേണ്ട, അതെ, ശരി, സേവ് ചെയ്യൂ, റദ്ദാക്കൂ. Also English words: event, alarm, notification, reminder, meeting, doctor, location, yes, ok, cancel, save."
            )
            .addFormDataPart("response_format", "json")

        val request = Request.Builder()
            .url("https://api.groq.com/openai/v1/audio/transcriptions")
            .header("Authorization", "Bearer $apiKey")
            .post(formBuilder.build())
            .build()

        return try {
            client.newCall(request).execute().use { response ->
                when {
                    response.code == 401 -> AiResult.Failure(
                        if (isMalayalam) "AI കീ ശരിയല്ല." else "Invalid AI key.",
                        isConfigError = true
                    )
                    response.code == 429 -> AiResult.Failure(
                        if (isMalayalam) "ദയവായി അൽപ്പം കഴിഞ്ഞ് ശ്രമിക്കുക." else "AI is busy, please wait a moment."
                    )
                    !response.isSuccessful -> AiResult.Failure(
                        if (isMalayalam) "ശബ്ദം മനസ്സിലാക്കാൻ കഴിഞ്ഞില്ല (${response.code})."
                        else "Could not transcribe audio (${response.code})."
                    )
                    else -> {
                        val raw = response.body?.string().orEmpty()
                        val text = json.parseToJsonElement(raw)
                            .jsonObject["text"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                        if (text.isBlank()) {
                            AiResult.Failure(
                                if (isMalayalam) "ശബ്ദം കേട്ടില്ല, വീണ്ടും പറയൂ."
                                else "Didn't catch that. Please speak again."
                            )
                        } else {
                            AiResult.Success(text)
                        }
                    }
                }
            }
        } catch (e: IOException) {
            AiResult.Failure(
                if (isMalayalam) "ഇന്റർനെറ്റ് കണക്ഷൻ പരിശോധിക്കുക."
                else "Check your internet connection."
            )
        } catch (e: Exception) {
            AiResult.Failure(
                if (isMalayalam) "ശബ്ദം മനസ്സിലാക്കാൻ കഴിഞ്ഞില്ല."
                else "Speech recognition failed."
            )
        }
    }

    /**
     * Understands a Malayalam / Manglish / English command with multi-turn conversation context
     * and returns a strict KuttappiAction JSON proposal.
     */
    suspend fun understandCommand(
        userText: String,
        history: List<ConversationTurn>,
        currentDateTimeIso: String,
        currentDayOfWeek: String,
        isMalayalam: Boolean,
        pendingDraftSummary: String? = null,
        scheduleSummary: String? = null
    ): AiResult<KuttappiAction> = withContext(Dispatchers.IO) {
        if (!hasApiKey()) {
            return@withContext AiResult.Failure(
                if (isMalayalam) "AI കീ സെറ്റ് ചെയ്തിട്ടില്ല." else "AI key not configured.",
                isConfigError = true
            )
        }

        val systemPrompt = """
            You are Kuttappi (കുട്ടാപ്പി), a warm, friendly Malayalam voice assistant for a busy father.
            Current local date/time (Asia/Kolkata): $currentDateTimeIso ($currentDayOfWeek).
            CRITICAL LANGUAGE RULE: ALWAYS write spoken_response and clarification_question in short, warm, natural MALAYALAM (മലയാളം script) — even if the user speaks English, Manglish, or mixed Malayalam-English!
            Understand Malayalam, Manglish, and English seamlessly.

            ${if (!pendingDraftSummary.isNullOrBlank()) "CURRENT PENDING DRAFT (already collected from previous turns):\n$pendingDraftSummary\n" else ""}
            ${if (!scheduleSummary.isNullOrBlank()) "Existing schedule items:\n$scheduleSummary\n" else ""}

            STRICT RULES:
            - NO unnecessary questions, small talk, or extra follow-ups (do NOT ask about optional fields like location, repeat, or alarm unless the user mentions them or they are needed).
            - There is NO fixed sequence: the user may say ALL details in one sentence OR give them piece by piece in any order.
            - If you genuinely did NOT understand the user's speech (unclear, gibberish, unrelated noise, or cannot determine any intent):
              Set action = "unclear", needs_clarification = true, confirmed = false,
              clarification_question = "മനസ്സിലായില്ല, ഒന്നുകൂടി പറയാമോ?".
            - Extract every detail intelligently from natural Malayalam slang, colloquial speech, Manglish, and Whisper phonetic errors:
              * Clearly separate: title (what the event is), date (YYYY-MM-DD), time (HH:mm 24-hour), location (where), alarm_enabled, alarm_minutes_before, notification_enabled, reminder_minutes_before (notification lead minutes), repeat.
              * Examples of Malayalam slang separation:
                - "നാളെ കാലത്ത് ഏഴരയ്ക്ക് അപ്പൂപ്പനെ ഹോസ്പിറ്റലിൽ കൊണ്ടുപോകണം" -> title="അപ്പൂപ്പനെ ഹോസ്പിറ്റലിൽ കൊണ്ടുപോകുക", date=tomorrow, time="07:30", location="ഹോസ്പിറ്റൽ"
                - "12 അരയ്ക്ക് ഓഫീസിൽ മീറ്റിംഗ് ഉണ്ട്" -> title="ഓഫീസ് മീറ്റിംഗ്", time="12:30", location="ഓഫീസ്"
                - "വൈകിട്ട് ആറേ കാൽ കല്യാണത്തിന് പോകണം എറണാകുളം" -> title="കല്യാണം", time="18:15", location="എറണാകുളം"
                - "30 മിനിറ്റ് മുമ്പ് അലാറവും നോട്ടിഫിക്കേഷനും വേണം" -> alarm_enabled=true, alarm_minutes_before=30, notification_enabled=true, reminder_minutes_before=30
              * Carry forward all values already in CURRENT PENDING DRAFT unless the user changes them.
              * Only if a REQUIRED detail (title, date, time, or location for create_event) is missing OR AM/PM is genuinely ambiguous:
                Set needs_clarification = true, confirmed = false, and ask a SHORT natural Malayalam question ONLY for what is missing.
              * Once title, date, AND time are ALL known:
                - If the user has NOT yet confirmed (first time all details are present, or user just changed a detail):
                  Set needs_clarification = false, confirmed = false (the app will repeat all details and ask to confirm).
                - If CURRENT PENDING DRAFT already has all required details AND awaiting_confirmation=true AND user confirms ("yes", "ok", "confirm", "save", "അതെ", "ശരി", "സേവ് ചെയ്യൂ"):
                  Set confirmed = true, needs_clarification = false, and return the full draft details.
                - If user says "no", "cancel", "stop", "വേണ്ട", "റദ്ദാക്കൂ":
                  Set action = "cancel", confirmed = false, needs_clarification = false.
            - Relative dates & Malayalam spoken time expressions (CRITICAL):
              * Calculate dates dynamically from $currentDateTimeIso.
              * Time-of-day: "രാവിലെ"/"കാലത്ത്" = AM, "ഉച്ചയ്ക്ക്"/"വൈകിട്ട്"/"വൈകുന്നേരം"/"രാത്രി" = PM.
              * "അര" / "ara" = :30 (e.g. "12 അര" / "പന്ത്രണ്ടര" = 12:30, "ആറര" = 06:30/18:30, "ഒന്നര" = 01:30/13:30, "ഏഴര" = 07:30/19:30, "പത്തര" = 10:30/22:30, "എട്ടര" = 08:30/20:30, "ഒമ്പതര" = 09:30/21:30, "മൂന്നര" = 03:30/15:30, "നാലര" = 04:30/16:30, "അഞ്ചര" = 05:30/17:30).
              * "കാൽ" / "kaal" = :15 (e.g. "6 കാൽ" / "ആറേ കാൽ" = 06:15/18:15, "12 കാൽ" / "പന്ത്രണ്ടേ കാൽ" = 12:15, "ഒന്നേ കാൽ" = 01:15/13:15).
              * "മുക്കാൽ" / "mukkaal" = :45 (e.g. "6 മുക്കാൽ" / "ആറേ മുക്കാൽ" = 06:45/18:45, "12 മുക്കാൽ" / "പന്ത്രണ്ടേ മുക്കാൽ" = 12:45, "ഒമ്പതേ മുക്കാൽ" = 09:45/21:45).
              * Lead times: "അരമണിക്കൂർ മുമ്പ്" = 30 min, "കാൽമണിക്കൂർ മുമ്പ്" = 15 min, "ഒരു മണിക്കൂർ മുമ്പ്" = 60 min, "പത്ത് മിനിറ്റ് മുമ്പ്" = 10 min, "ഇരുപത് മിനിറ്റ് മുമ്പ്" = 20 min.
              * "രാവിലെ 6" / "6 am" = "06:00", "വൈകിട്ട് 6" / "6 pm" = "18:00", "ഉച്ചയ്ക്ക് 2" = "14:00", "രാത്രി 9" = "21:00".
            - Never invent missing date or time. Never output JSON or technical jargon inside spoken_response.

            Respond ONLY with a single valid JSON object matching this schema:
            {
              "action": "create_event|create_alarm|create_reminder|edit_alarm|edit_reminder|edit_event|delete_alarm|delete_reminder|delete_event|get_calendar_events|get_upcoming_events|get_current_date_time|cancel|unclear|clarify",
              "id": null,
              "title": "short label or null",
              "description": "optional details or null",
              "location": "optional location or null",
              "date": "YYYY-MM-DD or null",
              "time": "HH:mm or null",
              "end_time": "HH:mm or null",
              "repeat": "none|daily|weekdays|weekends|weekly|monthly|yearly",
              "alarm_enabled": null,
              "alarm_minutes_before": null,
              "notification_enabled": null,
              "reminder_minutes_before": 0,
              "confirmed": false,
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
            history.takeLast(10).forEach { turn ->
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

        val primary = callChat(primaryChatModel, messages, isMalayalam)
        if (primary is AiResult.Success) return@withContext primary

        // Retry with fast verified fallback model
        return@withContext callChat(fallbackChatModel, messages, isMalayalam)
    }

    private fun callChat(
        model: String,
        messages: JsonArray,
        isMalayalam: Boolean
    ): AiResult<KuttappiAction> {
        val payload = buildJsonObject {
            put("model", JsonPrimitive(model))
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

        return try {
            client.newCall(request).execute().use { response ->
                when {
                    response.code == 401 -> AiResult.Failure(
                        if (isMalayalam) "AI കീ ശരിയല്ല." else "Invalid AI key.",
                        isConfigError = true
                    )
                    response.code == 429 -> AiResult.Failure(
                        if (isMalayalam) "ദയവായി അൽപ്പം കഴിഞ്ഞ് ശ്രമിക്കുക." else "AI is busy, please wait a moment."
                    )
                    !response.isSuccessful -> AiResult.Failure(
                        if (isMalayalam) "ക്ഷമിക്കണം, വീണ്ടും ശ്രമിക്കാമോ? (${response.code})"
                        else "AI request failed (${response.code}). Please try again."
                    )
                    else -> {
                        val raw = response.body?.string().orEmpty()
                        val content = json.parseToJsonElement(raw)
                            .jsonObject["choices"]?.jsonArray?.firstOrNull()
                            ?.jsonObject?.get("message")
                            ?.jsonObject?.get("content")
                            ?.jsonPrimitive?.contentOrNull
                            ?.trim()
                            ?: return@use AiResult.Failure(
                                if (isMalayalam) "മനസ്സിലായില്ല, വീണ്ടും പറയൂ."
                                else "Couldn't understand that. Please try again."
                            )

                        val cleanJson = content
                            .removePrefix("```json")
                            .removePrefix("```")
                            .removeSuffix("```")
                            .trim()
                        val action = json.decodeFromString<KuttappiAction>(cleanJson)
                        AiResult.Success(action)
                    }
                }
            }
        } catch (e: IOException) {
            AiResult.Failure(
                if (isMalayalam) "ഇന്റർനെറ്റ് കണക്ഷൻ പരിശോധിക്കുക."
                else "Check your internet connection."
            )
        } catch (e: Exception) {
            AiResult.Failure(
                if (isMalayalam) "ക്ഷമിക്കണം, എനിക്ക് മനസ്സിലായില്ല. വീണ്ടും പറയൂ."
                else "Could not parse AI response. Please try again."
            )
        }
    }
}
