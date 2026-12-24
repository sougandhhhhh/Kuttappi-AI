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

    fun onMicPressed() {
        refreshEnvironmentStatus()
        when (_uiState.value.assistantState) {
            AssistantState.LISTENING -> {
                audioRecorder.stop()
            }
            AssistantState.SPEAKING -> {
                // Allow user to interrupt Kuttappi while speaking
                voiceOutput.stop()
                startListeningTurn()
            }
            AssistantState.PROCESSING -> Unit
            else -> {
                if (!_uiState.value.hasApiKey) {
                    showError("Groq API key not configured in local.properties")
                    return
                }
                startListeningTurn()
            }
        }
    }

    fun onStopPressed() {
        activeJob?.cancel()
        audioRecorder.stop()
        voiceOutput.stop()
        conversationHistory.clear()
        pendingDraft = null
        _uiState.update {
            it.copy(
                assistantState = AssistantState.IDLE,
                amplitude = 0f,
                statusHint = null
            )
        }
    }

    private fun startListeningTurn() {
        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    assistantState = AssistantState.LISTENING,
                    amplitude = 0f,
                    statusHint = pendingDraft?.let { draft ->
                        val label = draft.title ?: if (_uiState.value.language == "ml") "പുതിയ പരിപാടി" else "New event"
                        if (_uiState.value.language == "ml") "കേൾക്കുന്നു ($label)" else "Listening ($label)"
                    },
                    isMalayalamTtsAvailable = voiceOutput.isMalayalamAvailable
                )
            }

            when (val rec = audioRecorder.recordUtterance(onAmplitude = { amp ->
                _uiState.update { it.copy(amplitude = amp) }
            })) {
                is RecordingResult.NoSpeech -> {
                    val isMl = _uiState.value.language == "ml"
                    _uiState.update {
                        it.copy(
                            assistantState = AssistantState.IDLE,
                            amplitude = 0f,
                            statusHint = if (isMl) "ശബ്ദം കേട്ടില്ല, മൈക്ക് അമർത്തി വീണ്ടും പറയൂ." else "No speech heard. Tap mic and try again."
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

    private suspend fun processAudioFile(wavFile: java.io.File) {
        val isMl = _uiState.value.language == "ml"
        _uiState.update { it.copy(assistantState = AssistantState.PROCESSING, amplitude = 0f, statusHint = null) }
        try {
            val transcriptResult = groqClient.transcribeAudio(wavFile, isMalayalam = isMl)
            val transcript = when (transcriptResult) {
                is AiResult.Failure -> {
                    if (transcriptResult.isConfigError) {
                        showError(transcriptResult.userMessage)
                    } else {
                        speakResponse(
                            text = transcriptResult.userMessage,
                            expectsFollowUp = false,
                            resetContext = false,
                            displayHint = transcriptResult.userMessage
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
            // Reply & speak in Malayalam whenever the user actually speaks Malayalam, even if UI is English
            val replyInMalayalam = isMl || transcript.any { it in '\u0D00'..'\u0D7F' }

            val llmResult = groqClient.understandCommand(
                userText = transcript,
                history = conversationHistory.toList(),
                currentDateTimeIso = now.toString(),
                currentDayOfWeek = now.dayOfWeek.name,
                isMalayalam = replyInMalayalam,
                pendingDraftSummary = draftSummary,
                scheduleSummary = scheduleSummary
            )

            when (llmResult) {
                is AiResult.Failure -> {
                    speakResponse(
                        text = llmResult.userMessage,
                        expectsFollowUp = false,
                        resetContext = false,
                        displayHint = llmResult.userMessage
                    )
                }
                is AiResult.Success -> {
                    conversationHistory.add(ConversationTurn("user", transcript))
                    val (exec, nextDraft) = actionExecutor.executeWithDraft(
                        action = llmResult.data,
                        currentDraft = pendingDraft,
                        isMalayalam = replyInMalayalam,
                        userConfirmedHint = userConfirmedHint
                    )
                    pendingDraft = nextDraft
                    conversationHistory.add(ConversationTurn("assistant", exec.spokenResponse))
                    val isDoneSuccess = exec.success && !exec.expectsFollowUp && nextDraft == null
                    speakResponse(
                        text = exec.spokenResponse,
                        expectsFollowUp = exec.expectsFollowUp,
                        resetContext = exec.resetContext,
                        showSuccessAfter = isDoneSuccess,
                        displayHint = exec.spokenResponse
                    )
                }
            }
        } finally {
            // Never retain raw recordings
            runCatching { wavFile.delete() }
        }
    }

    private fun speakResponse(
        text: String,
        expectsFollowUp: Boolean,
        resetContext: Boolean,
        showSuccessAfter: Boolean = false,
        displayHint: String? = null
    ) {
        _uiState.update {
            it.copy(
                assistantState = if (showSuccessAfter) AssistantState.SUCCESS else AssistantState.SPEAKING,
                amplitude = 0f,
                statusHint = displayHint,
                isMalayalamTtsAvailable = voiceOutput.isMalayalamAvailable
            )
        }

        val speakMl = _uiState.value.language == "ml" || text.any { it in '\u0D00'..'\u0D7F' }
        voiceOutput.setPreferredLanguage(speakMl)
        voiceOutput.speak(
            text = text,
            onStart = {
                if (!showSuccessAfter) {
                    _uiState.update { it.copy(assistantState = AssistantState.SPEAKING) }
                }
            },
            onDone = {
                if (resetContext) {
                    conversationHistory.clear()
                    pendingDraft = null
                }
                when {
                    expectsFollowUp -> {
                        _uiState.update { it.copy(assistantState = AssistantState.WAITING_FOR_RESPONSE) }
                        startListeningTurn()
                    }
                    showSuccessAfter -> {
                        viewModelScope.launch {
                            _uiState.update { it.copy(assistantState = AssistantState.SUCCESS) }
                            delay(2200)
                            if (_uiState.value.assistantState == AssistantState.SUCCESS) {
                                _uiState.update { it.copy(assistantState = AssistantState.IDLE, statusHint = null) }
                            }
                        }
                    }
                    else -> {
                        _uiState.update { it.copy(assistantState = AssistantState.IDLE) }
                    }
                }
            },
            onError = {
                // Keep the conversation going even if TTS fails on a device
                if (resetContext) {
                    conversationHistory.clear()
                    pendingDraft = null
                }
                if (expectsFollowUp) {
                    _uiState.update {
                        it.copy(
                            assistantState = AssistantState.WAITING_FOR_RESPONSE,
                            statusHint = displayHint ?: voiceOutput.statusMessage
                        )
                    }
                    startListeningTurn()
                } else {
                    _uiState.update {
                        it.copy(
                            assistantState = if (showSuccessAfter) AssistantState.SUCCESS else AssistantState.IDLE,
                            statusHint = displayHint ?: voiceOutput.statusMessage ?: "Voice output unavailable"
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
