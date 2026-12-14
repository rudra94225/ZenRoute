package com.zenroute.router.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.zenroute.router.ZenRouteApp
import com.zenroute.router.core.ChatMessage
import com.zenroute.router.core.UpstreamClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

/**
 * Authenticated passive automation bridge for MacroDroid, Tasker, and Termux.
 * Security hardening:
 * 1. Requires the user's local gateway token (`token` extra) verified in constant time.
 * 2. Scopes response broadcasts to `reply_package` (or self) so private replies never leak globally.
 * 3. Guards goAsync() with a strict 8.5s timeout to prevent Android BroadcastReceiver ANRs.
 */
class AutomationReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_PROMPT) return
        val prompt = intent.getStringExtra("prompt")?.trim().orEmpty()
        if (prompt.isEmpty()) return

        val app = context.applicationContext as ZenRouteApp
        val providedToken = intent.getStringExtra("token")
        val requestId = intent.getStringExtra("request_id") ?: ""
        val replyPackage = intent.getStringExtra("reply_package")?.trim()?.takeIf { it.isNotEmpty() }

        if (!app.keyVault.verifyLocalToken(providedToken)) {
            if (replyPackage != null) {
                val denied = Intent(ACTION_RESPONSE).apply {
                    setPackage(replyPackage)
                    putExtra("request_id", requestId)
                    putExtra("error", "Unauthorized: include your ZenRoute 'token' extra (zr_...).")
                }
                context.sendBroadcast(denied)
            }
            return
        }

        val model = intent.getStringExtra("model").orEmpty()
        val pending = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            val reply = Intent(ACTION_RESPONSE).apply {
                // Scope reply to requested package (or app's own package) so replies never broadcast globally
                setPackage(replyPackage ?: context.packageName)
                putExtra("request_id", requestId)
            }
            try {
                val res = withTimeout(RECEIVER_TIMEOUT_MS) {
                    app.routerEngine.routeChat(
                        requestedModel = model,
                        messages = listOf(ChatMessage("user", prompt))
                    )
                }
                reply.putExtra("response", res.content)
                reply.putExtra("provider", res.providerName)
                reply.putExtra("model", res.modelUsed)
                reply.putExtra("latency_ms", res.latencyMs)
            } catch (_: TimeoutCancellationException) {
                reply.putExtra("error", "Timed out waiting for model. For long prompts, call http://127.0.0.1:${app.appPrefs.settings.value.port}/v1/chat/completions.")
            } catch (e: Exception) {
                reply.putExtra("error", UpstreamClient.formatReadableError(e.message))
            } finally {
                context.sendBroadcast(reply)
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_PROMPT = "com.zenroute.router.ACTION_PROMPT"
        const val ACTION_RESPONSE = "com.zenroute.router.ACTION_RESPONSE"
        private const val RECEIVER_TIMEOUT_MS = 8_500L
    }
}
