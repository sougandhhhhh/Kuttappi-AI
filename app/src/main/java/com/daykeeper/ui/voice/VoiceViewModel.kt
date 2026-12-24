package com.daykeeper.ui.voice

import android.content.Context
import android.content.pm.PackageManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.daykeeper.util.PreferencesManager
import com.daykeeper.voice.ai.AiResult
import com.daykeeper.voice.ai.ConversationTurn
import com.daykeeper.voice.ai.GroqClient
import com.daykeeper.voice.ai.KuttappiActionExecutor
import com.daykeeper.voice.ai.PendingEventDraft
import com.daykeeper.voice.audio.AudioRecorder
import com.daykeeper.voice.audio.RecordingResult
import com.daykeeper.voice.tts.VoiceOutputEngine
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import javax.inject.Inject

enum class AssistantState {
    IDLE,
    LISTENING,
    PROCESSING,
    SPEAKING,
    WAITING_FOR_RESPONSE,
    SUCCESS,
    ERROR
}

data class VoiceUiState(
    val assistantState: AssistantState = AssistantState.IDLE,
    val amplitude: Float = 0f,
    val hasRecordPermission: Boolean = false,
    val hasApiKey: Boolean = true,
    val isMalayalamTtsAvailable: Boolean = true,
    val isDarkTheme: Boolean = false,
    val language: String = "en",
    val statusHint: String? = null
)

