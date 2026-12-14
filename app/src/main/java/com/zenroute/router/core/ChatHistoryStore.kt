package com.zenroute.router.core

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class SavedChatMessage(
    val id: Long,
    val role: String,
    val content: String,
    val meta: String = "",
    val attachmentSummary: String = ""
)

data class ChatSession(
    val id: String,
    val title: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val providerId: String,
    val modelId: String,
    val messages: List<SavedChatMessage>
)

/**
 * Local persistent multi-conversation store (like Gemini / Claude history).
 * Stores conversations in app-private JSON so users can reopen and continue any chat.
 */
class ChatHistoryStore(context: Context) {

    private val storeFile = File(context.filesDir, "zenroute_chat_history_v1.json")
    private val _sessions = MutableStateFlow<List<ChatSession>>(loadFromDisk())
    val sessions: StateFlow<List<ChatSession>> = _sessions.asStateFlow()

    @Synchronized
    fun upsertSession(session: ChatSession) {
        val current = _sessions.value.toMutableList()
        val idx = current.indexOfFirst { it.id == session.id }
        if (idx >= 0) {
            current[idx] = session
        } else {
            current.add(0, session)
        }
        val sorted = current.sortedByDescending { it.updatedAtMs }.take(MAX_SESSIONS)
        _sessions.value = sorted
        saveToDisk(sorted)
    }

    @Synchronized
    fun deleteSession(sessionId: String) {
        val updated = _sessions.value.filterNot { it.id == sessionId }
        _sessions.value = updated
        saveToDisk(updated)
    }

    @Synchronized
    fun clearAll() {
        _sessions.value = emptyList()
        runCatching { if (storeFile.exists()) storeFile.delete() }
    }

    fun getSession(sessionId: String): ChatSession? {
        return _sessions.value.firstOrNull { it.id == sessionId }
    }

    private fun loadFromDisk(): List<ChatSession> {
        if (!storeFile.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(storeFile.readText(Charsets.UTF_8))
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val msgArr = o.optJSONArray("messages") ?: JSONArray()
                    val msgs = buildList {
                        for (j in 0 until msgArr.length()) {
                            val m = msgArr.getJSONObject(j)
                            add(
                                SavedChatMessage(
                                    id = m.optLong("id", System.nanoTime() + j),
                                    role = m.optString("role", "user"),
                                    content = m.optString("content", ""),
                                    meta = m.optString("meta", ""),
                                    attachmentSummary = m.optString("attachmentSummary", "")
                                )
                            )
                        }
                    }
                    add(
                        ChatSession(
                            id = o.getString("id"),
                            title = o.optString("title", "New Chat"),
                            createdAtMs = o.optLong("createdAtMs", System.currentTimeMillis()),
                            updatedAtMs = o.optLong("updatedAtMs", System.currentTimeMillis()),
                            providerId = o.optString("providerId", ""),
                            modelId = o.optString("modelId", ""),
                            messages = msgs
                        )
                    )
                }
            }.sortedByDescending { it.updatedAtMs }
        }.getOrDefault(emptyList())
    }

    private fun saveToDisk(list: List<ChatSession>) {
        runCatching {
            val arr = JSONArray()
            list.forEach { s ->
                val msgArr = JSONArray()
                s.messages.forEach { m ->
                    msgArr.put(JSONObject().apply {
                        put("id", m.id)
                        put("role", m.role)
                        put("content", m.content)
                        put("meta", m.meta)
                        put("attachmentSummary", m.attachmentSummary)
                    })
                }
                arr.put(JSONObject().apply {
                    put("id", s.id)
                    put("title", s.title)
                    put("createdAtMs", s.createdAtMs)
                    put("updatedAtMs", s.updatedAtMs)
                    put("providerId", s.providerId)
                    put("modelId", s.modelId)
                    put("messages", msgArr)
                })
            }
            val tmp = File(storeFile.parentFile, "zenroute_chat_history_v1.tmp")
            tmp.writeText(arr.toString(), Charsets.UTF_8)
            tmp.renameTo(storeFile)
        }
    }

    companion object {
        private const val MAX_SESSIONS = 60

        fun buildTitle(firstPrompt: String): String {
            val cleaned = firstPrompt.replace('\n', ' ').trim()
            return if (cleaned.length <= 42) cleaned.ifBlank { "New Chat" }
            else cleaned.take(42).trimEnd() + "..."
        }
    }
}
