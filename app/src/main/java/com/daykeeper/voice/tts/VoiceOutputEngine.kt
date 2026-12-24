package com.daykeeper.voice.tts

/**
 * Dedicated voice output abstraction so alternative Malayalam TTS providers
 * (such as Sarvam AI) can be swapped in without changing assistant logic.
 */
interface VoiceOutputEngine {
    val isMalayalamAvailable: Boolean
    val statusMessage: String?

    fun speak(
        text: String,
        onStart: () -> Unit = {},
        onDone: () -> Unit = {},
        onError: () -> Unit = {}
    )

    fun setPreferredLanguage(isMalayalam: Boolean) {}

    fun stop()
    fun shutdown()
}
