package com.zenroute.router.core

import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

class UpstreamHttpException(
    val code: Int,
    val headers: Map<String, List<String>>,
    override val message: String
) : Exception(message)

data class UpstreamResponse(
    val text: String,
    val rawOpenAiJson: String,
    val headers: Map<String, List<String>>,
    val latencyMs: Long
)

object UpstreamClient {

    private val NON_CHAT_KEYWORDS = listOf(
        "whisper", "tts", "audio", "speech", "embed", "embedding",
        "moderation", "dall-e", "flux", "stable-diffusion", "sdxl",
        "rerank", "bge-", "e5-", "guard", "transcribe", "imagen",
        "veo-", "lyria", "aqa", "text-bison", "chat-bison", "learnlm",
        "orpheus", "playai"
    )

    // Regional or niche models deprioritized so failover NEVER picks them first automatically
    private val DEPRIORITIZED_MODELS = listOf(
        "allam", "arab", "jais", "silma", "aya-expanse", "compound"
    )

    fun resolveBaseUrl(spec: ProviderSpec, accountId: String): String {
        return spec.baseUrl.replace("{account_id}", accountId.trim()).trimEnd('/')
    }

    fun fetchAvailableModels(
        spec: ProviderSpec,
        apiKey: String,
        accountId: String = ""
    ): List<String> {
        return when (spec.protocol) {
            ProviderProtocol.GEMINI_NATIVE -> fetchGeminiModels(spec, apiKey)
            ProviderProtocol.CLOUDFLARE_WORKERS -> fetchCloudflareModels(apiKey, accountId)
            ProviderProtocol.OPENAI_COMPATIBLE -> fetchOpenAiCompatibleModels(spec, apiKey)
        }
    }

    private fun modelRank(id: String): Int {
        val low = id.lowercase()
        if (low == "openrouter/free") return 0
        if (DEPRIORITIZED_MODELS.any { low.contains(it) }) return 99
        return when {
            low.contains("llama-3.3") || low.contains("llama3.3") -> 1
            low.contains("deepseek") -> 2
            low.contains("llama-3.1") || low.contains("llama3.1") -> 3
            low.contains("qwen") -> 4
            low.contains("gemini") || low.contains("flash") -> 5
            low.contains("gpt") || low.contains("mistral") || low.contains("glm") || low.contains("kimi") -> 6
            else -> 10
        }
    }

