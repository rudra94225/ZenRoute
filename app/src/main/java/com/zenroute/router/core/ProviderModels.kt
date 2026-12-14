package com.zenroute.router.core

enum class ProviderProtocol {
    OPENAI_COMPATIBLE,
    GEMINI_NATIVE,
    CLOUDFLARE_WORKERS
}

enum class FavoriteToggleResult {
    ADDED,
    REMOVED,
    LIMIT_REACHED
}

data class FavoriteModel(
    val providerId: String,
    val modelId: String
)

data class ProviderSpec(
    val id: String,
    val name: String,
    val tagline: String,
    val baseUrl: String,
    val modelsUrl: String? = null,
    val protocol: ProviderProtocol,
    val requiresAccountId: Boolean = false,
    val filterFreeOnly: Boolean = false,
    val fallbackModels: List<String>,
    val strictPrivacySafe: Boolean,
    val freeTierNote: String,
    val consoleUrl: String,
    val accentHex: Long,
    val isCustom: Boolean = false
)

data class ProviderRuntimeState(
    val spec: ProviderSpec,
    val hasKey: Boolean,
    val availableModels: List<String> = emptyList(),
    val isSyncingModels: Boolean = false,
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

data class ChatAttachmentPayload(
    val filename: String,
    val mimeType: String,
    val base64Data: String,
    val isImage: Boolean
)

data class ChatMessage(
    val role: String,
    val content: String,
    val imageBase64: String? = null,
    val imageMimeType: String? = null,
    val binaryAttachment: ChatAttachmentPayload? = null
)

data class RouteResult(
    val content: String,
    val thinking: String = "",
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
    val activeModelName: String = "",
    val lastLatencyMs: Long = 0L,
    val totalRequestsServed: Int = 0,
    val totalFailovers: Int = 0,
    val recentLog: String = "Ready to route"
)
