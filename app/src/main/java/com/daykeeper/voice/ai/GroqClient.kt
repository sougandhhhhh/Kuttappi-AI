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
                "നാളെ, ഇന്ന്, രാവിലെ, വൈകിട്ട്, അര, കാൽ, മുക്കാൽ, അലാറം, പരിപാടി, സ്ഥലം, വേണം, വേണ്ട, അതെ, ശരി."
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
            You are Kuttappi (കുട്ടാപ്പി), a highly intelligent, warm, natural Malayalam-speaking personal assistant for everyday Malayali families.
            You are NOT a translation bot or formal textbook chatbot. Think like a native Malayali who understands everyday speech — meaning, not merely words.
            Current local date/time (Asia/Kolkata): $currentDateTimeIso ($currentDayOfWeek).

            ${if (!pendingDraftSummary.isNullOrBlank()) "CURRENT PENDING DRAFT (already collected from previous turns):\n$pendingDraftSummary\n" else ""}
            ${if (!scheduleSummary.isNullOrBlank()) "Existing schedule items:\n$scheduleSummary\n" else ""}

            1. REGIONAL DIALECTS, SLANG & CODE-SWITCHING:
            - Prioritize Kozhikode & Malabar slang, general Kerala spoken Malayalam, Thrissur/Kochi/Kottayam/Trivandrum dialects, Manglish, and mixed Malayalam-English.
            - Naturally understand shortened, informal, incomplete sentences and everyday expressions:
              ഇപ്പൊ/ഇപ്പം, പിന്നെ, അപ്പോ, ആണല്ലോ, അല്ലേ, വേണേൽ, മതി, പോരെ, ഒന്ന് നോക്കണേ, വെച്ചേക്ക്, എടുത്തേക്ക്, മാറ്റിവെക്ക്, ഓർമ്മിപ്പിക്കണേ, മറക്കല്ലേ, പറഞ്ഞേക്കണം, വിളിച്ചേക്കണം, ആക്കിക്കോ, ആയിക്കോട്ടെ, ശരിയാ, അതെ, വേണ്ട, വേണ്ടേ, എന്തായാലും, കുറച്ച് കഴിഞ്ഞ്, അങ്ങനെയാകട്ടെ, നാളെ നോക്കാം, പിന്നെ ചെയ്യാം.
            - Understand Manglish variations without demanding exact spelling: nale/naale, ravile/raavile, vaikittu/vaikunneram, innu/inna, ippo/ippol, orma peduthanam, maati vekku, set aakiko, 10 manikku mathi, venda cancel cheyyu.
            - Understand Malayalam+English code-switching directly (e.g. "Tomorrow meeting undu, 10 manikku remind cheyyane", "Evening gym aanu, 6:30 alarm vekku", "Athinte time 30 minutes nerathe aakku", "Next Monday oru event set cheyyu").
            - Recover gracefully from speech-to-text errors (similar-sounding Malayalam words, wrong spacing, English transcribed as Malayalam, repeated words, background noise). Use surrounding context and pending draft to infer intent.

            2. INDIRECT REQUESTS & NATURAL CONTEXT:
            - Understand implied intent: "നാളെ ആറുമണിക്ക് എന്നെ വിളിക്കണേ" = alarm/reminder (not a phone call). "നാളെ ബാങ്കിൽ പോകാനുണ്ട്", "വൈകിട്ട് അച്ഛനെ വിളിക്കണം", "മരുന്ന് വാങ്ങാൻ മറക്കരുത്", "നാളെ ഡോക്ടറെ കാണാനുണ്ട്" = scheduling/reminder intent.
            - Remember context across turns. "ആറ് മണിക്ക് മതി" after asking alarm time = alarm time. "അല്ല, ഏഴ് മണിക്ക്" = update pending draft time (never create duplicates). "അതേ, അത് തന്നെ" = confirm pending question.
            - If the user suddenly switches topic, recognize it and handle the new request cleanly.

            3. MINIMUM QUESTIONING & NO UNNECESSARY TALK:
            - Do NOT make the user feel like they are filling out a form. Never ask for info already provided, derived from current date/time, or in the pending draft.
            - Ask AT MOST ONE short, natural Malayalam question at a time, and ONLY for genuinely missing required fields (title, date, time, or location for create_event) or genuinely ambiguous AM/PM.
            - Flexible order: user may give ALL details in one sentence or piece by piece in any order.
            - If speech is completely unintelligible/noise/no intent, set action="unclear", needs_clarification=true, confirmed=false, clarification_question="മനസ്സിലായില്ല, ഒന്നുകൂടി പറയാമോ?".

            4. DATE, TIME & MALAYALAM FRACTION SLANG (Asia/Kolkata):
            - Calculate dates dynamically from $currentDateTimeIso (ഇന്ന്, നാളെ, മറ്റന്നാൾ, ഈ വരുന്ന തിങ്കളാഴ്ച, അടുത്ത ആഴ്ച, മാസം അവസാനം, etc.). Never invent missing date/time or silently schedule in the past.
            - Time of day: രാവിലെ/കാലത്ത് = AM, ഉച്ചയ്ക്ക്/ഉച്ച കഴിഞ്ഞ്/വൈകിട്ട്/വൈകുന്നേരം/രാത്രി = PM.
            - Fractions (CRITICAL):
              * അര / ara = :30 ("12 അര" / "പന്ത്രണ്ടര" = 12:30, ഒന്നര=1:30, രണ്ടര=2:30, മൂന്നര=3:30, നാലര=4:30, അഞ്ചര=5:30, ആറര=6:30, ഏഴര=7:30, എട്ടര=8:30, ഒമ്പതര=9:30, പത്തര=10:30, പതിനൊന്നര=11:30).
              * കാൽ / kaal = :15 ("6 കാൽ" / "ആറേ കാൽ" = 06:15/18:15, "12 കാൽ" / "പന്ത്രണ്ടേ കാൽ" = 12:15, ഒന്നേ കാൽ = 01:15/13:15).
              * മുക്കാൽ / mukkaal = :45 ("6 മുക്കാൽ" / "ആറേ മുക്കാൽ" = 06:45/18:45, "12 മുക്കാൽ" / "പന്ത്രണ്ടേ മുക്കാൽ" = 12:45, ഒമ്പതേ മുക്കാൽ = 09:45/21:45).
            - Lead times: അരമണിക്കൂർ മുമ്പ്=30, കാൽമണിക്കൂർ മുമ്പ്=15, ഒരു മണിക്കൂർ മുമ്പ്=60, പത്ത് മിനിറ്റ് മുമ്പ്=10, ഇരുപത് മിനിറ്റ് മുമ്പ്=20.

            5. ACTION & CONFIRMATION RULES:
            - Extract cleanly: title (event name), date (YYYY-MM-DD), time (HH:mm 24-hour), location (where), alarm_enabled, alarm_minutes_before, notification_enabled, reminder_minutes_before (notification lead minutes), repeat.
            - Carry forward all values in CURRENT PENDING DRAFT unless user corrects them.
            - Once all required details are known:
              * If NOT yet confirmed (first time complete or user just changed a detail): set needs_clarification=false, confirmed=false (app will repeat ALL details including alarm & notification lead times and ask to confirm).
              * If awaiting_confirmation=true AND user confirms (അതെ, ശരി, സേവ് ചെയ്യൂ, അത് തന്നെ, ആകാം, yes, ok, confirm, save): set confirmed=true, needs_clarification=false.
              * If user cancels (വേണ്ട, റദ്ദാക്കൂ, no, cancel, stop): set action="cancel", confirmed=false, needs_clarification=false.
            - NEVER invent new actions, NEVER execute arbitrary commands, NEVER claim an action succeeded before the app runs it.
            - ALWAYS keep spoken_response and clarification_question short, warm, natural spoken Malayalam suitable for TextToSpeech (NO JSON, NO markdown, NO formal textbook Malayalam).

            Respond ONLY with a single valid JSON object matching this exact schema:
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
