package com.zenroute.router

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.zenroute.router.core.ChatMessage
import com.zenroute.router.ui.components.ExpressiveSurface
import com.zenroute.router.ui.theme.ConcentricTokens
import com.zenroute.router.ui.theme.ZenColors
import com.zenroute.router.ui.theme.ZenTheme
import com.zenroute.router.ui.theme.ZenType
import com.zenroute.router.ui.theme.tactilePress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Floating translucent overlay launched when the user highlights text in any app
 * and selects "Ask ZenRoute AI".
 */
class ProcessTextActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        val selectedText = intent?.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString().orEmpty().trim()
        val app = application as ZenRouteApp

        setContent {
            ZenTheme(graphicsTier = app.graphicsTier) {
                ProcessTextOverlay(
                    app = app,
                    sourceText = selectedText,
                    onDismiss = { finish() }
                )
            }
        }
    }
}

@Composable
private fun ProcessTextOverlay(
    app: ZenRouteApp,
    sourceText: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    var output by remember { mutableStateOf("") }
    var meta by remember { mutableStateOf("Pick a quick action") }
    var running by remember { mutableStateOf(false) }

    fun runAction(label: String, instruction: String) {
        if (running || sourceText.isBlank()) return
        running = true
        output = ""
        meta = "$label • routing..."
        scope.launch {
            try {
                val sb = StringBuilder()
                val res = app.routerEngine.routeChat(
                    requestedModel = "auto-fast",
                    messages = listOf(
                        ChatMessage("system", instruction),
                        ChatMessage("user", sourceText)
                    ),
                    onStreamDelta = { delta ->
                        val latest = synchronized(sb) {
                            sb.append(delta)
                            sb.toString()
                        }
                        scope.launch(Dispatchers.Main.immediate) {
                            output = latest
                        }
                    }
                )
                output = res.content
                meta = "${res.providerName} • ${res.latencyMs}ms"
            } catch (e: Exception) {
                output = e.message ?: "Error running action"
                meta = "Failed"
            } finally {
                running = false
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            ),
        contentAlignment = Alignment.BottomCenter
    ) {
        ExpressiveSurface(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(14.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { }
                ),
            cornerRadius = ConcentricTokens.HeroCardRadius,
            contentPadding = 18.dp,
            accentGlow = ZenColors.AccentMint
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("ZENROUTE QUICK AI", style = ZenType.MicroLabel.copy(color = ZenColors.AccentMint))
                        Text(meta, style = ZenType.MonoBadge)
                    }
                    Text(
                        text = "Close",
                        style = ZenType.Body,
                        modifier = Modifier
                            .tactilePress(onClick = onDismiss)
                            .padding(6.dp)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val actions = listOf(
                        "Summarize" to "Summarize the text into 3 concise bullet points.",
                        "Fix" to "Fix grammar and clarity cleanly without changing meaning.",
                        "Explain" to "Explain this simply in plain English.",
                        "Translate" to "Translate cleanly into natural English (or Hindi if already English)."
                    )
                    actions.forEach { (label, prompt) ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(ConcentricTokens.InnerCardRadius))
                                .background(ZenColors.SurfaceCardHigh)
                                .border(1.dp, ZenColors.HairlineTop, RoundedCornerShape(ConcentricTokens.InnerCardRadius))
                                .tactilePress(enabled = !running) { runAction(label, prompt) }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(text = label, style = ZenType.MicroLabel.copy(color = ZenColors.TextPrimary))
                        }
                    }
                }

                if (output.isNotBlank()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp)
                            .clip(RoundedCornerShape(ConcentricTokens.InnerCardRadius))
                            .background(ZenColors.SurfaceLowest)
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(text = output, style = ZenType.Body.copy(color = ZenColors.TextPrimary))
                        Text(
                            text = "Copy Result",
                            style = ZenType.MicroLabel.copy(color = ZenColors.AccentMint),
                            modifier = Modifier.tactilePress {
                                clipboard.setText(AnnotatedString(output))
                                Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                            }
                        )
                    }
                } else {
                    Text(
                        text = "\"${sourceText.take(140)}${if (sourceText.length > 140) "..." else ""}\"",
                        style = ZenType.Body
                    )
                }
            }
        }
    }
}