@HiltViewModel
class VoiceViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val audioRecorder: AudioRecorder,
    private val groqClient: GroqClient,
    private val actionExecutor: KuttappiActionExecutor,
    private val voiceOutput: VoiceOutputEngine,
    private val preferencesManager: PreferencesManager
) : ViewModel() {

    private val zone = TimeZone.of("Asia/Kolkata")
    private val _uiState = MutableStateFlow(VoiceUiState())
    val uiState: StateFlow<VoiceUiState> = _uiState

    private val conversationHistory = mutableListOf<ConversationTurn>()
    private var pendingDraft: PendingEventDraft? = null
    private var activeJob: Job? = null

    private val confirmKeywords = listOf(
        "yes", "yeah", "yep", "sure", "ok", "okay", "confirm", "save", "go ahead",
        "do it", "correct", "right", "please save", "add it",
        "അതെ", "ശരി", "സേവ്", "ആകാം", "ചെയ്യൂ", "സമ്മതം", "athe", "shari", "okke"
    )

    init {
        refreshEnvironmentStatus()
        viewModelScope.launch {
            preferencesManager.observeTheme().collect { themeVal ->
                _uiState.update { it.copy(isDarkTheme = themeVal == 2) }
            }
        }
        viewModelScope.launch {
            preferencesManager.observeLanguage().collect { lang ->
                _uiState.update { it.copy(language = lang) }
            }
        }
    }

    fun toggleTheme() {
        val next = if (_uiState.value.isDarkTheme) 1 else 2
        preferencesManager.theme = next
    }

    fun toggleLanguage() {
        val next = if (_uiState.value.language == "ml") "en" else "ml"
        preferencesManager.language = next
    }

    fun refreshEnvironmentStatus() {
        val hasMic =
            context.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        _uiState.update {
            it.copy(
                hasRecordPermission = hasMic,
                hasApiKey = groqClient.hasApiKey(),
                isMalayalamTtsAvailable = voiceOutput.isMalayalamAvailable
            )
        }
    }

    /**
     * Walkie-talkie START: called when the user presses and holds the mic button.
     * Interrupts any ongoing AI speech and keeps recording continuously until released.
     * Preserves conversation context and pending draft across holds.
     */
    fun onHoldStart() {
        refreshEnvironmentStatus()
        if (!_uiState.value.hasApiKey) {
            showError("Groq API key not configured in local.properties")
            return
        }
        if (_uiState.value.assistantState == AssistantState.PROCESSING) {
            return
        }
        // Interrupt Kuttappi speaking if the user starts talking again
        voiceOutput.stop()
        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    assistantState = AssistantState.LISTENING,
                    amplitude = 0f,
                    statusHint = pendingDraft?.let { draft ->
                        val label = draft.title ?: "പുതിയ പരിപാടി"
                        "കേൾക്കുന്നു ($label)"
                    },
                    isMalayalamTtsAvailable = voiceOutput.isMalayalamAvailable
                )
            }

            when (val rec = audioRecorder.recordWhileHeld(onAmplitude = { amp ->
                _uiState.update { it.copy(amplitude = amp) }
            })) {
                is RecordingResult.NoSpeech -> {
                    _uiState.update {
                        it.copy(
                            assistantState = AssistantState.IDLE,
                            amplitude = 0f,
                            statusHint = "സംസാരിക്കാൻ ബട്ടൺ അമർത്തിപ്പിടിക്കുക"
                        )
                    }
                }
                is RecordingResult.Error -> {
                    showError(rec.message)
                }
                is RecordingResult.Success -> {
                    processAudioFile(rec.wavFile)
                }
            }
        }
    }

    /**
     * Walkie-talkie RELEASE: called when the user lifts their finger off the mic button.
     * Stops recording immediately so Kuttappi processes and replies in Malayalam.
     */
    fun onHoldRelease() {
        audioRecorder.stop()
    }

    private suspend fun processAudioFile(wavFile: java.io.File) {
        _uiState.update {
            it.copy(
                assistantState = AssistantState.PROCESSING,
                amplitude = 0f,
                statusHint = null
            )
        }
        try {
            // Force Malayalam transcription (whisper-large-v3 + language=ml) so Malayalam speech
            // is accurately recognized in both English and Malayalam UI modes.
            val transcriptResult = groqClient.transcribeAudio(wavFile, isMalayalam = true)
            val transcript = when (transcriptResult) {
                is AiResult.Failure -> {
                    if (transcriptResult.isConfigError) {
                        showError(transcriptResult.userMessage)
                    } else {
                        speakMalayalam(
                            text = "മനസ്സിലായില്ല, ഒന്നുകൂടി പറയാമോ?",
                            resetContext = false,
                            isErrorReaction = true,
                            displayHint = "മനസ്സിലായില്ല, ഒന്നുകൂടി പറയാമോ?"
                        )
                    }
                    return
                }
                is AiResult.Success -> transcriptResult.data
            }

            val now = Clock.System.now().toLocalDateTime(zone)
            val scheduleSummary = runCatching { actionExecutor.buildScheduleSummary() }.getOrNull()
            val draftSummary = pendingDraft?.toPromptSummary()
            val lower = transcript.lowercase()
            val userConfirmedHint = confirmKeywords.any { lower.contains(it) }

            // Always reply in Malayalam in BOTH English and Malayalam UI modes
            val llmResult = groqClient.understandCommand(
                userText = transcript,
                history = conversationHistory.toList(),
                currentDateTimeIso = now.toString(),
                currentDayOfWeek = now.dayOfWeek.name,
                isMalayalam = true,
                pendingDraftSummary = draftSummary,
                scheduleSummary = scheduleSummary
            )

            when (llmResult) {
                is AiResult.Failure -> {
                    speakMalayalam(
                        text = "മനസ്സിലായില്ല, ഒന്നുകൂടി പറയാമോ?",
                        resetContext = false,
                        isErrorReaction = true,
                        displayHint = "മനസ്സിലായില്ല, ഒന്നുകൂടി പറയാമോ?"
                    )
                }
                is AiResult.Success -> {
                    if (!actionExecutor.isUnclear(llmResult.data)) {
                        conversationHistory.add(ConversationTurn("user", transcript))
                    }
                    val (exec, nextDraft) = actionExecutor.executeWithDraft(
                        action = llmResult.data,
                        currentDraft = pendingDraft,
                        isMalayalam = true,
                        userConfirmedHint = userConfirmedHint
                    )
                    pendingDraft = nextDraft
                    if (!exec.isErrorReaction) {
                        conversationHistory.add(ConversationTurn("assistant", exec.spokenResponse))
                    }
                    val isDoneSuccess = exec.success && !exec.expectsFollowUp && nextDraft == null
                    speakMalayalam(
                        text = exec.spokenResponse,
                        resetContext = exec.resetContext,
                        showSuccessAfter = isDoneSuccess,
                        isErrorReaction = exec.isErrorReaction,
                        displayHint = exec.spokenResponse
                    )
                }
            }
        } finally {
            // Never retain raw recordings
            runCatching { wavFile.delete() }
        }
    }

    /**
     * Speaks the reply in Malayalam in BOTH UI language modes.
     * In walkie-talkie mode, never auto-opens the mic after speaking — keeps context alive
     * until the user confirms saving (SUCCESS + chat ends) or cancels.
     */
    private fun speakMalayalam(
        text: String,
        resetContext: Boolean,
        showSuccessAfter: Boolean = false,
        isErrorReaction: Boolean = false,
        displayHint: String? = null
    ) {
        val initialState = when {
            showSuccessAfter -> AssistantState.SUCCESS
            isErrorReaction -> AssistantState.ERROR
            else -> AssistantState.SPEAKING
        }
        _uiState.update {
            it.copy(
                assistantState = initialState,
                amplitude = 0f,
                statusHint = displayHint,
                isMalayalamTtsAvailable = voiceOutput.isMalayalamAvailable
            )
        }

        // ALWAYS prefer Malayalam voice output regardless of UI language mode
        voiceOutput.setPreferredLanguage(true)
        voiceOutput.speak(
            text = text,
            onStart = {
                if (!showSuccessAfter && !isErrorReaction) {
                    _uiState.update { it.copy(assistantState = AssistantState.SPEAKING) }
                }
            },
            onDone = {
                if (resetContext) {
                    conversationHistory.clear()
                    pendingDraft = null
                }
                if (showSuccessAfter) {
                    viewModelScope.launch {
                        _uiState.update { it.copy(assistantState = AssistantState.SUCCESS) }
                        delay(3000L) // Success reaction lasts 3 seconds
                        if (_uiState.value.assistantState == AssistantState.SUCCESS) {
                            _uiState.update { it.copy(assistantState = AssistantState.IDLE, statusHint = null) }
                        }
                    }
                } else if (isErrorReaction) {
                    _uiState.update { it.copy(assistantState = AssistantState.ERROR) }
                } else {
                    _uiState.update { it.copy(assistantState = AssistantState.IDLE) }
                }
            },
            onError = {
                if (resetContext) {
                    conversationHistory.clear()
                    pendingDraft = null
                }
                if (showSuccessAfter) {
                    viewModelScope.launch {
                        _uiState.update {
                            it.copy(
                                assistantState = AssistantState.SUCCESS,
                                statusHint = displayHint ?: voiceOutput.statusMessage
                            )
                        }
                        delay(3000L) // Success reaction lasts 3 seconds
                        if (_uiState.value.assistantState == AssistantState.SUCCESS) {
                            _uiState.update { it.copy(assistantState = AssistantState.IDLE, statusHint = null) }
                        }
                    }
                } else if (isErrorReaction) {
                    _uiState.update {
                        it.copy(
                            assistantState = AssistantState.ERROR,
                            statusHint = displayHint ?: voiceOutput.statusMessage
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            assistantState = AssistantState.IDLE,
                            statusHint = displayHint ?: voiceOutput.statusMessage ?: "Malayalam voice pack unavailable"
                        )
                    }
                }
            }
        )
    }

    private fun showError(message: String) {
        _uiState.update {
            it.copy(
                assistantState = AssistantState.ERROR,
                amplitude = 0f,
                statusHint = message
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        activeJob?.cancel()
        audioRecorder.stop()
        voiceOutput.stop()
    }
}