    private fun fetchOpenAiCompatibleModels(spec: ProviderSpec, apiKey: String): List<String> {
        val urlStr = spec.modelsUrl ?: "${spec.baseUrl.trimEnd('/')}/models"
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 20_000
            setRequestProperty("Authorization", "Bearer $apiKey")
            setRequestProperty("Accept", "application/json")
            if (spec.id == "openrouter") {
                setRequestProperty("HTTP-Referer", "https://github.com/zenroute")
                setRequestProperty("X-Title", "ZenRoute Android Router")
            }
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                val err = runCatching { conn.errorStream?.bufferedReader()?.readText() }.getOrNull().orEmpty()
                throw UpstreamHttpException(code, emptyMap(), err.ifBlank { "HTTP $code fetching models" })
            }
            val raw = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }.trim()
            val discovered = LinkedHashSet<String>()
            if (spec.filterFreeOnly && spec.id == "openrouter") {
                discovered.add("openrouter/free")
            }

            if (raw.startsWith("[")) {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id", obj.optString("name", "")).trim()
                    if (isUsableChatModel(id, spec, obj)) discovered.add(id)
                }
            } else {
                val root = JSONObject(raw)
                val arr = root.optJSONArray("data") ?: root.optJSONArray("models") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id", obj.optString("name", "")).trim()
                    if (isUsableChatModel(id, spec, obj)) discovered.add(id)
                }
            }
            return discovered.toList().sortedWith(
                compareBy<String>({ modelRank(it) }, { it.lowercase() })
            )
        } finally {
            conn.disconnect()
        }
    }

    private fun fetchGeminiModels(spec: ProviderSpec, apiKey: String): List<String> {
        val urlStr = "${spec.baseUrl.trimEnd('/')}/models?key=$apiKey&pageSize=100"
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 20_000
            setRequestProperty("Accept", "application/json")
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                val err = runCatching { conn.errorStream?.bufferedReader()?.readText() }.getOrNull().orEmpty()
                throw UpstreamHttpException(code, emptyMap(), err.ifBlank { "HTTP $code fetching Gemini models" })
            }
            val raw = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val arr = JSONObject(raw).optJSONArray("models") ?: JSONArray()
            val out = LinkedHashSet<String>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val methods = obj.optJSONArray("supportedGenerationMethods") ?: continue
                var supportsChat = false
                for (j in 0 until methods.length()) {
                    if (methods.optString(j) == "generateContent") {
                        supportsChat = true
                        break
                    }
                }
                if (!supportsChat) continue
                val id = obj.optString("name", "").removePrefix("models/").trim()
                if (id.isNotBlank() && !isNonChatId(id)) {
                    out.add(id)
                }
            }
            return out.toList().sortedByDescending { it }
        } finally {
            conn.disconnect()
        }
    }

    private fun fetchCloudflareModels(apiKey: String, accountId: String): List<String> {
        val acct = accountId.trim()
        val urlStr = "https://api.cloudflare.com/client/v4/accounts/$acct/ai/models/search?task=Text%20Generation&per_page=100"
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 20_000
            setRequestProperty("Authorization", "Bearer $apiKey")
            setRequestProperty("Accept", "application/json")
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                val err = runCatching { conn.errorStream?.bufferedReader()?.readText() }.getOrNull().orEmpty()
                throw UpstreamHttpException(code, emptyMap(), err.ifBlank { "HTTP $code fetching Cloudflare models" })
            }
            val raw = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val arr = JSONObject(raw).optJSONArray("result") ?: JSONArray()
            val out = LinkedHashSet<String>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val name = obj.optString("name", "").trim()
                if (name.startsWith("@cf/") && !isNonChatId(name)) {
                    out.add(name)
                }
            }
            return out.toList().sortedWith(compareBy<String>({ modelRank(it) }, { it.lowercase() }))
        } finally {
            conn.disconnect()
        }
    }

    private fun isUsableChatModel(id: String, spec: ProviderSpec, obj: JSONObject): Boolean {
        if (id.isBlank()) return false
        if (isNonChatId(id)) return false
        if (obj.has("active") && !obj.optBoolean("active", true)) return false
        if (spec.filterFreeOnly) {
            if (id.endsWith(":free") || id == "openrouter/free") return true
            val pricing = obj.optJSONObject("pricing")
            if (pricing != null) {
                val p = pricing.optString("prompt", "")
                val c = pricing.optString("completion", "")
                if (p == "0" && c == "0") return true
            }
            return false
        }
        return true
    }

    private fun isNonChatId(id: String): Boolean {
        val low = id.lowercase()
        return NON_CHAT_KEYWORDS.any { low.contains(it) }
    }

    fun executeChat(
        spec: ProviderSpec,
        apiKey: String,
        accountId: String,
        model: String,
        messages: List<ChatMessage>,
        temperature: Double?,
        maxTokens: Int?,
        onStreamDelta: ((String) -> Unit)? = null,
        onConnectionOpen: ((HttpURLConnection?) -> Unit)? = null
    ): UpstreamResponse {
        return when (spec.protocol) {
            ProviderProtocol.OPENAI_COMPATIBLE,
            ProviderProtocol.CLOUDFLARE_WORKERS -> executeOpenAiCompatible(
                spec, apiKey, accountId, model, messages, temperature, maxTokens, onStreamDelta, onConnectionOpen
            )
            ProviderProtocol.GEMINI_NATIVE -> executeGeminiNative(
                spec, apiKey, model, messages, temperature, maxTokens, onStreamDelta, onConnectionOpen
            )
        }
    }

    private fun executeOpenAiCompatible(
        spec: ProviderSpec,
        apiKey: String,
        accountId: String,
        model: String,
        messages: List<ChatMessage>,
        temperature: Double?,
        maxTokens: Int?,
        onStreamDelta: ((String) -> Unit)?,
        onConnectionOpen: ((HttpURLConnection?) -> Unit)?
    ): UpstreamResponse {
        val stream = onStreamDelta != null
        val base = resolveBaseUrl(spec, accountId)
        val endpoint = "$base/chat/completions"
        val body = JSONObject().apply {
            put("model", model)
            put("stream", stream)
            if (temperature != null) {
                val safeTemp = if (spec.id == "zai") temperature.coerceIn(0.05, 0.99) else temperature
                put("temperature", safeTemp)
            }
            if (maxTokens != null) put("max_tokens", maxTokens)
            val arr = JSONArray()
            messages.forEach { m ->
                arr.put(JSONObject().apply {
                    put("role", m.role)
                    if (!m.imageBase64.isNullOrBlank()) {
                        val mime = m.imageMimeType ?: "image/jpeg"
                        val contentParts = JSONArray().apply {
                            if (m.content.isNotBlank()) {
                                put(JSONObject().apply {
                                    put("type", "text")
                                    put("text", m.content)
                                })
                            }
                            put(JSONObject().apply {
                                put("type", "image_url")
                                put("image_url", JSONObject().apply {
                                    put("url", "data:$mime;base64,${m.imageBase64}")
                                })
                            })
                        }
                        put("content", contentParts)
                    } else {
                        put("content", m.content)
                    }
                })
            }
            put("messages", arr)
        }

        val startMs = System.currentTimeMillis()
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 60_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Authorization", "Bearer $apiKey")
            if (spec.id == "openrouter") {
                setRequestProperty("HTTP-Referer", "https://github.com/zenroute")
                setRequestProperty("X-Title", "ZenRoute Android Router")
            }
        }
        onConnectionOpen?.invoke(conn)

        try {
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(body.toString()) }
            val code = conn.responseCode
            val headers = conn.headerFields.filterKeys { it != null }

            if (code !in 200..299) {
                val errBody = runCatching {
                    conn.errorStream?.bufferedReader()?.readText()
                }.getOrNull().orEmpty()
                throw UpstreamHttpException(code, headers, errBody.ifBlank { "HTTP $code" })
            }

            if (stream) {
                val full = StringBuilder()
                BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { reader ->
                    var line: String?
                    while (reader.readLine().also { line = it } != null) {
                        val trimmed = line!!.trim()
                        if (!trimmed.startsWith("data:")) continue
                        val payload = trimmed.removePrefix("data:").trim()
                        if (payload == "[DONE]" || payload.isEmpty()) break
                        val delta = extractOpenAiDelta(payload)
                        if (!delta.isNullOrEmpty()) {
                            full.append(delta)
                            onStreamDelta?.invoke(delta)
                        }
                    }
                }
                val latency = System.currentTimeMillis() - startMs
                val text = full.toString()
                return UpstreamResponse(
                    text = text,
                    rawOpenAiJson = buildOpenAiCompletionJson(model, text, spec.id),
                    headers = headers,
                    latencyMs = latency
                )
            } else {
                val responseText = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val latency = System.currentTimeMillis() - startMs
                val content = extractOpenAiFullContent(responseText)
                return UpstreamResponse(
                    text = content,
                    rawOpenAiJson = responseText,
                    headers = headers,
                    latencyMs = latency
                )
            }
        } finally {
            onConnectionOpen?.invoke(null)
            conn.disconnect()
        }
    }

    private fun executeGeminiNative(
        spec: ProviderSpec,
        apiKey: String,
        model: String,
        messages: List<ChatMessage>,
        temperature: Double?,
        maxTokens: Int?,
        onStreamDelta: ((String) -> Unit)?,
        onConnectionOpen: ((HttpURLConnection?) -> Unit)?
    ): UpstreamResponse {
        val stream = onStreamDelta != null
        val action = if (stream) "streamGenerateContent?alt=sse&key=$apiKey" else "generateContent?key=$apiKey"
        val endpoint = "${spec.baseUrl.trimEnd('/')}/models/$model:$action"

        val systemParts = messages.filter { it.role == "system" }.joinToString("\n") { it.content }
        val contents = JSONArray()
        messages.filter { it.role != "system" }.forEach { msg ->
            val geminiRole = if (msg.role == "assistant") "model" else "user"
            val parts = JSONArray()
            if (msg.content.isNotBlank()) {
                parts.put(JSONObject().put("text", msg.content))
            }
            if (!msg.imageBase64.isNullOrBlank()) {
                parts.put(JSONObject().put("inlineData", JSONObject().apply {
                    put("mimeType", msg.imageMimeType ?: "image/jpeg")
                    put("data", msg.imageBase64)
                }))
            }
            if (parts.length() > 0) {
                contents.put(JSONObject().apply {
                    put("role", geminiRole)
                    put("parts", parts)
                })
            }
        }
        if (contents.length() == 0) {
            contents.put(JSONObject().apply {
                put("role", "user")
                put("parts", JSONArray().put(JSONObject().put("text", "Hello")))
            })
        }

        val body = JSONObject().apply {
            put("contents", contents)
            if (systemParts.isNotBlank()) {
                put("systemInstruction", JSONObject().apply {
                    put("parts", JSONArray().put(JSONObject().put("text", systemParts)))
                })
            }
            val genCfg = JSONObject()
            if (temperature != null) genCfg.put("temperature", temperature)
            if (maxTokens != null) genCfg.put("maxOutputTokens", maxTokens)
            if (genCfg.length() > 0) put("generationConfig", genCfg)
        }

        val startMs = System.currentTimeMillis()
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 60_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
        }
        onConnectionOpen?.invoke(conn)

        try {
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(body.toString()) }
            val code = conn.responseCode
            val headers = conn.headerFields.filterKeys { it != null }

            if (code !in 200..299) {
                val errBody = runCatching {
                    conn.errorStream?.bufferedReader()?.readText()
                }.getOrNull().orEmpty()
                throw UpstreamHttpException(code, headers, errBody.ifBlank { "HTTP $code" })
            }

            if (stream) {
                val full = StringBuilder()
                BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { reader ->
                    var line: String?
                    while (reader.readLine().also { line = it } != null) {
                        val trimmed = line!!.trim()
                        if (!trimmed.startsWith("data:")) continue
                        val payload = trimmed.removePrefix("data:").trim()
                        if (payload.isEmpty()) continue
                        val delta = extractGeminiText(payload)
                        if (delta.isNotEmpty()) {
                            full.append(delta)
                            onStreamDelta?.invoke(delta)
                        }
                    }
                }
                val latency = System.currentTimeMillis() - startMs
                val text = full.toString()
                return UpstreamResponse(
                    text = text,
                    rawOpenAiJson = buildOpenAiCompletionJson(model, text, spec.id),
                    headers = headers,
                    latencyMs = latency
                )
            } else {
                val raw = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val latency = System.currentTimeMillis() - startMs
                val text = extractGeminiText(raw)
                return UpstreamResponse(
                    text = text,
                    rawOpenAiJson = buildOpenAiCompletionJson(model, text, spec.id),
                    headers = headers,
                    latencyMs = latency
                )
            }
        } finally {
            onConnectionOpen?.invoke(null)
            conn.disconnect()
        }
    }

    private fun extractOpenAiDelta(jsonStr: String): String? {
        return try {
            val obj = JSONObject(jsonStr)
            val choices = obj.optJSONArray("choices") ?: return null
            if (choices.length() == 0) return null
            val delta = choices.getJSONObject(0).optJSONObject("delta") ?: return null
            val content = if (delta.isNull("content")) "" else delta.optString("content", "")
            if (content.isNotEmpty()) content
            else if (!delta.isNull("reasoning_content")) delta.optString("reasoning_content", "")
            else null
        } catch (_: Exception) {
            null
        }
    }

    private fun extractOpenAiFullContent(jsonStr: String): String {
        return try {
            val obj = JSONObject(jsonStr)
            val choices = obj.optJSONArray("choices") ?: return ""
            if (choices.length() == 0) return ""
            val msg = choices.getJSONObject(0).optJSONObject("message") ?: return ""
            val content = msg.optString("content", "")
            if (content.isNotBlank()) content else msg.optString("reasoning_content", "")
        } catch (_: Exception) {
            ""
        }
    }

    private fun extractGeminiText(jsonStr: String): String {
        return try {
            val obj = JSONObject(jsonStr)
            val candidates = obj.optJSONArray("candidates") ?: return ""
            if (candidates.length() == 0) return ""
            val content = candidates.getJSONObject(0).optJSONObject("content") ?: return ""
            val parts = content.optJSONArray("parts") ?: return ""
            val sb = StringBuilder()
            for (i in 0 until parts.length()) {
                sb.append(parts.getJSONObject(i).optString("text", ""))
            }
            sb.toString()
        } catch (_: Exception) {
            ""
        }
    }

    fun buildOpenAiCompletionJson(model: String, content: String, providerId: String): String {
        val nowSec = System.currentTimeMillis() / 1000L
        return JSONObject().apply {
            put("id", "chatcmpl-zenroute-${System.currentTimeMillis()}")
            put("object", "chat.completion")
            put("created", nowSec)
            put("model", "$providerId/$model")
            put("choices", JSONArray().put(JSONObject().apply {
                put("index", 0)
                put("message", JSONObject().apply {
                    put("role", "assistant")
                    put("content", content)
                })
                put("finish_reason", "stop")
            }))
        }.toString()
    }

    fun buildOpenAiStreamChunk(id: String, model: String, deltaContent: String?, finishReason: String? = null): String {
        val nowSec = System.currentTimeMillis() / 1000L
        val delta = JSONObject()
        if (deltaContent != null) delta.put("content", deltaContent)
        return JSONObject().apply {
            put("id", id)
            put("object", "chat.completion.chunk")
            put("created", nowSec)
            put("model", model)
            put("choices", JSONArray().put(JSONObject().apply {
                put("index", 0)
                put("delta", delta)
                put("finish_reason", finishReason ?: JSONObject.NULL)
            }))
        }.toString()
    }
}
