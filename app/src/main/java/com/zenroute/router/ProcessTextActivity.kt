package com.zenroute.router

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zenroute.router.core.ChatMessage
import com.zenroute.router.core.ReasoningCleaner
import com.zenroute.router.ui.components.ExpressiveSurface
import com.zenroute.router.ui.components.MarkdownText
import com.zenroute.router.ui.theme.ConcentricTokens
import com.zenroute.router.ui.theme.ZenColors
import com.zenroute.router.ui.theme.ZenIcons
import com.zenroute.router.ui.theme.ZenMotion
import com.zenroute.router.ui.theme.ZenTheme
import com.zenroute.router.ui.theme.ZenType
import com.zenroute.router.ui.theme.tactilePress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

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

    var entered by remember { mutableStateOf(false) }
    var activeAction by remember { mutableStateOf("") }
    var output by remember { mutableStateOf("") }
    var meta by remember { mutableStateOf("Pick a quick action") }
    var running by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { entered = true }

    fun runAction(label: String, instruction: String) {
        if (running || sourceText.isBlank()) return
        activeAction = label
        running = true
        output = ""
        meta = "$label • routing..."
        scope.launch {
            try {
                val sb = StringBuilder()
                val res = app.routerEngine.routeChat(
                    messages = listOf(
                        ChatMessage("system", instruction),
                        ChatMessage("user", sourceText)
                    ),
                    onStreamDelta = { delta ->
                        val clean = synchronized(sb) {
                            sb.append(delta)
                            ReasoningCleaner.split(sb.toString()).answer
                        }
                        scope.launch(Dispatchers.Main.immediate) {
                            output = clean
                        }
                    }
                )
                output = res.content
                meta = "${res.providerName} • ${res.modelUsed.substringAfterLast('/')} • ${res.latencyMs}ms"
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
        AnimatedVisibility(
            visible = entered,
            enter = slideInVertically(animationSpec = ZenMotion.expressiveSpring()) { it / 2 } + fadeIn()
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
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .width(36.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(ConcentricTokens.ChipRadius))
                            .background(ZenColors.HairlineTop)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(ZenColors.AccentMintContainer)
                                    .border(1.dp, ZenColors.AccentMint.copy(alpha = 0.4f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = ZenIcons.Spark,
                                    contentDescription = null,
                                    tint = ZenColors.AccentMint,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("ZENROUTE QUICK AI", style = ZenType.MicroLabel.copy(color = ZenColors.AccentMint))
                                Text(
                                    text = meta,
                                    style = ZenType.MonoBadge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(ZenColors.SurfaceCardHigh)
                                .border(1.dp, ZenColors.HairlineMid, CircleShape)
                                .tactilePress(onClick = onDismiss),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = ZenIcons.Close,
                                contentDescription = "Close",
                                tint = ZenColors.TextSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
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
                            val isSelected = activeAction == label
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(ConcentricTokens.InnerCardRadius))
                                    .background(
                                        if (isSelected) ZenColors.AccentMintContainer else ZenColors.SurfaceCardHigh
                                    )
                                    .border(
                                        1.dp,
                                        if (isSelected) ZenColors.AccentMint.copy(alpha = 0.55f) else ZenColors.HairlineTop,
                                        RoundedCornerShape(ConcentricTokens.InnerCardRadius)
                                    )
                                    .tactilePress(enabled = !running, confirmHaptic = true) { runAction(label, prompt) }
                                    .padding(vertical = 11.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = ZenType.MicroLabel.copy(
                                        color = if (isSelected) ZenColors.AccentMint else ZenColors.TextPrimary
                                    )
                                )
                            }
                        }
                    }

                    if (output.isNotBlank()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 280.dp)
                                .clip(RoundedCornerShape(ConcentricTokens.HeroInnerRadius))
                                .background(ZenColors.SurfaceLowest)
                                .border(1.dp, ZenColors.HairlineMid, RoundedCornerShape(ConcentricTokens.HeroInnerRadius))
                                .verticalScroll(rememberScrollState())
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            MarkdownText(markdown = output)
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(ConcentricTokens.ChipRadius))
                                    .background(ZenColors.AccentMintContainer)
                                    .border(1.dp, ZenColors.AccentMint.copy(alpha = 0.4f), RoundedCornerShape(ConcentricTokens.ChipRadius))
                                    .tactilePress(confirmHaptic = true) {
                                        clipboard.setText(AnnotatedString(output))
                                        Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                                    }
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = ZenIcons.Copy,
                                    contentDescription = null,
                                    tint = ZenColors.AccentMint,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "Copy Result",
                                    style = ZenType.MicroLabel.copy(color = ZenColors.AccentMint)
                                )
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(ConcentricTokens.HeroInnerRadius))
                                .background(ZenColors.SurfaceLowest)
                                .border(1.dp, ZenColors.HairlineMid, RoundedCornerShape(ConcentricTokens.HeroInnerRadius))
                                .padding(12.dp)
                        ) {
                            Text(
                                text = "\"${sourceText.take(150)}${if (sourceText.length > 150) "..." else ""}\"",
                                style = ZenType.Body
                            )
                        }
                    }
                }
            }
        }
    }
}
