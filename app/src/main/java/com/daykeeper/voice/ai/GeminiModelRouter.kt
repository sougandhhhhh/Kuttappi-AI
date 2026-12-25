package com.daykeeper.voice.ai

import android.util.Log
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Independent failover & health router for Kuttappi's Two-Set Gemini architecture.
 * Tracks health, backoff windows, and failover history separately for LIVE and REASONING.
 * Never stores or logs API credentials.
 */
@Singleton
class GeminiModelRouter @Inject constructor() {

    private val tag = "GeminiRouter"
    private val cooldownUntilMillis = ConcurrentHashMap<String, Long>()
    private val consecutiveFailures = ConcurrentHashMap<String, Int>()
    private val history = CopyOnWriteArrayList<FailoverEvent>()

    @Volatile
    var activeLiveModelId: String = GeminiModelConfig.primaryLive.modelId
        private set

    @Volatile
    var activeReasoningModelId: String = GeminiModelConfig.primaryReasoning.modelId
        private set

    fun getFailoverHistory(): List<FailoverEvent> = history.toList()

    /**
     * Ordered candidate Live models. Healthy models are tried first, always preferring Primary
     * once its backoff cooldown expires.
     */
    fun liveCandidates(nowMillis: Long = System.currentTimeMillis()): List<GeminiModelSlot> =
        orderByHealth(GeminiModelConfig.liveModels, nowMillis)

    /**
     * Ordered candidate Reasoning models: Primary (gemini-3.5-flash-lite) ->
     * Fallback (gemini-3.1-flash-lite) -> Emergency (gemini-3-flash-preview).
     */
    fun reasoningCandidates(nowMillis: Long = System.currentTimeMillis()): List<GeminiModelSlot> =
        orderByHealth(GeminiModelConfig.reasoningModels, nowMillis)

    private fun orderByHealth(slots: List<GeminiModelSlot>, nowMillis: Long): List<GeminiModelSlot> {
        val enabled = slots.filter { it.enabled }
        val healthy = enabled.filter { (cooldownUntilMillis[it.modelId] ?: 0L) <= nowMillis }
        val cooling = enabled.filter { (cooldownUntilMillis[it.modelId] ?: 0L) > nowMillis }
        return healthy + cooling
    }

    fun markSuccess(slot: GeminiModelSlot) {
        consecutiveFailures.remove(slot.modelId)
        cooldownUntilMillis.remove(slot.modelId)
        when (slot.role) {
            ModelRole.LIVE_CONVERSATION -> activeLiveModelId = slot.modelId
            ModelRole.REASONING -> activeReasoningModelId = slot.modelId
        }
    }

    fun markRecoverableFailure(
        slot: GeminiModelSlot,
        nextModelId: String?,
        reason: String,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        val count = (consecutiveFailures[slot.modelId] ?: 0) + 1
        consecutiveFailures[slot.modelId] = count
        // Exponential backoff capped at 2 minutes (15s, 30s, 60s, 120s)
        val backoffMs = (15_000L shl (count - 1).coerceAtMost(3)).coerceAtMost(120_000L)
        cooldownUntilMillis[slot.modelId] = nowMillis + backoffMs

        val event = FailoverEvent(
            timestampMillis = nowMillis,
            role = slot.role,
            fromModelId = slot.modelId,
            toModelId = nextModelId,
            reason = reason
        )
        history.add(event)
        if (history.size > 40) {
            history.removeAt(0)
        }
        Log.w(
            tag,
            "Failover [${slot.role}]: ${slot.modelId} -> ${nextModelId ?: "none"} ($reason, cooldown=${backoffMs / 1000}s)"
        )
    }
}
