package com.zenroute.router

import android.app.Activity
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
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zenroute.router.core.ChatMessage
import com.zenroute.router.core.ReasoningCleaner
import com.zenroute.router.core.UpstreamClient
import com.zenroute.router.ui.components.ExpressiveSurface
import com.zenroute.router.ui.components.MarkdownText
import com.zenroute.router.ui.theme.ConcentricTokens
import com.zenroute.router.ui.theme.ZenColors
import com.zenroute.router.ui.theme.ZenExtendedColors
import com.zenroute.router.ui.theme.ZenExtendedIcons
import com.zenroute.router.ui.theme.ZenIcons
import com.zenroute.router.ui.theme.ZenMotion
import com.zenroute.router.ui.theme.ZenTheme
import com.zenroute.router.ui.theme.ZenType
import com.zenroute.router.ui.theme.tactilePress
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.net.HttpURLConnection
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

class ProcessTextActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        val selectedText = intent?.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString().orEmpty().trim()
        val isReadOnly = intent?.getBooleanExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, true) ?: true
        val app = application as ZenRouteApp

        setContent {
            ZenTheme(graphicsTier = app.graphicsTier) {
                ProcessTextOverlay(
                    app = app,
                    sourceText = selectedText,
                    canReplace = !isReadOnly,
                    onReplace = { replacement ->
                        val resultIntent = Intent().putExtra(Intent.EXTRA_PROCESS_TEXT, replacement)
                        setResult(Activity.RESULT_OK, resultIntent)
                        finish()
                    },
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
    canReplace: Boolean,
    onReplace: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val screenHeightDp = LocalConfiguration.current.screenHeightDp
    val outputMaxHeight = remember(screenHeightDp) {
        (screenHeightDp * 0.36f).dp.coerceIn(180.dp, 340.dp)
    }

    var entered by remember { mutableStateOf(false) }
    var activeAction by remember { mutableStateOf("") }
    var lastInstruction by remember { mutableStateOf("") }
    var output by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var meta by remember {
        mutableStateOf(
            if (sourceText.isBlank()) "Highlight text first to use Quick AI"
            else "Pick a quick action"
        )
    }
    var running by remember { mutableStateOf(false) }

    val activeJobRef = remember { AtomicReference<Job?>(null) }
    val activeConnRef = remember { AtomicReference<HttpURLConnection?>(null) }

    fun cancelActiveTask() {
        activeConnRef.getAndSet(null)?.let { conn ->
            scope.launch(Dispatchers.IO) { runCatching { conn.disconnect() } }
        }
        activeJobRef.getAndSet(null)?.cancel()
        running = false
    }

    DisposableEffect(Unit) {
        onDispose { cancelActiveTask() }
    }

    LaunchedEffect(Unit) { entered = true }

    fun runAction(label: String, instruction: String) {
        if (sourceText.isBlank()) {
            Toast.makeText(context, "No text selected to process", Toast.LENGTH_SHORT).show()
            return
        }
        if (running) return
        activeAction = label
        lastInstruction = instruction
        running = true
        output = ""
        errorMessage = null
        meta = "$label • routing..."

        val job = scope.launch {
            val sb = StringBuilder()
            val lastUiFlushMs = AtomicLong(0L)
            try {
                val res = app.routerEngine.routeChat(
                    messages = listOf(
                        ChatMessage("system", instruction),
                        ChatMessage("user", sourceText)
                    ),
                    onStreamDelta = { delta ->
                        synchronized(sb) { sb.append(delta) }
                        val now = System.currentTimeMillis()
                        if (now - lastUiFlushMs.get() >= 50L) {
                            lastUiFlushMs.set(now)
                            val clean = synchronized(sb) {
                                ReasoningCleaner.split(sb.toString()).answer
                            }
                            scope.launch(Dispatchers.Main.immediate) {
                                output = clean
                                meta = "$label • streaming..."
                            }
                        }
                    },
                    onConnectionOpen = { conn -> activeConnRef.set(conn) }
                )
                output = res.content
                meta = "${res.providerName} • ${res.modelUsed.substringAfterLast('/')} • ${res.latencyMs}ms"
            } catch (_: CancellationException) {
                meta = "Stopped"
            } catch (e: Exception) {
                errorMessage = UpstreamClient.formatReadableError(e.message)
                meta = "Failed"
            } finally {
                activeConnRef.set(null)
                activeJobRef.set(null)
                running = false
            }
        }
        activeJobRef.set(job)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    cancelActiveTask()
                    onDismiss()
                }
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
                accentGlow = if (errorMessage != null) ZenColors.AccentCoral else ZenColors.AccentMint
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
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(ZenColors.AccentMintContainer)
                                    .border(1.dp, ZenColors.AccentMint.copy(alpha = 0.4f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = ZenIcons.Spark,
                                    contentDescription = null,
                                    tint = ZenColors.AccentMint,
                                    modifier = Modifier.size(17.dp)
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

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (running) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(ZenColors.AccentCoralContainer)
                                        .border(1.dp, ZenColors.AccentCoral.copy(alpha = 0.55f), CircleShape)
                                        .tactilePress(confirmHaptic = true) { cancelActiveTask() },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = ZenIcons.Stop,
                                        contentDescription = "Stop",
                                        tint = ZenColors.AccentCoral,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(ZenColors.SurfaceCardHigh)
                                    .border(1.dp, ZenColors.HairlineMid, CircleShape)
                                    .tactilePress {
                                        cancelActiveTask()
                                        onDismiss()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = ZenIcons.Close,
                                    contentDescription = "Close",
                                    tint = ZenColors.TextSecondary,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    }

                    // Horizontally scrollable ergonomic action pills (safe at large system font scales)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val actions = remember {
                            listOf(
                                "Summarize" to "Summarize the text into 3 concise bullet points.",
                                "Fix Grammar" to "Fix grammar and clarity cleanly without changing meaning. Return only the improved text.",
                                "Explain" to "Explain this simply in plain English.",
                                "Translate" to "Translate cleanly into natural English (or Hindi if already English)."
                            )
                        }
                        actions.forEach { (label, prompt) ->
                            val isSelected = activeAction == label
                            Box(
                                modifier = Modifier
                                    .heightIn(min = 44.dp)
                                    .clip(RoundedCornerShape(ConcentricTokens.InnerCardRadius))
                                    .background(
                                        if (isSelected) ZenColors.AccentMintContainer else ZenColors.SurfaceCardHigh
                                    )
                                    .border(
                                        1.dp,
                                        if (isSelected) ZenColors.AccentMint.copy(alpha = 0.55f) else ZenColors.HairlineTop,
                                        RoundedCornerShape(ConcentricTokens.InnerCardRadius)
                                    )
                                    .tactilePress(
                                        enabled = !running && sourceText.isNotBlank(),
                                        confirmHaptic = true
                                    ) { runAction(label, prompt) }
                                    .padding(horizontal = 15.dp, vertical = 11.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    maxLines = 1,
                                    softWrap = false,
                                    style = ZenType.MicroLabel.copy(
                                        color = when {
                                            sourceText.isBlank() -> ZenColors.TextTertiary
                                            isSelected -> ZenColors.AccentMint
                                            else -> ZenColors.TextPrimary
                                        }
                                    )
                                )
                            }
                        }
                    }

                    when {
                        errorMessage != null -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(ConcentricTokens.HeroInnerRadius))
                                    .background(ZenColors.AccentCoralContainer)
                                    .border(1.dp, ZenColors.AccentCoral.copy(alpha = 0.45f), RoundedCornerShape(ConcentricTokens.HeroInnerRadius))
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = errorMessage.orEmpty(),
                                    style = ZenType.Body.copy(color = ZenColors.TextPrimary)
                                )
                                if (activeAction.isNotBlank() && lastInstruction.isNotBlank()) {
                                    Box(
                                        modifier = Modifier
                                            .heightIn(min = 40.dp)
                                            .clip(RoundedCornerShape(ConcentricTokens.ChipRadius))
                                            .background(ZenColors.SurfaceCardHigh)
                                            .border(1.dp, ZenColors.HairlineTop, RoundedCornerShape(ConcentricTokens.ChipRadius))
                                            .tactilePress(confirmHaptic = true) {
                                                runAction(activeAction, lastInstruction)
                                            }
                                            .padding(horizontal = 14.dp, vertical = 9.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = ZenIcons.Refresh,
                                                contentDescription = null,
                                                tint = ZenColors.AccentMint,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = "Retry",
                                                style = ZenType.MicroLabel.copy(color = ZenColors.AccentMint)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        output.isNotBlank() -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = outputMaxHeight)
                                    .clip(RoundedCornerShape(ConcentricTokens.HeroInnerRadius))
                                    .background(ZenColors.SurfaceLowest)
                                    .border(1.dp, ZenColors.HairlineMid, RoundedCornerShape(ConcentricTokens.HeroInnerRadius))
                                    .verticalScroll(rememberScrollState())
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                MarkdownText(markdown = output)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier
                                            .heightIn(min = 40.dp)
                                            .clip(RoundedCornerShape(ConcentricTokens.ChipRadius))
                                            .background(ZenColors.AccentMintContainer)
                                            .border(1.dp, ZenColors.AccentMint.copy(alpha = 0.4f), RoundedCornerShape(ConcentricTokens.ChipRadius))
                                            .tactilePress(confirmHaptic = true) {
                                                clipboard.setText(AnnotatedString(output))
                                                Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                                            }
                                            .padding(horizontal = 14.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = ZenIcons.Copy,
                                            contentDescription = null,
                                            tint = ZenColors.AccentMint,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = "Copy Result",
                                            style = ZenType.MicroLabel.copy(color = ZenColors.AccentMint)
                                        )
                                    }

                                    if (canReplace && !running) {
                                        Row(
                                            modifier = Modifier
                                                .heightIn(min = 40.dp)
                                                .clip(RoundedCornerShape(ConcentricTokens.ChipRadius))
                                                .background(ZenExtendedColors.AccentBlueContainer)
                                                .border(1.dp, ZenColors.AccentBlue.copy(alpha = 0.45f), RoundedCornerShape(ConcentricTokens.ChipRadius))
                                                .tactilePress(confirmHaptic = true) { onReplace(output) }
                                                .padding(horizontal = 14.dp, vertical = 9.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = ZenExtendedIcons.Replace,
                                                contentDescription = null,
                                                tint = ZenColors.AccentBlue,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = "Replace",
                                                style = ZenType.MicroLabel.copy(color = ZenColors.AccentBlue)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        else -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(ConcentricTokens.HeroInnerRadius))
                                    .background(ZenColors.SurfaceLowest)
                                    .border(1.dp, ZenColors.HairlineMid, RoundedCornerShape(ConcentricTokens.HeroInnerRadius))
                                    .padding(14.dp)
                            ) {
                                Text(
                                    text = if (sourceText.isBlank()) {
                                        "No text was passed by the calling app. Select a sentence or paragraph and tap Ask ZenRoute AI."
                                    } else {
                                        "\"${sourceText.take(150)}${if (sourceText.length > 150) "..." else ""}\""
                                    },
                                    style = ZenType.Body
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
