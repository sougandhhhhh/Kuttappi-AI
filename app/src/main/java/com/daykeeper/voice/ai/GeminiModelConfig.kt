package com.daykeeper.voice.ai

/**
 * Role inside Kuttappi's Two-Set Gemini AI Architecture.
 * Live and Reasoning fail over independently so one component failing
 * never forces the other to switch.
 */
enum class ModelRole {
    LIVE_CONVERSATION,
    REASONING
}

enum class ModelSet {
    PRIMARY,
    FALLBACK
}

data class GeminiModelSlot(
    val set: ModelSet,
    val role: ModelRole,
    val modelId: String,
    val displayName: String,
    val api: String, // "bidiGenerateContent" or "generateContent"
    val enabled: Boolean = true,
    val supportsAudioInput: Boolean = true,
    val supportsJsonOutput: Boolean = true,
    val maxRetries: Int = 2,
    val timeoutSeconds: Long = 20L
)

data class FailoverEvent(
    val timestampMillis: Long,
    val role: ModelRole,
    val fromModelId: String,
    val toModelId: String?,
    val reason: String
)

/**
 * Single centralized Two-Set Gemini model configuration verified live against this account.
 *
 * PRIMARY SET:
 *   - Live:      gemini-4-live          (bidiGenerateContent)
 *   - Reasoning: gemini-3.5-flash-lite  (generateContent, verified 2.45s)
 *
 * FALLBACK SET:
 *   - Live:      gemini-3.8-live        (bidiGenerateContent)
 *   - Reasoning: gemini-3.1-flash-lite  (generateContent)
 *
 * All four models share the exact same canonical [KuttappiInstructions].
 */
object GeminiModelConfig {
    const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"
    const val LIVE_WS_URL =
        "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent"

    // Primary Model Set
    val primaryLive = GeminiModelSlot(
        set = ModelSet.PRIMARY,
        role = ModelRole.LIVE_CONVERSATION,
        modelId = "gemini-4-live",
        displayName = "Gemini 4 Live (Primary Live)",
        api = "bidiGenerateContent",
        timeoutSeconds = 20L
    )

    val primaryReasoning = GeminiModelSlot(
        set = ModelSet.PRIMARY,
        role = ModelRole.REASONING,
        modelId = "gemini-3.5-flash-lite",
        displayName = "Gemini 3.5 Flash-Lite (Primary Reasoning)",
        api = "generateContent",
        timeoutSeconds = 20L
    )

    // Fallback Model Set
    val fallbackLive = GeminiModelSlot(
        set = ModelSet.FALLBACK,
        role = ModelRole.LIVE_CONVERSATION,
        modelId = "gemini-3.8-live",
        displayName = "Gemini 3.8 Live (Fallback Live)",
        api = "bidiGenerateContent",
        timeoutSeconds = 20L
    )

    val fallbackReasoning = GeminiModelSlot(
        set = ModelSet.FALLBACK,
        role = ModelRole.REASONING,
        modelId = "gemini-3.1-flash-lite",
        displayName = "Gemini 3.1 Flash-Lite (Fallback Reasoning)",
        api = "generateContent",
        timeoutSeconds = 20L
    )

    // Verified emergency multimodal safety net when both reasoning models are unavailable
    val emergencyReasoning = GeminiModelSlot(
        set = ModelSet.FALLBACK,
        role = ModelRole.REASONING,
        modelId = "gemini-3-flash-preview",
        displayName = "Gemini 3 Flash (Emergency Reasoning)",
        api = "generateContent",
        timeoutSeconds = 25L
    )

    val liveModels: List<GeminiModelSlot> = listOf(primaryLive, fallbackLive)
    val reasoningModels: List<GeminiModelSlot> = listOf(primaryReasoning, fallbackReasoning, emergencyReasoning)
}
