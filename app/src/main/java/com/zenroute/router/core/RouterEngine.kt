package com.zenroute.router.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicInteger

class RouterEngine(
    private val appPrefs: AppPrefs,
    private val keyVault: KeyVault,
    val registry: ProviderRegistry,
    val cooldowns: CooldownManager
) {
    private val totalServed = AtomicInteger(0)
    private val totalFailovers = AtomicInteger(0)

    private val _snapshot = MutableStateFlow(RouterLiveSnapshot())
    val snapshot: StateFlow<RouterLiveSnapshot> = _snapshot.asStateFlow()

    fun setServerRunning(running: Boolean, port: Int, lanEnabled: Boolean) {
        _snapshot.value = _snapshot.value.copy(
            isRunning = running,
            port = port,
            lanEnabled = lanEnabled,
            activeProviderName = if (running) _snapshot.value.activeProviderName.ifBlank { "Ready" } else "Offline",
            recentLog = if (running) {
                val host = if (lanEnabled) "0.0.0.0:$port" else "127.0.0.1:$port"
                "Listening on http://$host/v1"
            } else {
                "Router stopped"
            }
        )
    }

    suspend fun routeChat(
        requestedModel: String,
        messages: List<ChatMessage>,
        temperature: Double? = null,
        maxTokens: Int? = null,
        onStreamDelta: ((String) -> Unit)? = null
    ): RouteResult = withContext(Dispatchers.IO) {
        val settings = appPrefs.settings.value
        val modelProfile = requestedModel.ifBlank { settings.defaultVirtualModel }
        val candidates = registry.orderedCandidates(modelProfile, settings.strictPrivacyMode)

        if (candidates.isEmpty()) {
            val reason = if (settings.strictPrivacyMode) {
                "No privacy-safe providers have API keys configured. Add Groq, Cerebras, or SambaNova—or turn off Strict Privacy."
            } else {
                "No API keys added yet. Open the Providers tab and paste at least one free API key."
            }
            throw IllegalStateException(reason)
        }

        // Healthy candidates first, cooling-down candidates as last resort
        val healthy = candidates.filterNot { cooldowns.isCoolingDown(it.id) }
        val ordered = if (healthy.isNotEmpty()) healthy else candidates

        var failovers = 0
        var lastError: Exception? = null

        for (spec in ordered) {
            val apiKey = keyVault.getApiKey(spec.id) ?: continue
            val concreteModel = registry.selectModelFor(spec, modelProfile)
            var streamedAnyToken = false

            try {
                val response = UpstreamClient.executeChat(
                    spec = spec,
                    apiKey = apiKey,
                    model = concreteModel,
                    messages = messages,
                    temperature = temperature,
                    maxTokens = maxTokens,
                    onStreamDelta = if (onStreamDelta != null) { delta ->
                        streamedAnyToken = true
                        onStreamDelta(delta)
                    } else null
                )

                cooldowns.recordSuccess(spec.id, response.latencyMs, response.headers)
                val served = totalServed.incrementAndGet()
                val fCount = totalFailovers.addAndGet(failovers)

                _snapshot.value = _snapshot.value.copy(
                    activeProviderName = spec.name,
                    lastLatencyMs = response.latencyMs,
                    totalRequestsServed = served,
                    totalFailovers = fCount,
                    recentLog = "${spec.name} • ${response.latencyMs}ms" +
                        if (failovers > 0) " (failover x$failovers)" else ""
                )

                return@withContext RouteResult(
                    content = response.text,
                    providerId = spec.id,
                    providerName = spec.name,
                    modelUsed = concreteModel,
                    latencyMs = response.latencyMs,
                    failoverCount = failovers
                )
            } catch (httpEx: UpstreamHttpException) {
                cooldowns.recordRateLimitOrFailure(spec.id, httpEx.code, httpEx.headers, httpEx.message)
                lastError = httpEx
                failovers++
                _snapshot.value = _snapshot.value.copy(
                    recentLog = "${spec.name} HTTP ${httpEx.code} → switching provider..."
                )
                if (streamedAnyToken) throw httpEx
            } catch (ex: Exception) {
                cooldowns.recordRateLimitOrFailure(spec.id, 503, emptyMap(), ex.message ?: "Network error")
                lastError = ex
                failovers++
                if (streamedAnyToken) throw ex
            }
        }

        throw IllegalStateException(
            "All configured providers failed or hit rate limits. Last error: ${lastError?.message ?: "Unknown"}"
        )
    }
}
