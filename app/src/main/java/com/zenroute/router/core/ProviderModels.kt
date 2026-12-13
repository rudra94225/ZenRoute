package com.zenroute.router.core

enum class ProviderProtocol {
    OPENAI_COMPATIBLE,
    GEMINI_NATIVE
}

data class ProviderSpec(
    val id: String,
    val name: String,
    val tagline: String,
    val baseUrl: String,
    val protocol: ProviderProtocol,
    val fastModel: String,
    val smartModel: String,
    val codeModel: String,
    val strictPrivacySafe: Boolean,
    val freeTierNote: String,
    val consoleUrl: String,
    val accentHex: Long,
    val isCustom: Boolean = false
)

data class ProviderRuntimeState(
    val spec: ProviderSpec,
    val hasKey: Boolean,
    val cooldownUntilMs: Long = 0L,
    val cooldownTotalMs: Long = 0L,
    val remainingRequests: Int? = null,
    val lastLatencyMs: Long? = null,
    val totalRequests: Int = 0,
    val lastError: String? = null
) {
    fun isCoolingDown(nowMs: Long = System.currentTimeMillis()): Boolean = cooldownUntilMs > nowMs

    fun cooldownRemainingSec(nowMs: Long = System.currentTimeMillis()): Int {
        val diff = cooldownUntilMs - nowMs
        return if (diff <= 0L) 0 else ((diff + 999L) / 1000L).toInt()
    }

    fun cooldownProgress(nowMs: Long = System.currentTimeMillis()): Float {
        if (cooldownUntilMs <= nowMs || cooldownTotalMs <= 0L) return 0f
        return ((cooldownUntilMs - nowMs).toFloat() / cooldownTotalMs.toFloat()).coerceIn(0f, 1f)
    }
}

data class ChatMessage(
    val role: String,
    val content: String
)

data class RouteResult(
    val content: String,
    val providerId: String,
    val providerName: String,
    val modelUsed: String,
    val latencyMs: Long,
    val failoverCount: Int
)

data class RouterLiveSnapshot(
    val isRunning: Boolean = false,
    val port: Int = 8080,
    val lanEnabled: Boolean = false,
    val activeProviderName: String = "Standby",
    val lastLatencyMs: Long = 0L,
    val totalRequestsServed: Int = 0,
    val totalFailovers: Int = 0,
    val recentLog: String = "Ready to route"
)
