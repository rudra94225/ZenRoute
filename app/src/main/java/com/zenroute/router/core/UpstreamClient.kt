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

    fun executeChat(
        spec: ProviderSpec,
        apiKey: String,
        model: String,
        messages: List<ChatMessage>,
        temperature: Double?,
        maxTokens: Int?,
        onStreamDelta: ((String) -> Unit)? = null
    ): UpstreamResponse {
        return when (spec.protocol) {
            ProviderProtocol.OPENAI_COMPATIBLE -> executeOpenAiCompatible(
                spec, apiKey, model, messages, temperature, maxTokens, onStreamDelta
            )
            ProviderProtocol.GEMINI_NATIVE -> executeGeminiNative(
                spec, apiKey, model, messages, temperature, maxTokens, onStreamDelta
            )
        }
    }

    private fun executeOpenAiCompatible(
        spec: ProviderSpec,
        apiKey: String,
        model: String,
        messages: List<ChatMessage>,
        temperature: Double?,
        maxTokens: Int?,
        onStreamDelta: ((String) -> Unit)?
    ): UpstreamResponse {
        val stream = onStreamDelta != null
        val endpoint = "${spec.baseUrl.trimEnd('/')}/chat/completions"
        val body = JSONObject().apply {
            put("model", model)
            put("stream", stream)
            if (temperature != null) put("temperature", temperature)
            if (maxTokens != null) put("max_tokens", maxTokens)
            val arr = JSONArray()
            messages.forEach { m ->
                arr.put(JSONObject().apply {
                    put("role", m.role)
                    put("content", m.content)
                })
            }
            put("messages", arr)
        }

        val startMs = System.currentTimeMillis()
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 45_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Authorization", "Bearer $apiKey")
            if (spec.id == "openrouter") {
                setRequestProperty("HTTP-Referer", "https://github.com/zenroute")
                setRequestProperty("X-Title", "ZenRoute Android Router")
            }
        }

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
        onStreamDelta: ((String) -> Unit)?
    ): UpstreamResponse {
        val stream = onStreamDelta != null
        val action = if (stream) "streamGenerateContent?alt=sse&key=$apiKey" else "generateContent?key=$apiKey"
        val endpoint = "${spec.baseUrl.trimEnd('/')}/models/$model:$action"

        val systemParts = messages.filter { it.role == "system" }.joinToString("\n") { it.content }
        val contents = JSONArray()
        messages.filter { it.role != "system" }.forEach { msg ->
            val geminiRole = if (msg.role == "assistant") "model" else "user"
            contents.put(JSONObject().apply {
                put("role", geminiRole)
                put("parts", JSONArray().put(JSONObject().put("text", msg.content)))
            })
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
            readTimeout = 45_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
        }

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
            conn.disconnect()
        }
    }

    private fun extractOpenAiDelta(jsonStr: String): String? {
        return try {
            val obj = JSONObject(jsonStr)
            val choices = obj.optJSONArray("choices") ?: return null
            if (choices.length() == 0) return null
            val delta = choices.getJSONObject(0).optJSONObject("delta") ?: return null
            if (delta.isNull("content")) null else delta.optString("content", "")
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
            msg.optString("content", "")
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
