package com.daykeeper.voice.ai

/**
 * Single centralized Gemini model configuration for Kuttappi AI.
 *
 * Verified live against the Gemini v1beta models API for this project:
 * - Priority 1 (Primary):           gemini-3-flash-preview        (native audio + JSON, ~3.7s)
 * - Priority 2 (Secondary):         gemini-3.1-flash-lite-preview (native audio + JSON, ~2.1s)
 * - Priority 3 (Emergency Fallback): gemini-3.5-flash             (native audio + JSON)
 *
 * Note: All three models receive the exact same canonical instructions from [KuttappiInstructions].
 *
 * Verified Live bidiGenerateContent model IDs available on this account (for future streaming):
 * - gemini-4-live
 * - gemini-3.8-live
 * - gemini-3.1-flash-live-preview
 */
data class GeminiModelSlot(
    val priority: Int,
    val modelId: String,
    val displayName: String,
    val enabled: Boolean = true,
    val supportsAudioInput: Boolean = true,
    val supportsJsonOutput: Boolean = true,
    val timeoutSeconds: Long = 25L
)

object GeminiModelConfig {
    const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"

    val priorityModels: List<GeminiModelSlot> = listOf(
        GeminiModelSlot(
            priority = 1,
            modelId = "gemini-3-flash-preview",
            displayName = "Gemini 3 Flash (Primary)",
            enabled = true,
            supportsAudioInput = true,
            supportsJsonOutput = true,
            timeoutSeconds = 20L
        ),
        GeminiModelSlot(
            priority = 2,
            modelId = "gemini-3.1-flash-lite-preview",
            displayName = "Gemini 3.1 Flash Lite (Secondary)",
            enabled = true,
            supportsAudioInput = true,
            supportsJsonOutput = true,
            timeoutSeconds = 20L
        ),
        GeminiModelSlot(
            priority = 3,
            modelId = "gemini-3.5-flash",
            displayName = "Gemini 3.5 Flash (Emergency Fallback)",
            enabled = true,
            supportsAudioInput = true,
            supportsJsonOutput = true,
            timeoutSeconds = 30L
        )
    )

    // Documented Live WebSocket (bidiGenerateContent) model identifiers verified on this account
    val liveStreamingModels: List<String> = listOf(
        "gemini-4-live",
        "gemini-3.8-live",
        "gemini-3.1-flash-live-preview"
    )
}
