package com.zenroute.router.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.zenroute.router.ZenRouteApp
import com.zenroute.router.core.ChatMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Local Broadcast bridge for MacroDroid, Tasker, or Termux:
 * Send broadcast action: com.zenroute.router.ACTION_PROMPT
 * Extras: "prompt" (String), optional "model" (auto-fast / auto-smart / auto-code), optional "request_id"
 * Receives reply broadcast: com.zenroute.router.ACTION_RESPONSE with "response", "provider", "error", "request_id"
 */
class AutomationReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_PROMPT) return
        val prompt = intent.getStringExtra("prompt")?.trim().orEmpty()
        if (prompt.isEmpty()) return

        val model = intent.getStringExtra("model") ?: "auto-fast"
        val requestId = intent.getStringExtra("request_id") ?: ""
        val pending = goAsync()
        val app = context.applicationContext as ZenRouteApp

        CoroutineScope(Dispatchers.IO).launch {
            val reply = Intent(ACTION_RESPONSE).apply {
                putExtra("request_id", requestId)
            }
            try {
                val res = app.routerEngine.routeChat(
                    requestedModel = model,
                    messages = listOf(ChatMessage("user", prompt))
                )
                reply.putExtra("response", res.content)
                reply.putExtra("provider", res.providerName)
                reply.putExtra("latency_ms", res.latencyMs)
            } catch (e: Exception) {
                reply.putExtra("error", e.message ?: "Router error")
            } finally {
                context.sendBroadcast(reply)
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_PROMPT = "com.zenroute.router.ACTION_PROMPT"
        const val ACTION_RESPONSE = "com.zenroute.router.ACTION_RESPONSE"
    }
}
