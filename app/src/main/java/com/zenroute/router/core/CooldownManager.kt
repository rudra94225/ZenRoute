package com.zenroute.router.core

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

class CooldownManager(
    private val registry: ProviderRegistry,
    private val keyVault: KeyVault
) {
    private val cooldownUntil = ConcurrentHashMap<String, Long>()
    private val cooldownDuration = ConcurrentHashMap<String, Long>()
    private val remainingReqs = ConcurrentHashMap<String, Int>()
    private val lastLatency = ConcurrentHashMap<String, Long>()
    private val requestCounts = ConcurrentHashMap<String, Int>()
    private val lastErrors = ConcurrentHashMap<String, String>()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var expiryTimerJob: Job? = null

    private val _states = MutableStateFlow<List<ProviderRuntimeState>>(emptyList())
    val states: StateFlow<List<ProviderRuntimeState>> = _states.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        val now = System.currentTimeMillis()
        val syncing = registry.syncingIds.value
        var earliestExpiry = Long.MAX_VALUE

        _states.value = registry.providers.value.map { spec ->
            val until = cooldownUntil[spec.id] ?: 0L
            val activeUntil = if (until > now) {
                if (until < earliestExpiry) earliestExpiry = until
                until
            } else {
                if (until > 0L) cooldownUntil.remove(spec.id)
                0L
            }
            ProviderRuntimeState(
                spec = spec,
                hasKey = registry.hasValidCredentials(spec),
                availableModels = registry.getModelsFor(spec.id),
                isSyncingModels = spec.id in syncing,
                cooldownUntilMs = activeUntil,
                cooldownTotalMs = if (activeUntil > 0L) (cooldownDuration[spec.id] ?: 60_000L) else 0L,
                remainingRequests = remainingReqs[spec.id],
                lastLatencyMs = lastLatency[spec.id],
                totalRequests = requestCounts[spec.id] ?: 0,
                lastError = lastErrors[spec.id]
            )
        }

        scheduleAutoRecoveryRefresh(earliestExpiry, now)
    }

    private fun scheduleAutoRecoveryRefresh(earliestExpiry: Long, now: Long) {
        expiryTimerJob?.cancel()
        if (earliestExpiry == Long.MAX_VALUE) return
        val waitMs = (earliestExpiry - now + 150L).coerceAtLeast(250L)
        expiryTimerJob = scope.launch {
            delay(waitMs)
            refresh()
        }
    }

    fun isCoolingDown(providerId: String): Boolean {
        return (cooldownUntil[providerId] ?: 0L) > System.currentTimeMillis()
    }

    fun recordSuccess(providerId: String, latencyMs: Long, headers: Map<String, List<String>>) {
        lastLatency[providerId] = latencyMs
        requestCounts[providerId] = (requestCounts[providerId] ?: 0) + 1
        lastErrors.remove(providerId)
        cooldownUntil.remove(providerId)

        val remHeader = findHeader(headers, "x-ratelimit-remaining-requests")
            ?: findHeader(headers, "x-ratelimit-remaining")
        remHeader?.toIntOrNull()?.let { remainingReqs[providerId] = it }
        refresh()
    }

    fun recordRateLimitOrFailure(
        providerId: String,
        httpCode: Int,
        headers: Map<String, List<String>>,
        errorSummary: String
    ) {
        val durationMs = parseCooldownMs(httpCode, headers)
        cooldownDuration[providerId] = durationMs
        cooldownUntil[providerId] = System.currentTimeMillis() + durationMs
        lastErrors[providerId] = "HTTP $httpCode: ${errorSummary.take(72)}"
        if (httpCode == 429) {
            remainingReqs[providerId] = 0
        }
        refresh()
    }

    fun clearCooldown(providerId: String) {
        cooldownUntil.remove(providerId)
        lastErrors.remove(providerId)
        refresh()
    }

    private fun parseCooldownMs(httpCode: Int, headers: Map<String, List<String>>): Long {
        val retryAfter = findHeader(headers, "retry-after")
        if (retryAfter != null) {
            retryAfter.toDoubleOrNull()?.let { sec ->
                return (sec * 1000.0).toLong().coerceIn(5_000L, 600_000L)
            }
        }
        val resetReq = findHeader(headers, "x-ratelimit-reset-requests")
            ?: findHeader(headers, "x-ratelimit-reset-tokens")
        if (resetReq != null) {
            parseDurationStringMs(resetReq)?.let { return it.coerceIn(5_000L, 600_000L) }
        }
        return when (httpCode) {
            429 -> 60_000L
            401, 403 -> 300_000L
            else -> 20_000L
        }
    }

    private fun parseDurationStringMs(raw: String): Long? {
        val s = raw.trim().lowercase()
        if (s.endsWith("ms")) return s.removeSuffix("ms").toDoubleOrNull()?.toLong()
        if (s.endsWith("m") && !s.endsWith("ms")) {
            return s.removeSuffix("m").toDoubleOrNull()?.let { (it * 60_000).toLong() }
        }
        if (s.endsWith("s")) {
            val minIdx = s.indexOf('m')
            if (minIdx > 0) {
                val mins = s.substring(0, minIdx).toDoubleOrNull() ?: 0.0
                val secs = s.substring(minIdx + 1, s.length - 1).toDoubleOrNull() ?: 0.0
                return ((mins * 60.0 + secs) * 1000.0).toLong()
            }
            return s.removeSuffix("s").toDoubleOrNull()?.let { (it * 1000.0).toLong() }
        }
        return s.toDoubleOrNull()?.let { (it * 1000.0).toLong() }
    }

    private fun findHeader(headers: Map<String, List<String>>, name: String): String? {
        for ((k, v) in headers) {
            if (k != null && k.equals(name, ignoreCase = true)) {
                return v.firstOrNull()
            }
        }
        return null
    }
}
