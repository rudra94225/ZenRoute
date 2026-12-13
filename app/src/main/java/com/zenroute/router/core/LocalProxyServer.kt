package com.zenroute.router.core

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException

/**
 * Ultra-lightweight native Coroutines HTTP/1.1 + SSE proxy server exposing
 * an OpenAI-compatible /v1 API with zero heavy server libraries.
 */
class LocalProxyServer(
    private val routerEngine: RouterEngine,
    private val keyVault: KeyVault
) {
    private var serverSocket: ServerSocket? = null
    private var serverScope: CoroutineScope? = null
    private var acceptJob: Job? = null

    @Volatile
    var isRunning: Boolean = false
        private set

    @Synchronized
    fun start(port: Int, lanEnabled: Boolean) {
        if (isRunning) stop()
        val bindAddress = if (lanEnabled) {
            InetAddress.getByName("0.0.0.0")
        } else {
            InetAddress.getByName("127.0.0.1")
        }
        val socket = ServerSocket(port, 50, bindAddress).apply {
            reuseAddress = true
        }
        serverSocket = socket
        isRunning = true
        routerEngine.setServerRunning(true, port, lanEnabled)

        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        serverScope = scope
        acceptJob = scope.launch {
            while (isActive && !socket.isClosed) {
                try {
                    val client = socket.accept()
                    launch { handleClient(client, lanEnabled) }
                } catch (_: SocketException) {
                    break
                } catch (_: Exception) {
                    // Keep listening on transient socket error
                }
            }
        }
    }

    @Synchronized
    fun stop() {
        isRunning = false
        runCatching { serverSocket?.close() }
        serverSocket = null
        acceptJob?.cancel()
        acceptJob = null
        serverScope?.cancel()
        serverScope = null
        routerEngine.setServerRunning(false, 8080, false)
    }

    private suspend fun handleClient(socket: Socket, lanEnabled: Boolean) {
        socket.soTimeout = 45_000
        socket.use { client ->
            val input = BufferedInputStream(client.getInputStream())
            val output = BufferedOutputStream(client.getOutputStream())

            val requestLine = readAsciiLine(input) ?: return
            val parts = requestLine.split(" ")
            if (parts.size < 2) return
            val method = parts[0].uppercase()
            val path = parts[1].substringBefore("?")

            val headers = LinkedHashMap<String, String>()
            while (true) {
                val line = readAsciiLine(input) ?: break
                if (line.isEmpty()) break
                val idx = line.indexOf(':')
                if (idx > 0) {
                    headers[line.substring(0, idx).trim().lowercase()] = line.substring(idx + 1).trim()
                }
            }

            if (method == "OPTIONS") {
                writeJsonResponse(output, 204, "No Content", "")
                return
            }

            val contentLength = headers["content-length"]?.toIntOrNull() ?: 0
            val bodyBytes = if (contentLength in 1..4_000_000) {
                readExactBytes(input, contentLength)
            } else {
                ByteArray(0)
            }

            // Enforce Bearer token auth whenever LAN mode is active or an Authorization header is sent
            val localToken = keyVault.getOrCreateLocalToken()
            val authHeader = headers["authorization"]?.removePrefix("Bearer ")?.trim()
            val isLoopback = client.inetAddress.isLoopbackAddress
            if (lanEnabled && !isLoopback && authHeader != localToken) {
                val err = JSONObject().put("error", JSONObject().put("message", "Invalid or missing Bearer token")).toString()
                writeJsonResponse(output, 401, "Unauthorized", err)
                return
            }

            when {
                method == "GET" && (path == "/" || path == "/health") -> {
                    val snap = routerEngine.snapshot.value
                    val json = JSONObject().apply {
                        put("status", "ok")
                        put("app", "ZenRoute")
                        put("active_provider", snap.activeProviderName)
                        put("served", snap.totalRequestsServed)
                    }.toString()
                    writeJsonResponse(output, 200, "OK", json)
                }

                method == "GET" && path == "/v1/models" -> {
                    val models = JSONArray()
                    listOf("auto-fast", "auto-smart", "auto-code").forEach { id ->
                        models.put(JSONObject().apply {
                            put("id", id)
                            put("object", "model")
                            put("owned_by", "zenroute")
                        })
                    }
                    routerEngine.registry.providers.value.forEach { p ->
                        models.put(JSONObject().apply {
                            put("id", "${p.id}/${p.smartModel}")
                            put("object", "model")
                            put("owned_by", p.id)
                        })
                    }
                    val resp = JSONObject().apply {
                        put("object", "list")
                        put("data", models)
                    }.toString()
                    writeJsonResponse(output, 200, "OK", resp)
                }

                method == "POST" && path == "/v1/chat/completions" -> {
                    handleChatCompletions(String(bodyBytes, Charsets.UTF_8), output)
                }

                else -> {
                    val err = JSONObject().put("error", JSONObject().put("message", "Route not found: $path")).toString()
                    writeJsonResponse(output, 404, "Not Found", err)
                }
            }
        }
    }

    private suspend fun handleChatCompletions(rawBody: String, output: BufferedOutputStream) {
        try {
            val req = JSONObject(rawBody)
            val model = req.optString("model", "auto-fast")
            val stream = req.optBoolean("stream", false)
            val temperature = if (req.has("temperature")) req.optDouble("temperature") else null
            val maxTokens = if (req.has("max_tokens")) req.optInt("max_tokens") else null

            val msgArr = req.optJSONArray("messages") ?: JSONArray()
            val messages = buildList {
                for (i in 0 until msgArr.length()) {
                    val m = msgArr.getJSONObject(i)
                    val role = m.optString("role", "user")
                    val contentVal = m.opt("content")
                    val contentStr = when (contentVal) {
                        is String -> contentVal
                        is JSONArray -> {
                            val sb = StringBuilder()
                            for (j in 0 until contentVal.length()) {
                                val part = contentVal.optJSONObject(j)
                                if (part?.optString("type") == "text") {
                                    sb.append(part.optString("text", ""))
                                }
                            }
                            sb.toString()
                        }
                        else -> ""
                    }
                    add(ChatMessage(role, contentStr))
                }
            }

            if (stream) {
                val streamId = "chatcmpl-zenroute-${System.currentTimeMillis()}"
                var headersWritten = false

                fun ensureSseHeaders() {
                    if (!headersWritten) {
                        val head = buildString {
                            append("HTTP/1.1 200 OK\r\n")
                            append("Content-Type: text/event-stream; charset=utf-8\r\n")
                            append("Cache-Control: no-cache\r\n")
                            append("Connection: close\r\n")
                            append("Access-Control-Allow-Origin: *\r\n")
                            append("\r\n")
                        }
                        output.write(head.toByteArray(Charsets.UTF_8))
                        output.flush()
                        headersWritten = true
                    }
                }

                val result = routerEngine.routeChat(
                    requestedModel = model,
                    messages = messages,
                    temperature = temperature,
                    maxTokens = maxTokens,
                    onStreamDelta = { delta ->
                        ensureSseHeaders()
                        val chunk = UpstreamClient.buildOpenAiStreamChunk(streamId, model, delta, null)
                        output.write("data: $chunk\n\n".toByteArray(Charsets.UTF_8))
                        output.flush()
                    }
                )
                ensureSseHeaders()
                val doneChunk = UpstreamClient.buildOpenAiStreamChunk(streamId, "${result.providerId}/${result.modelUsed}", null, "stop")
                output.write("data: $doneChunk\n\n".toByteArray(Charsets.UTF_8))
                output.write("data: [DONE]\n\n".toByteArray(Charsets.UTF_8))
                output.flush()
            } else {
                val result = routerEngine.routeChat(
                    requestedModel = model,
                    messages = messages,
                    temperature = temperature,
                    maxTokens = maxTokens
                )
                val json = UpstreamClient.buildOpenAiCompletionJson(
                    model = result.modelUsed,
                    content = result.content,
                    providerId = result.providerId
                )
                writeJsonResponse(output, 200, "OK", json)
            }
        } catch (ex: Exception) {
            val err = JSONObject().put(
                "error",
                JSONObject().apply {
                    put("message", ex.message ?: "Router error")
                    put("type", "zenroute_error")
                }
            ).toString()
            writeJsonResponse(output, 502, "Bad Gateway", err)
        }
    }

    private fun writeJsonResponse(output: BufferedOutputStream, status: Int, reason: String, body: String) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        val headers = buildString {
            append("HTTP/1.1 $status $reason\r\n")
            append("Content-Type: application/json; charset=utf-8\r\n")
            append("Content-Length: ${bytes.size}\r\n")
            append("Access-Control-Allow-Origin: *\r\n")
            append("Access-Control-Allow-Headers: Authorization, Content-Type\r\n")
            append("Access-Control-Allow-Methods: GET, POST, OPTIONS\r\n")
            append("Connection: close\r\n")
            append("\r\n")
        }
        output.write(headers.toByteArray(Charsets.UTF_8))
        if (bytes.isNotEmpty()) output.write(bytes)
        output.flush()
    }

    private fun readAsciiLine(input: BufferedInputStream): String? {
        val buf = ByteArrayOutputStream()
        var prev = -1
        while (true) {
            val b = input.read()
            if (b == -1) {
                return if (buf.size() == 0) null else buf.toString("UTF-8")
            }
            if (b == '\n'.code) {
                val bytes = buf.toByteArray()
                val len = if (prev == '\r'.code && bytes.isNotEmpty()) bytes.size - 1 else bytes.size
                return String(bytes, 0, len, Charsets.UTF_8)
            }
            buf.write(b)
            prev = b
        }
    }

    private fun readExactBytes(input: BufferedInputStream, length: Int): ByteArray {
        val out = ByteArray(length)
        var read = 0
        while (read < length) {
            val count = input.read(out, read, length - read)
            if (count == -1) break
            read += count
        }
        return out
    }
}
