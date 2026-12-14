package com.zenroute.router.core

import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

class UpstreamHttpException(
    val code: Int,
    val headers: Map<String, List<String>>,
    override val message: String
) : Exception(message)

data class UpstreamResponse(
    val text: String,
    val thinking: String = "",
    val rawOpenAiJson: String,
    val headers: Map<String, List<String>>,
    val latencyMs: Long
)

data class SplitAnswer(
    val answer: String,
    val thinking: String
)

object ReasoningCleaner {
    private val CLOSED_THINK_REGEX = Regex(
        "<(think|thinking|thought|reasoning)>([\\s\\S]*?)</\\1>",
        RegexOption.IGNORE_CASE
    )
    private val OPEN_THINK_REGEX = Regex(
        "<(think|thinking|thought|reasoning)>([\\s\\S]*)$",
        RegexOption.IGNORE_CASE
    )

    /**
     * Separates inline <think>...</think> blocks (or unclosed <think> while streaming)
     * from the visible answer so internal chain-of-thought never leaks into the chat reply.
     */
    fun split(rawContent: String, explicitThinking: String = ""): SplitAnswer {
        val thinkBuf = StringBuilder()
        if (explicitThinking.isNotBlank()) {
            thinkBuf.append(explicitThinking.trim())
        }

        var cleaned = CLOSED_THINK_REGEX.replace(rawContent) { match ->
            val inner = match.groupValues[2].trim()
            if (inner.isNotEmpty()) {
                if (thinkBuf.isNotEmpty()) thinkBuf.append("\n\n")
                thinkBuf.append(inner)
            }
            ""
        }

        // Handle an unclosed <think> tag during live streaming
        val openMatch = OPEN_THINK_REGEX.find(cleaned)
        if (openMatch != null) {
            val inner = openMatch.groupValues[2].trim()
            if (inner.isNotEmpty()) {
                if (thinkBuf.isNotEmpty()) thinkBuf.append("\n\n")
                thinkBuf.append(inner)
            }
            cleaned = cleaned.substring(0, openMatch.range.first)
        }

        // Remove any stray closing </think> tag if a model omitted the opening tag
        cleaned = cleaned.replace(Regex("</(think|thinking|thought|reasoning)>", RegexOption.IGNORE_CASE), "")

        return SplitAnswer(
            answer = cleaned.trimStart('\n', '\r', ' '),
            thinking = thinkBuf.toString().trim()
        )
    }
}

object UpstreamClient {

    private val NON_CHAT_KEYWORDS = listOf(
        "whisper", "tts", "audio", "speech", "embed", "embedding",
        "moderation", "dall-e", "flux", "stable-diffusion", "sdxl",
        "rerank", "bge-", "e5-", "guard", "transcribe", "imagen",
        "veo-", "lyria", "aqa", "text-bison", "chat-bison", "learnlm",
        "orpheus", "playai"
    )

    private val DEPRIORITIZED_MODELS = listOf(
        "allam", "arab", "jais", "silma", "aya-expanse", "compound"
    )

    fun resolveBaseUrl(spec: ProviderSpec, accountId: String): String {
        return spec.baseUrl.replace("{account_id}", accountId.trim()).trimEnd('/')
    }

    /**
     * Converts raw upstream JSON/HTML errors into clean, human-readable messages.
     */
    fun formatReadableError(raw: String?, httpCode: Int? = null): String {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) {
            return when (httpCode) {
                401, 403 -> "Invalid or unauthorized API key. Check your key in the Keys tab."
                404 -> "Selected model was not found on this provider. Tap Sync Live to refresh models."
                413 -> "Request payload is too large for this provider's limit."
                429 -> "Rate limit reached (HTTP 429). Try another provider or wait for cooldown."
                in 500..599 -> "Provider server is temporarily unavailable (HTTP $httpCode)."
                else -> "Request failed${if (httpCode != null) " (HTTP $httpCode)" else ""}."
            }
        }

