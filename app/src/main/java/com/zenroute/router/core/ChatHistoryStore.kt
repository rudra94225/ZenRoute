package com.zenroute.router.core

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class SavedChatMessage(
    val id: Long,
    val role: String,
    val content: String,
    val thinking: String = "",
    val meta: String = "",
    val attachmentSummary: String = "",
    val apiContextText: String = "",
    val isLocalNotice: Boolean = false
)

data class ChatSession(
    val id: String,
    val title: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val providerId: String,
    val modelId: String,
    val messages: List<SavedChatMessage>,
    val customTitle: Boolean = false,
    val activeSkillIds: List<String> = emptyList()
)

/**
 * Asynchronous, per-session file-backed chat history store.
 * - Never blocks Application.onCreate() with synchronous disk I/O.
 * - Persists each session (including per-chat plugged skill IDs) to its own JSON file.
 * - Automatically migrates legacy monolithic zenroute_chat_history_v1.json files.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ChatHistoryStore(context: Context) {

    private val legacyStoreFile = File(context.filesDir, "zenroute_chat_history_v1.json")
    private val sessionsDir = File(context.filesDir, "zenroute_chat_sessions_v2").apply { mkdirs() }
    private val ioDispatcher = Dispatchers.IO.limitedParallelism(1)
    private val ioScope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val lock = Any()

    private val _sessions = MutableStateFlow<List<ChatSession>>(emptyList())
    val sessions: StateFlow<List<ChatSession>> = _sessions.asStateFlow()

    init {
        ioScope.launch {
            val loaded = loadAllSessionsFromDisk()
            synchronized(lock) {
                val existing = _sessions.value
                if (existing.isEmpty()) {
                    _sessions.value = loaded
                } else {
                    val existingIds = existing.map { it.id }.toSet()
                    val merged = (existing + loaded.filterNot { it.id in existingIds })
                        .sortedByDescending { it.updatedAtMs }
                        .take(MAX_SESSIONS)
                    _sessions.value = merged
                }
            }
        }
    }

    fun upsertSession(session: ChatSession, persistToDisk: Boolean = true) {
        val toSave: ChatSession
        val prunedIds: List<String>
        synchronized(lock) {
            val current = _sessions.value.toMutableList()
            val idx = current.indexOfFirst { it.id == session.id }
            val resolved = if (idx >= 0) {
                val existing = current[idx]
                val keptTitle = if (existing.customTitle && !session.customTitle) existing.title else session.title
                val keptCustom = existing.customTitle || session.customTitle
                session.copy(title = keptTitle, customTitle = keptCustom)
            } else {
                session
            }
            if (idx >= 0) current[idx] = resolved else current.add(0, resolved)
            val ordered = current.sortedByDescending { it.updatedAtMs }
            val kept = ordered.take(MAX_SESSIONS)
            prunedIds = ordered.drop(MAX_SESSIONS).map { it.id }
            _sessions.value = kept
            toSave = resolved
        }
        if (persistToDisk) {
            ioScope.launch {
                writeSessionFile(toSave)
                prunedIds.forEach { deleteSessionFile(it) }
            }
        }
    }

    fun appendTurn(
        sessionId: String,
        providerId: String,
        modelId: String,
        userMessage: SavedChatMessage,
        assistantPlaceholder: SavedChatMessage,
        initialActiveSkillIds: List<String> = emptyList()
    ) {
        val now = System.currentTimeMillis()
        val updated: ChatSession
        synchronized(lock) {
            val existing = _sessions.value.firstOrNull { it.id == sessionId }
            updated = if (existing != null) {
                val title = if (existing.customTitle) existing.title
                else existing.title.ifBlank { buildTitle(userMessage.content) }
                val mergedSkills = if (existing.activeSkillIds.isNotEmpty() || initialActiveSkillIds.isEmpty()) {
                    existing.activeSkillIds
                } else {
                    initialActiveSkillIds.distinct()
                }
                existing.copy(
                    title = title,
                    updatedAtMs = now,
                    providerId = providerId,
                    modelId = modelId,
                    messages = existing.messages + userMessage + assistantPlaceholder,
                    activeSkillIds = mergedSkills
                )
            } else {
                ChatSession(
                    id = sessionId,
                    title = buildTitle(userMessage.content),
                    createdAtMs = now,
                    updatedAtMs = now,
                    providerId = providerId,
                    modelId = modelId,
                    messages = listOf(userMessage, assistantPlaceholder),
                    customTitle = false,
                    activeSkillIds = initialActiveSkillIds.distinct()
                )
            }
        }
        upsertSession(updated, persistToDisk = true)
    }

    /**
     * Records a local zero-token slash-command exchange in the chat log while marking
     * both bubbles `isLocalNotice = true` so they are NEVER sent to upstream LLM APIs.
     */
    fun appendLocalNotice(
        sessionId: String,
        userCommand: String,
        noticeMarkdown: String,
        providerId: String = "",
        modelId: String = "",
        activeSkillIds: List<String> = emptyList()
    ) {
        val now = System.currentTimeMillis()
        val baseId = System.nanoTime()
        val cmdMsg = SavedChatMessage(
            id = baseId,
            role = "user",
            content = userCommand,
            meta = "ZenRoute Local • 0 tokens",
            isLocalNotice = true
        )
        val replyMsg = SavedChatMessage(
            id = baseId + 1L,
            role = "assistant",
            content = noticeMarkdown,
            meta = "ZenRoute Local • 0 tokens",
            isLocalNotice = true
        )
        val updated: ChatSession
        synchronized(lock) {
            val existing = _sessions.value.firstOrNull { it.id == sessionId }
            updated = if (existing != null) {
                existing.copy(
                    updatedAtMs = now,
                    messages = existing.messages + cmdMsg + replyMsg,
                    activeSkillIds = activeSkillIds.distinct()
                )
            } else {
                ChatSession(
                    id = sessionId,
                    title = "New Chat",
                    createdAtMs = now,
                    updatedAtMs = now,
                    providerId = providerId,
                    modelId = modelId,
                    messages = listOf(cmdMsg, replyMsg),
                    customTitle = false,
                    activeSkillIds = activeSkillIds.distinct()
                )
            }
        }
        upsertSession(updated, persistToDisk = true)
    }

    fun setSessionSkills(
        sessionId: String,
        skillIds: List<String>,
        providerId: String = "",
        modelId: String = ""
    ) {
        val clean = skillIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val existing: ChatSession?
        synchronized(lock) {
            existing = _sessions.value.firstOrNull { it.id == sessionId }
        }
        if (existing != null) {
            upsertSession(
                existing.copy(
                    activeSkillIds = clean,
                    updatedAtMs = System.currentTimeMillis()
                ),
                persistToDisk = true
            )
        } else if (clean.isNotEmpty()) {
            val now = System.currentTimeMillis()
            upsertSession(
                ChatSession(
                    id = sessionId,
                    title = "New Chat",
                    createdAtMs = now,
                    updatedAtMs = now,
                    providerId = providerId,
                    modelId = modelId,
                    messages = emptyList(),
                    customTitle = false,
                    activeSkillIds = clean
                ),
                persistToDisk = true
            )
        }
    }

    fun removeSkillFromAllSessions(skillId: String) {
        val modified = ArrayList<ChatSession>()
        synchronized(lock) {
            val updatedList = _sessions.value.map { s ->
                if (skillId in s.activeSkillIds) {
                    val next = s.copy(activeSkillIds = s.activeSkillIds.filterNot { it == skillId })
                    modified.add(next)
                    next
                } else s
            }
            _sessions.value = updatedList
        }
        if (modified.isNotEmpty()) {
            ioScope.launch {
                modified.forEach { writeSessionFile(it) }
            }
        }
    }

    fun updateMessage(
        sessionId: String,
        messageId: Long,
        persistToDisk: Boolean = false,
        transform: (SavedChatMessage) -> SavedChatMessage
    ) {
        val updatedSession: ChatSession
        synchronized(lock) {
            val current = _sessions.value.toMutableList()
            val sIdx = current.indexOfFirst { it.id == sessionId }
            if (sIdx < 0) return
            val session = current[sIdx]
            val mIdx = session.messages.indexOfFirst { it.id == messageId }
            if (mIdx < 0) return

            val msgs = session.messages.toMutableList()
            msgs[mIdx] = transform(msgs[mIdx])
            updatedSession = session.copy(
                updatedAtMs = System.currentTimeMillis(),
                messages = msgs
            )
            current[sIdx] = updatedSession
            _sessions.value = current.sortedByDescending { it.updatedAtMs }
        }
        if (persistToDisk) {
            ioScope.launch { writeSessionFile(updatedSession) }
        }
    }

    fun renameSession(sessionId: String, newTitle: String): Boolean {
        val clean = newTitle.replace('\n', ' ').trim()
        if (clean.isEmpty()) return false
        val updatedSession: ChatSession
        synchronized(lock) {
            val current = _sessions.value.toMutableList()
            val idx = current.indexOfFirst { it.id == sessionId }
            if (idx < 0) return false
            updatedSession = current[idx].copy(
                title = clean.take(80),
                customTitle = true,
                updatedAtMs = System.currentTimeMillis()
            )
            current[idx] = updatedSession
            _sessions.value = current
        }
        ioScope.launch { writeSessionFile(updatedSession) }
        return true
    }

    fun deleteSession(sessionId: String) {
        synchronized(lock) {
            _sessions.value = _sessions.value.filterNot { it.id == sessionId }
        }
        ioScope.launch { deleteSessionFile(sessionId) }
    }

    fun clearAll() {
        synchronized(lock) {
            _sessions.value = emptyList()
        }
        ioScope.launch {
            runCatching {
                sessionsDir.listFiles()?.forEach { it.delete() }
                if (legacyStoreFile.exists()) legacyStoreFile.delete()
            }
        }
    }

    fun getSession(sessionId: String): ChatSession? {
        return _sessions.value.firstOrNull { it.id == sessionId }
    }

    private fun safeFileName(sessionId: String): String {
        val safe = sessionId.replace(Regex("[^a-zA-Z0-9._\\-]"), "_")
        return "$safe.json"
    }

    private fun writeSessionFile(session: ChatSession) {
        runCatching {
            if (!sessionsDir.exists()) sessionsDir.mkdirs()
            val target = File(sessionsDir, safeFileName(session.id))
            val tmp = File(sessionsDir, "${safeFileName(session.id)}.tmp")
            val json = serializeSession(session).toString()
            tmp.writeText(json, Charsets.UTF_8)
            if (!tmp.renameTo(target)) {
                target.writeText(json, Charsets.UTF_8)
                runCatching { tmp.delete() }
            }
        }
    }

    private fun deleteSessionFile(sessionId: String) {
        runCatching {
            val target = File(sessionsDir, safeFileName(sessionId))
            if (target.exists()) target.delete()
        }
    }

    private fun loadAllSessionsFromDisk(): List<ChatSession> {
        val loaded = LinkedHashMap<String, ChatSession>()

        sessionsDir.listFiles()?.forEach { file ->
            if (!file.name.endsWith(".json")) return@forEach
            runCatching {
                val session = parseSession(JSONObject(file.readText(Charsets.UTF_8)))
                loaded[session.id] = session
            }
        }

        if (legacyStoreFile.exists()) {
            val migrated = runCatching {
                val arr = JSONArray(legacyStoreFile.readText(Charsets.UTF_8))
                buildList {
                    for (i in 0 until arr.length()) {
                        add(parseSession(arr.getJSONObject(i)))
                    }
                }
            }.getOrDefault(emptyList())

            migrated.forEach { s ->
                if (!loaded.containsKey(s.id)) {
                    loaded[s.id] = s
                    writeSessionFile(s)
                }
            }
            runCatching { legacyStoreFile.delete() }
        }

        return loaded.values
            .sortedByDescending { it.updatedAtMs }
            .take(MAX_SESSIONS)
    }

    private fun serializeSession(s: ChatSession): JSONObject {
        val msgArr = JSONArray()
        s.messages.forEach { m ->
            msgArr.put(JSONObject().apply {
                put("id", m.id)
                put("role", m.role)
                put("content", m.content)
                put("thinking", m.thinking)
                put("meta", m.meta)
                put("attachmentSummary", m.attachmentSummary)
                if (m.apiContextText.isNotBlank()) {
                    put("apiContextText", m.apiContextText.take(MAX_PERSISTED_CONTEXT_CHARS))
                }
                if (m.isLocalNotice) {
                    put("isLocalNotice", true)
                }
            })
        }
        val skillsArr = JSONArray()
        s.activeSkillIds.forEach { skillsArr.put(it) }
        return JSONObject().apply {
            put("id", s.id)
            put("title", s.title)
            put("createdAtMs", s.createdAtMs)
            put("updatedAtMs", s.updatedAtMs)
            put("providerId", s.providerId)
            put("modelId", s.modelId)
            put("customTitle", s.customTitle)
            put("activeSkillIds", skillsArr)
            put("messages", msgArr)
        }
    }

    private fun parseSession(o: JSONObject): ChatSession {
        val msgArr = o.optJSONArray("messages") ?: JSONArray()
        val msgs = buildList {
            for (j in 0 until msgArr.length()) {
                val m = msgArr.getJSONObject(j)
                add(
                    SavedChatMessage(
                        id = m.optLong("id", System.nanoTime() + j),
                        role = m.optString("role", "user"),
                        content = m.optString("content", ""),
                        thinking = m.optString("thinking", ""),
                        meta = m.optString("meta", ""),
                        attachmentSummary = m.optString("attachmentSummary", ""),
                        apiContextText = m.optString("apiContextText", ""),
                        isLocalNotice = m.optBoolean("isLocalNotice", false)
                    )
                )
            }
        }
        val skillsArr = o.optJSONArray("activeSkillIds")
        val skillIds = if (skillsArr != null) {
            buildList {
                for (i in 0 until skillsArr.length()) {
                    val id = skillsArr.optString(i, "").trim()
                    if (id.isNotBlank()) add(id)
                }
            }.distinct()
        } else emptyList()

        return ChatSession(
            id = o.getString("id"),
            title = o.optString("title", "New Chat"),
            createdAtMs = o.optLong("createdAtMs", System.currentTimeMillis()),
            updatedAtMs = o.optLong("updatedAtMs", System.currentTimeMillis()),
            providerId = o.optString("providerId", ""),
            modelId = o.optString("modelId", ""),
            messages = msgs,
            customTitle = o.optBoolean("customTitle", false),
            activeSkillIds = skillIds
        )
    }

    companion object {
        private const val MAX_SESSIONS = 60
        private const val MAX_PERSISTED_CONTEXT_CHARS = 500_000

        fun buildTitle(firstPrompt: String): String {
            val cleaned = firstPrompt.replace('\n', ' ').trim()
            return if (cleaned.length <= 42) cleaned.ifBlank { "New Chat" }
            else cleaned.take(42).trimEnd() + "..."
        }
    }
}
