package com.zenroute.router.core

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.net.HttpURLConnection
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

data class ActiveChatTask(
    val sessionId: String,
    val providerId: String,
    val providerName: String,
    val modelId: String,
    val replyMessageId: Long,
    val status: String,
    val startedAtMs: Long
) {
    val modelKey: String get() = "$providerId::$modelId"
}

/**
 * Application-scoped concurrent chat runner.
 * Keeps AI generations running smoothly in the background when you tap New Chat,
 * switch chats, or switch tabs—and tracks which models are currently busy so other
 * chats automatically use idle models without blocking your workflow.
 */
class ChatTaskManager(
    private val appPrefs: AppPrefs,
    private val routerEngine: RouterEngine,
    private val historyStore: ChatHistoryStore
) {
    private val taskScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = ConcurrentHashMap<String, Job>()
    private val connections = ConcurrentHashMap<String, AtomicReference<HttpURLConnection?>>()

    private val _activeTasks = MutableStateFlow<Map<String, ActiveChatTask>>(emptyMap())
    val activeTasks: StateFlow<Map<String, ActiveChatTask>> = _activeTasks.asStateFlow()

    fun isSessionRunning(sessionId: String): Boolean = _activeTasks.value.containsKey(sessionId)

    fun busyModelKeys(excludingSessionId: String? = null): Set<String> {
        return _activeTasks.value.values
            .filter { excludingSessionId == null || it.sessionId != excludingSessionId }
            .map { it.modelKey }
            .toSet()
    }

    fun getBusyTaskForModel(
        providerId: String,
        modelId: String,
        excludingSessionId: String? = null
    ): ActiveChatTask? {
        val target = "$providerId::$modelId"
        return _activeTasks.value.values.firstOrNull {
            it.modelKey == target && (excludingSessionId == null || it.sessionId != excludingSessionId)
        }
    }

    /**
     * Picks the best available idle (providerId, modelId) not currently busy in another chat.
     * Prefers starred Favorites first, then healthy connected providers.
     */
    fun findIdleProviderAndModel(excludingSessionId: String? = null): Pair<String, String>? {
        val settings = appPrefs.settings.value
        val busyKeys = busyModelKeys(excludingSessionId)
        val connected = routerEngine.registry.connectedProviders(settings.strictPrivacyMode)
        if (connected.isEmpty()) return null
        val connectedIds = connected.map { it.id }.toSet()

        // 1. Try idle Favorite models first
        for (fav in settings.favorites) {
            if (fav.providerId in connectedIds &&
                !appPrefs.isModelBlocked(fav.providerId, fav.modelId) &&
                "${fav.providerId}::${fav.modelId}" !in busyKeys
            ) {
                return fav.providerId to fav.modelId
            }
        }

        // 2. Try idle providers (prefer a provider with NO busy models right now)
        val busyProviders = _activeTasks.value.values
            .filter { excludingSessionId == null || it.sessionId != excludingSessionId }
            .map { it.providerId }
            .toSet()

        val orderedProviders = connected.sortedBy { if (it.id in busyProviders) 1 else 0 }
        for (spec in orderedProviders) {
            val models = routerEngine.registry.getModelsFor(spec.id)
                .filterNot { appPrefs.isModelBlocked(spec.id, it) }
            val idleModel = models.firstOrNull { "${spec.id}::$it" !in busyKeys }
            if (idleModel != null) return spec.id to idleModel
        }
        return null
    }

    fun startTask(
        sessionId: String,
        providerId: String,
        providerName: String,
        modelId: String,
        displayUserText: String,
        attachmentSummary: String,
        apiMessages: List<ChatMessage>
    ): Boolean {
        if (isSessionRunning(sessionId)) return false
        if (getBusyTaskForModel(providerId, modelId, excludingSessionId = sessionId) != null) return false

        val userMsgId = System.nanoTime()
        val replyMsgId = userMsgId + 1L
        val userBubble = SavedChatMessage(
            id = userMsgId,
            role = "user",
            content = displayUserText,
            attachmentSummary = attachmentSummary
        )
        val replyPlaceholder = SavedChatMessage(
            id = replyMsgId,
            role = "assistant",
            content = "",
            thinking = "",
            meta = "Routing..."
        )
        historyStore.appendTurn(
            sessionId = sessionId,
            providerId = providerId,
            modelId = modelId,
            userMessage = userBubble,
            assistantPlaceholder = replyPlaceholder
        )

        val connRef = AtomicReference<HttpURLConnection?>(null)
        connections[sessionId] = connRef

        val taskState = ActiveChatTask(
            sessionId = sessionId,
            providerId = providerId,
            providerName = providerName,
            modelId = modelId,
            replyMessageId = replyMsgId,
            status = "Routing...",
            startedAtMs = System.currentTimeMillis()
        )
        putActiveTask(sessionId, taskState)

        val job = taskScope.launch {
            val rawContentSb = StringBuilder()
            val rawThinkSb = StringBuilder()
            val lastDiskFlushMs = AtomicLong(0L)
            val lastUiFlushMs = AtomicLong(0L)

            fun pushLiveUpdate(isThinkingOnly: Boolean) {
                val now = System.currentTimeMillis()
                // Throttle UI updates to ~20fps so multi-chat streaming stays silky smooth
                if (now - lastUiFlushMs.get() < 50L) return
                lastUiFlushMs.set(now)

                val split = synchronized(rawContentSb) {
                    ReasoningCleaner.split(rawContentSb.toString(), rawThinkSb.toString())
                }
                val newStatus = if (split.answer.isBlank() && (isThinkingOnly || split.thinking.isNotBlank())) {
                    "Thinking..."
                } else {
                    "Streaming..."
                }
                val shouldPersist = now - lastDiskFlushMs.get() >= 1500L
                if (shouldPersist) lastDiskFlushMs.set(now)

                updateTaskStatus(sessionId, newStatus)
                historyStore.updateMessage(sessionId, replyMsgId, persistToDisk = shouldPersist) { msg ->
                    msg.copy(
                        content = split.answer,
                        thinking = split.thinking,
                        meta = newStatus
                    )
                }
            }

            try {
                val res = routerEngine.routeChat(
                    requestedModel = modelId,
                    preferredProviderId = providerId.ifBlank { null },
                    messages = apiMessages,
                    onStreamDelta = { delta ->
                        synchronized(rawContentSb) { rawContentSb.append(delta) }
                        pushLiveUpdate(isThinkingOnly = false)
                    },
                    onThinkingDelta = { tDelta ->
                        synchronized(rawContentSb) { rawThinkSb.append(tDelta) }
                        pushLiveUpdate(isThinkingOnly = true)
                    },
                    onConnectionOpen = { conn -> connRef.set(conn) }
                )

                val failoverTag = if (res.failoverCount > 0) " • failover x${res.failoverCount}" else ""
                historyStore.updateMessage(sessionId, replyMsgId, persistToDisk = true) { msg ->
                    msg.copy(
                        content = res.content,
                        thinking = res.thinking,
                        meta = "${res.providerName} • ${res.modelUsed.substringAfterLast('/')} • ${res.latencyMs}ms$failoverTag"
                    )
                }
            } catch (_: CancellationException) {
                historyStore.updateMessage(sessionId, replyMsgId, persistToDisk = true) { msg ->
                    msg.copy(
                        content = msg.content.ifBlank { "Stopped by user. Switch provider or model and send again." },
                        meta = "Stopped by user"
                    )
                }
            } catch (e: Exception) {
                historyStore.updateMessage(sessionId, replyMsgId, persistToDisk = true) { msg ->
                    msg.copy(
                        content = e.message ?: "Request failed",
                        meta = "Error"
                    )
                }
            } finally {
                connRef.set(null)
                connections.remove(sessionId)
                jobs.remove(sessionId)
                removeActiveTask(sessionId)
            }
        }
        jobs[sessionId] = job
        return true
    }

    fun stopTask(sessionId: String) {
        val conn = connections.remove(sessionId)?.getAndSet(null)
        if (conn != null) {
            taskScope.launch { runCatching { conn.disconnect() } }
        }
        jobs.remove(sessionId)?.cancel()
        val existing = _activeTasks.value[sessionId]
        removeActiveTask(sessionId)
        if (existing != null) {
            historyStore.updateMessage(sessionId, existing.replyMessageId, persistToDisk = true) { msg ->
                if (msg.meta == "Routing..." || msg.meta == "Thinking..." || msg.meta == "Streaming...") {
                    msg.copy(
                        content = msg.content.ifBlank { "Stopped by user. Switch provider or model and send again." },
                        meta = "Stopped by user"
                    )
                } else msg
            }
        }
    }

    @Synchronized
    private fun putActiveTask(sessionId: String, task: ActiveChatTask) {
        val next = LinkedHashMap(_activeTasks.value)
        next[sessionId] = task
        _activeTasks.value = next
    }

    @Synchronized
    private fun updateTaskStatus(sessionId: String, status: String) {
        val cur = _activeTasks.value[sessionId] ?: return
        if (cur.status == status) return
        val next = LinkedHashMap(_activeTasks.value)
        next[sessionId] = cur.copy(status = status)
        _activeTasks.value = next
    }

    @Synchronized
    private fun removeActiveTask(sessionId: String) {
        if (!_activeTasks.value.containsKey(sessionId)) return
        val next = LinkedHashMap(_activeTasks.value)
        next.remove(sessionId)
        _activeTasks.value = next
    }
}