        // Try parsing standard OpenAI / Gemini / Cloudflare JSON error envelopes
        val extracted = runCatching {
            val root = JSONObject(text)
            val errObj = root.optJSONObject("error")
            val errorsArr = root.optJSONArray("errors")
            when {
                errObj != null -> errObj.optString("message").ifBlank { errObj.optString("status") }
                errorsArr != null && errorsArr.length() > 0 ->
                    errorsArr.optJSONObject(0)?.optString("message").orEmpty()
                root.has("message") -> root.optString("message")
                root.has("detail") -> root.optString("detail")
                else -> ""
            }
        }.getOrDefault("").trim()

        val cleaned = if (extracted.isNotBlank()) {
            extracted
        } else if (text.startsWith("<") && text.contains(">")) {
            text.replace(Regex("<[^>]+>"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
        } else {
            text
        }

        val prefix = when (httpCode) {
            401, 403 -> "Authentication error: "
            429 -> "Rate limit (429): "
            else -> ""
        }
        val compact = cleaned.replace(Regex("\\s+"), " ").take(220)
        return (prefix + compact).ifBlank { "Request failed." }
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
                throw UpstreamHttpException(code, emptyMap(), formatReadableError(err, code))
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
        val urlStr = "${spec.baseUrl.trimEnd('/')}/models?pageSize=100"
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 20_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("x-goog-api-key", apiKey)
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                val err = runCatching { conn.errorStream?.bufferedReader()?.readText() }.getOrNull().orEmpty()
                throw UpstreamHttpException(code, emptyMap(), formatReadableError(err, code))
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
                throw UpstreamHttpException(code, emptyMap(), formatReadableError(err, code))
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
        onThinkingDelta: ((String) -> Unit)? = null,
        onConnectionOpen: ((HttpURLConnection?) -> Unit)? = null
    ): UpstreamResponse {
        return when (spec.protocol) {
            ProviderProtocol.OPENAI_COMPATIBLE,
            ProviderProtocol.CLOUDFLARE_WORKERS -> executeOpenAiCompatible(
                spec, apiKey, accountId, model, messages, temperature, maxTokens,
                onStreamDelta, onThinkingDelta, onConnectionOpen
            )
            ProviderProtocol.GEMINI_NATIVE -> executeGeminiNative(
                spec, apiKey, model, messages, temperature, maxTokens,
                onStreamDelta, onThinkingDelta, onConnectionOpen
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
        onThinkingDelta: ((String) -> Unit)?,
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
                    val bin = m.binaryAttachment
                    if (!m.imageBase64.isNullOrBlank() || bin != null) {
                        val contentParts = JSONArray().apply {
                            if (m.content.isNotBlank()) {
                                put(JSONObject().apply {
                                    put("type", "text")
                                    put("text", m.content)
                                })
                            }
                            if (!m.imageBase64.isNullOrBlank()) {
                                val mime = m.imageMimeType ?: "image/jpeg"
                                put(JSONObject().apply {
                                    put("type", "image_url")
                                    put("image_url", JSONObject().apply {
                                        put("url", "data:$mime;base64,${m.imageBase64}")
                                    })
                                })
                            }
                            if (bin != null) {
                                if (bin.isImage) {
                                    put(JSONObject().apply {
                                        put("type", "image_url")
                                        put("image_url", JSONObject().apply {
                                            put("url", "data:${bin.mimeType};base64,${bin.base64Data}")
                                        })
                                    })
                                } else {
                                    put(JSONObject().apply {
                                        put("type", "file")
                                        put("file", JSONObject().apply {
                                            put("filename", bin.filename)
                                            put("file_data", "data:${bin.mimeType};base64,${bin.base64Data}")
                                        })
                                    })
                                }
                            }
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
            connectTimeout = 25_000
            readTimeout = 300_000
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
            val payloadBytes = body.toString().toByteArray(Charsets.UTF_8)
            if (payloadBytes.size > 128 * 1024) {
                conn.setFixedLengthStreamingMode(payloadBytes.size.toLong())
            }
            conn.outputStream.use { os ->
                var offset = 0
                val chunkSize = 64 * 1024
                while (offset < payloadBytes.size) {
                    val len = minOf(chunkSize, payloadBytes.size - offset)
                    os.write(payloadBytes, offset, len)
                    offset += len
                }
                os.flush()
            }
            val code = conn.responseCode
            val headers = conn.headerFields.filterKeys { it != null }

            if (code !in 200..299) {
                val errBody = runCatching {
                    conn.errorStream?.bufferedReader()?.readText()
                }.getOrNull().orEmpty()
                throw UpstreamHttpException(code, headers, formatReadableError(errBody, code))
            }

            if (stream) {
                val contentFull = StringBuilder()
                val thinkFull = StringBuilder()
                BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { reader ->
                    var line: String?
                    while (reader.readLine().also { line = it } != null) {
                        val trimmed = line!!.trim()
                        if (!trimmed.startsWith("data:")) continue
                        val payload = trimmed.removePrefix("data:").trim()
                        if (payload == "[DONE]") break
                        if (payload.isEmpty()) continue
                        val (contentDelta, thinkDelta) = extractOpenAiStreamParts(payload)
                        if (!thinkDelta.isNullOrEmpty()) {
                            thinkFull.append(thinkDelta)
                            onThinkingDelta?.invoke(thinkDelta)
                        }
                        if (!contentDelta.isNullOrEmpty()) {
                            contentFull.append(contentDelta)
                            onStreamDelta?.invoke(contentDelta)
                        }
                    }
                }
                val latency = System.currentTimeMillis() - startMs
                val split = ReasoningCleaner.split(contentFull.toString(), thinkFull.toString())
                return UpstreamResponse(
                    text = split.answer,
                    thinking = split.thinking,
                    rawOpenAiJson = buildOpenAiCompletionJson(model, split.answer, spec.id),
                    headers = headers,
                    latencyMs = latency
                )
            } else {
                val responseText = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val latency = System.currentTimeMillis() - startMs
                val (rawContent, rawThink) = extractOpenAiFullParts(responseText)
                val split = ReasoningCleaner.split(rawContent, rawThink)
                return UpstreamResponse(
                    text = split.answer,
                    thinking = split.thinking,
                    rawOpenAiJson = buildOpenAiCompletionJson(model, split.answer, spec.id),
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
        onThinkingDelta: ((String) -> Unit)?,
        onConnectionOpen: ((HttpURLConnection?) -> Unit)?
    ): UpstreamResponse {
        val stream = onStreamDelta != null
        val action = if (stream) "streamGenerateContent?alt=sse" else "generateContent"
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
            msg.binaryAttachment?.let { bin ->
                parts.put(JSONObject().put("inlineData", JSONObject().apply {
                    put("mimeType", bin.mimeType)
                    put("data", bin.base64Data)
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
            connectTimeout = 25_000
            readTimeout = 300_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("x-goog-api-key", apiKey)
        }
        onConnectionOpen?.invoke(conn)

        try {
            val payloadBytes = body.toString().toByteArray(Charsets.UTF_8)
            if (payloadBytes.size > 128 * 1024) {
                conn.setFixedLengthStreamingMode(payloadBytes.size.toLong())
            }
            conn.outputStream.use { os ->
                var offset = 0
                val chunkSize = 64 * 1024
                while (offset < payloadBytes.size) {
                    val len = minOf(chunkSize, payloadBytes.size - offset)
                    os.write(payloadBytes, offset, len)
                    offset += len
                }
                os.flush()
            }
            val code = conn.responseCode
            val headers = conn.headerFields.filterKeys { it != null }

            if (code !in 200..299) {
                val errBody = runCatching {
                    conn.errorStream?.bufferedReader()?.readText()
                }.getOrNull().orEmpty()
                throw UpstreamHttpException(code, headers, formatReadableError(errBody, code))
            }

            if (stream) {
                val contentFull = StringBuilder()
                val thinkFull = StringBuilder()
                BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { reader ->
                    var line: String?
                    while (reader.readLine().also { line = it } != null) {
                        val trimmed = line!!.trim()
                        if (!trimmed.startsWith("data:")) continue
                        val payload = trimmed.removePrefix("data:").trim()
                        if (payload.isEmpty()) continue
                        val (ansDelta, thoughtDelta) = extractGeminiParts(payload)
                        if (thoughtDelta.isNotEmpty()) {
                            thinkFull.append(thoughtDelta)
                            onThinkingDelta?.invoke(thoughtDelta)
                        }
                        if (ansDelta.isNotEmpty()) {
                            contentFull.append(ansDelta)
                            onStreamDelta?.invoke(ansDelta)
                        }
                    }
                }
                val latency = System.currentTimeMillis() - startMs
                val split = ReasoningCleaner.split(contentFull.toString(), thinkFull.toString())
                return UpstreamResponse(
                    text = split.answer,
                    thinking = split.thinking,
                    rawOpenAiJson = buildOpenAiCompletionJson(model, split.answer, spec.id),
                    headers = headers,
                    latencyMs = latency
                )
            } else {
                val raw = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val latency = System.currentTimeMillis() - startMs
                val (ans, thought) = extractGeminiParts(raw)
                val split = ReasoningCleaner.split(ans, thought)
                return UpstreamResponse(
                    text = split.answer,
                    thinking = split.thinking,
                    rawOpenAiJson = buildOpenAiCompletionJson(model, split.answer, spec.id),
                    headers = headers,
                    latencyMs = latency
                )
            }
        } finally {
            onConnectionOpen?.invoke(null)
            conn.disconnect()
        }
    }

    /**
     * Strictly separates visible `delta.content` from internal `delta.reasoning_content` / `delta.reasoning`.
     */
    private fun extractOpenAiStreamParts(jsonStr: String): Pair<String?, String?> {
        return try {
            val obj = JSONObject(jsonStr)
            val choices = obj.optJSONArray("choices") ?: return null to null
            if (choices.length() == 0) return null to null
            val delta = choices.getJSONObject(0).optJSONObject("delta") ?: return null to null

            val content = if (delta.isNull("content")) null else delta.optString("content", "").takeIf { it.isNotEmpty() }
            val reasoning = when {
                !delta.isNull("reasoning_content") -> delta.optString("reasoning_content", "").takeIf { it.isNotEmpty() }
                !delta.isNull("reasoning") -> delta.optString("reasoning", "").takeIf { it.isNotEmpty() }
                else -> null
            }
            content to reasoning
        } catch (_: Exception) {
            null to null
        }
    }

    private fun extractOpenAiFullParts(jsonStr: String): Pair<String, String> {
        return try {
            val obj = JSONObject(jsonStr)
            val choices = obj.optJSONArray("choices") ?: return "" to ""
            if (choices.length() == 0) return "" to ""
            val msg = choices.getJSONObject(0).optJSONObject("message") ?: return "" to ""
            val content = if (msg.isNull("content")) "" else msg.optString("content", "")
            val reasoning = when {
                !msg.isNull("reasoning_content") -> msg.optString("reasoning_content", "")
                !msg.isNull("reasoning") -> msg.optString("reasoning", "")
                else -> ""
            }
            content to reasoning
        } catch (_: Exception) {
            "" to ""
        }
    }

    /**
     * Gemini 2.5 thinking models tag thought parts with `"thought": true`. Keep them strictly out of the answer.
     */
    private fun extractGeminiParts(jsonStr: String): Pair<String, String> {
        return try {
            val obj = JSONObject(jsonStr)
            val candidates = obj.optJSONArray("candidates") ?: return "" to ""
            if (candidates.length() == 0) return "" to ""
            val content = candidates.getJSONObject(0).optJSONObject("content") ?: return "" to ""
            val parts = content.optJSONArray("parts") ?: return "" to ""
            val ans = StringBuilder()
            val thoughts = StringBuilder()
            for (i in 0 until parts.length()) {
                val p = parts.getJSONObject(i)
                val txt = p.optString("text", "")
                if (p.optBoolean("thought", false)) {
                    thoughts.append(txt)
                } else {
                    ans.append(txt)
                }
            }
            ans.toString() to thoughts.toString()
        } catch (_: Exception) {
            "" to ""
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
