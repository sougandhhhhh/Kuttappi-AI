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
import com.daykeeper.voice.audio.AudioRecorder
import com.daykeeper.voice.audio.RecordingResult
import com.daykeeper.voice.tts.VoiceOutputEngine
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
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
    private var activeJob: Job? = null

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
                    statusHint = null,
                    isMalayalamTtsAvailable = voiceOutput.isMalayalamAvailable
                )
            }

            when (val rec = audioRecorder.recordUtterance(onAmplitude = { amp ->
                _uiState.update { it.copy(amplitude = amp) }
            })) {
                is RecordingResult.NoSpeech -> {
                    _uiState.update {
                        it.copy(assistantState = AssistantState.IDLE, amplitude = 0f, statusHint = null)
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
        _uiState.update { it.copy(assistantState = AssistantState.PROCESSING, amplitude = 0f) }
        try {
            val transcriptResult = groqClient.transcribeAudio(wavFile)
            val transcript = when (transcriptResult) {
                is AiResult.Failure -> {
                    speakResponse(transcriptResult.userMessageMl, expectsFollowUp = false, resetContext = false)
                    if (transcriptResult.isConfigError) showError(transcriptResult.userMessageMl)
                    return
                }
                is AiResult.Success -> transcriptResult.data
            }

            val now = Clock.System.now().toLocalDateTime(zone)
            val scheduleSummary = runCatching { actionExecutor.buildScheduleSummary() }.getOrNull()

            val llmResult = groqClient.understandCommand(
                userText = transcript,
                history = conversationHistory.toList(),
                currentDateTimeIso = now.toString(),
                currentDayOfWeek = now.dayOfWeek.name,
                scheduleSummary = scheduleSummary
            )

            when (llmResult) {
                is AiResult.Failure -> {
                    speakResponse(llmResult.userMessageMl, expectsFollowUp = false, resetContext = false)
                }
                is AiResult.Success -> {
                    conversationHistory.add(ConversationTurn("user", transcript))
                    val exec = actionExecutor.execute(llmResult.data)
                    conversationHistory.add(ConversationTurn("assistant", exec.spokenResponseMl))
                    if (exec.success && !exec.expectsFollowUp) {
                        _uiState.update { it.copy(assistantState = AssistantState.SUCCESS) }
                    }
                    speakResponse(
                        text = exec.spokenResponseMl,
                        expectsFollowUp = exec.expectsFollowUp,
                        resetContext = exec.resetContext,
                        showSuccessAfter = exec.success && !exec.expectsFollowUp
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
        showSuccessAfter: Boolean = false
    ) {
        _uiState.update {
            it.copy(
                assistantState = if (showSuccessAfter) AssistantState.SUCCESS else AssistantState.SPEAKING,
                amplitude = 0f,
                statusHint = null,
                isMalayalamTtsAvailable = voiceOutput.isMalayalamAvailable
            )
        }

        voiceOutput.speak(
            text = text,
            onStart = {
                if (!showSuccessAfter) {
                    _uiState.update { it.copy(assistantState = AssistantState.SPEAKING) }
                }
            },
            onDone = {
                if (resetContext) conversationHistory.clear()
                when {
                    expectsFollowUp -> {
                        _uiState.update { it.copy(assistantState = AssistantState.WAITING_FOR_RESPONSE) }
                        startListeningTurn()
                    }
                    showSuccessAfter -> {
                        viewModelScope.launch {
                            _uiState.update { it.copy(assistantState = AssistantState.SUCCESS) }
                            kotlinx.coroutines.delay(2200)
                            if (_uiState.value.assistantState == AssistantState.SUCCESS) {
                                _uiState.update { it.copy(assistantState = AssistantState.IDLE) }
                            }
                        }
                    }
                    else -> {
                        _uiState.update { it.copy(assistantState = AssistantState.IDLE) }
                    }
                }
            },
            onError = {
                if (resetContext) conversationHistory.clear()
                _uiState.update {
                    it.copy(
                        assistantState = AssistantState.ERROR,
                        statusHint = voiceOutput.statusMessage ?: "Voice output unavailable"
                    )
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
