package com.zenroute.router.core

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.coroutineContext

private data class RouteCandidate(
    val spec: ProviderSpec,
    val modelId: String
)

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

    fun setServerRunning(running: Boolean, port: Int, lanEnabled: Boolean, statusOverride: String? = null) {
        _snapshot.value = _snapshot.value.copy(
            isRunning = running,
            port = port,
            lanEnabled = lanEnabled,
            activeProviderName = if (running) _snapshot.value.activeProviderName.ifBlank { "Ready" } else "Offline",
            recentLog = statusOverride ?: if (running) {
                val host = if (lanEnabled) "0.0.0.0:$port" else "127.0.0.1:$port"
                "Listening on http://$host/v1"
            } else {
                "Router stopped"
            }
        )
    }

    suspend fun routeChat(
        requestedModel: String = "",
        preferredProviderId: String? = null,
        messages: List<ChatMessage>,
        temperature: Double? = null,
        maxTokens: Int? = null,
        onStreamDelta: ((String) -> Unit)? = null,
        onThinkingDelta: ((String) -> Unit)? = null,
        onConnectionOpen: ((HttpURLConnection?) -> Unit)? = null
    ): RouteResult = withContext(Dispatchers.IO) {
        val settings = appPrefs.settings.value
        val connected = registry.connectedProviders(settings.strictPrivacyMode)

        if (connected.isEmpty()) {
            val reason = if (settings.strictPrivacyMode) {
                "No privacy-safe providers have API keys configured. Add Groq, Cerebras, NVIDIA NIM, Cloudflare, or SambaNova—or turn off Strict Privacy."
            } else {
                "No API keys added yet. Open the Keys tab and paste at least one free API key."
            }
            throw IllegalStateException(reason)
        }

        val queue = buildCandidateQueue(
            connected = connected,
            settings = settings,
            requestedModel = requestedModel.trim(),
            preferredProviderId = preferredProviderId?.trim()?.takeIf { it.isNotEmpty() }
        )

        if (queue.isEmpty()) {
            throw IllegalStateException(
                "All models on your connected providers are blocked. Open a provider's Model Picker to unblock at least one model."
            )
        }

        var failovers = 0
        var lastError: Exception? = null

        for (candidate in queue) {
            coroutineContext.ensureActive()
            val spec = candidate.spec
            val apiKey = keyVault.getApiKey(spec.id) ?: continue
            val accountId = appPrefs.getAccountId(spec.id)
            var modelToTry = candidate.modelId
            var streamedAnyToken = false

            var retriedAfterSync = false
            while (true) {
                coroutineContext.ensureActive()
                try {
                    val response = UpstreamClient.executeChat(
                        spec = spec,
                        apiKey = apiKey,
                        accountId = accountId,
                        model = modelToTry,
                        messages = messages,
                        temperature = temperature,
                        maxTokens = maxTokens,
                        onStreamDelta = if (onStreamDelta != null) { delta ->
                            streamedAnyToken = true
                            onStreamDelta(delta)
                        } else null,
                        onThinkingDelta = onThinkingDelta,
                        onConnectionOpen = onConnectionOpen
                    )

                    cooldowns.recordSuccess(spec.id, response.latencyMs, response.headers)
                    val served = totalServed.incrementAndGet()
                    val fCount = totalFailovers.addAndGet(failovers)

                    _snapshot.value = _snapshot.value.copy(
                        activeProviderName = spec.name,
                        activeModelName = modelToTry,
                        lastLatencyMs = response.latencyMs,
                        totalRequestsServed = served,
                        totalFailovers = fCount,
                        recentLog = "${spec.name} • $modelToTry • ${response.latencyMs}ms" +
                            if (failovers > 0) " (failover x$failovers)" else ""
                    )

                    return@withContext RouteResult(
                        content = response.text,
                        thinking = response.thinking,
                        providerId = spec.id,
                        providerName = spec.name,
                        modelUsed = modelToTry,
                        latencyMs = response.latencyMs,
                        failoverCount = failovers
                    )
                } catch (ce: CancellationException) {
                    throw ce
                } catch (httpEx: UpstreamHttpException) {
                    coroutineContext.ensureActive()
                    if (httpEx.code == 404 && !retriedAfterSync && !streamedAnyToken) {
                        retriedAfterSync = true
                        val syncRes = registry.syncModelsForProvider(spec.id)
                        cooldowns.refresh()
                        val liveModels = syncRes.getOrNull().orEmpty()
                        val replacement = liveModels.firstOrNull {
                            it != modelToTry && !appPrefs.isModelBlocked(spec.id, it)
                        }
                        if (!replacement.isNullOrBlank()) {
                            modelToTry = replacement
                            _snapshot.value = _snapshot.value.copy(
                                recentLog = "${spec.name} synced live model → $replacement"
                            )
                            continue
                        }
                    }

                    // Do not punish a healthy provider with a cooldown on client-side payload errors (400/413/422)
                    val isClientPayloadError = httpEx.code in listOf(400, 413, 422)
                    if (!isClientPayloadError) {
                        cooldowns.recordRateLimitOrFailure(spec.id, httpEx.code, httpEx.headers, httpEx.message)
                    }
                    lastError = httpEx
                    failovers++
                    _snapshot.value = _snapshot.value.copy(
                        recentLog = "${spec.name} HTTP ${httpEx.code} → switching..."
                    )
                    if (streamedAnyToken) throw httpEx
                    break
                } catch (ex: Exception) {
                    coroutineContext.ensureActive()
                    cooldowns.recordRateLimitOrFailure(spec.id, 503, emptyMap(), ex.message ?: "Network error")
                    lastError = ex
                    failovers++
                    if (streamedAnyToken) throw ex
                    break
                }
            }
        }

        val cleanReason = UpstreamClient.formatReadableError(lastError?.message)
        throw IllegalStateException(cleanReason)
    }

    private fun firstUnblockedModel(spec: ProviderSpec): String? {
        val models = registry.getModelsFor(spec.id)
        return models.firstOrNull { !appPrefs.isModelBlocked(spec.id, it) }
            ?: spec.fallbackModels.firstOrNull { !appPrefs.isModelBlocked(spec.id, it) }
    }

    private fun buildCandidateQueue(
        connected: List<ProviderSpec>,
        settings: RouterSettings,
        requestedModel: String,
        preferredProviderId: String?
    ): List<RouteCandidate> {
        val byId = connected.associateBy { it.id }
        val result = ArrayList<RouteCandidate>()
        val seen = HashSet<String>()

        fun addCandidate(spec: ProviderSpec?, modelId: String?) {
            if (spec == null) return
            val requestedAllowed = modelId?.takeIf { it.isNotBlank() && !appPrefs.isModelBlocked(spec.id, it) }
            val resolvedModel = requestedAllowed ?: firstUnblockedModel(spec) ?: return
            if (appPrefs.isModelBlocked(spec.id, resolvedModel)) return
            val key = "${spec.id}::$resolvedModel"
            if (seen.add(key)) {
                result.add(RouteCandidate(spec, resolvedModel))
            }
        }

        val slashIdx = requestedModel.indexOf('/')
        if (preferredProviderId == null && slashIdx > 0) {
            val prefix = requestedModel.substring(0, slashIdx)
            val rest = requestedModel.substring(slashIdx + 1)
            val matchedProvider = byId[prefix]
            if (matchedProvider != null && rest.isNotBlank()) {
                addCandidate(matchedProvider, rest)
            }
        }

        if (preferredProviderId != null) {
            addCandidate(byId[preferredProviderId], requestedModel)
        } else if (requestedModel.isNotBlank() && requestedModel != "auto" && result.isEmpty()) {
            val selSpec = byId[settings.selectedProviderId]
            if (selSpec != null && requestedModel in registry.getModelsFor(selSpec.id)) {
                addCandidate(selSpec, requestedModel)
            } else {
                val owner = connected.firstOrNull { requestedModel in registry.getModelsFor(it.id) }
                if (owner != null) {
                    addCandidate(owner, requestedModel)
                } else {
                    addCandidate(selSpec ?: connected.first(), settings.selectedModelId)
                }
            }
        }

        if (result.isEmpty()) {
            val activeSpec = byId[settings.selectedProviderId] ?: connected.first()
            val activeModel = if (activeSpec.id == settings.selectedProviderId) settings.selectedModelId else ""
            addCandidate(activeSpec, activeModel)
        }

        if (!settings.autoFailoverEnabled) {
            return result
        }

        val favHealthy = settings.favorites.filter {
            byId.containsKey(it.providerId) &&
                !appPrefs.isModelBlocked(it.providerId, it.modelId) &&
                !cooldowns.isCoolingDown(it.providerId)
        }
        val favCooling = settings.favorites.filter {
            byId.containsKey(it.providerId) &&
                !appPrefs.isModelBlocked(it.providerId, it.modelId) &&
                cooldowns.isCoolingDown(it.providerId)
        }
        (favHealthy + favCooling).forEach { fav ->
            addCandidate(byId[fav.providerId], fav.modelId)
        }

        val restHealthy = connected.filterNot { cooldowns.isCoolingDown(it.id) }
        val restCooling = connected.filter { cooldowns.isCoolingDown(it.id) }
        (restHealthy + restCooling).forEach { spec ->
            val allowed = firstUnblockedModel(spec)
            if (allowed != null) addCandidate(spec, allowed)
        }

        return result
    }
}
