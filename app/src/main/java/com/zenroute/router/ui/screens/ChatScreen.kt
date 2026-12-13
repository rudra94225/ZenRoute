package com.zenroute.router.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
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
import com.zenroute.router.ZenRouteApp
import com.zenroute.router.core.ChatMessage
import com.zenroute.router.ui.components.ExpressiveSurface
import com.zenroute.router.ui.theme.ConcentricTokens
import com.zenroute.router.ui.theme.ZenColors
import com.zenroute.router.ui.theme.ZenIcons
import com.zenroute.router.ui.theme.ZenType
import com.zenroute.router.ui.theme.tactilePress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

private data class UiChatBubble(
    val id: Long,
    val role: String,
    val content: String,
    val meta: String = ""
)

@Composable
fun ChatScreen(app: ZenRouteApp) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val settings by app.appPrefs.settings.collectAsState()

    var selectedModel by remember(settings.defaultVirtualModel) {
        mutableStateOf(settings.defaultVirtualModel)
    }
    var draft by remember { mutableStateOf("") }
    var isSending by remember { mutableStateOf(false) }
    val bubbles = remember { mutableStateListOf<UiChatBubble>() }
    val listState = rememberLazyListState()

    LaunchedEffect(bubbles.size) {
        if (bubbles.isNotEmpty()) {
            listState.animateScrollToItem(bubbles.lastIndex)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ZenColors.VoidBlack)
            .statusBarsPadding()
            .imePadding()
            .padding(bottom = 96.dp)
    ) {
        // Header + Profile selector chips
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = ConcentricTokens.ScreenHorizontalPad, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "DIRECT FAILOVER PLAYGROUND",
                        style = ZenType.MicroLabel.copy(color = ZenColors.AccentMint)
                    )
                    Text(text = "Playground", style = ZenType.DisplayHero)
                }
                if (bubbles.isNotEmpty()) {
                    Text(
                        text = "Clear",
                        style = ZenType.MicroLabel.copy(color = ZenColors.TextSecondary),
                        modifier = Modifier
                            .tactilePress { bubbles.clear() }
                            .padding(8.dp)
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("auto-fast", "auto-smart", "auto-code").forEach { profile ->
                    val active = selectedModel == profile
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(ConcentricTokens.ChipRadius))
                            .background(if (active) ZenColors.AccentMintContainer else ZenColors.SurfaceCard)
                            .border(
                                1.dp,
                                if (active) ZenColors.AccentMint.copy(alpha = 0.45f) else ZenColors.HairlineMid,
                                RoundedCornerShape(ConcentricTokens.ChipRadius)
                            )
                            .tactilePress { selectedModel = profile }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = profile,
                            style = ZenType.MonoBadge.copy(
                                color = if (active) ZenColors.AccentMint else ZenColors.TextSecondary
                            )
                        )
                    }
                }
            }
        }

        // Messages
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(
                horizontal = ConcentricTokens.ScreenHorizontalPad,
                vertical = 8.dp
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (bubbles.isEmpty()) {
                item {
                    ExpressiveSurface(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Test automatic failover live", style = ZenType.CardTitle)
                            Text(
                                "Send a prompt below. ZenRoute streams from your fastest healthy free key and automatically switches if a 429 rate limit triggers.",
                                style = ZenType.Body
                            )
                        }
                    }
                }
            }

            items(bubbles, key = { it.id }) { bubble ->
                val isUser = bubble.role == "user"
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = if (isUser) Alignment.CenterEnd else Alignment.CenterStart
                ) {
                    ExpressiveSurface(
                        modifier = Modifier.fillMaxWidth(0.92f),
                        cornerRadius = 22.dp,
                        contentPadding = 14.dp,
                        containerColor = if (isUser) ZenColors.SurfaceCardHigh else ZenColors.SurfaceCard,
                        accentGlow = if (isUser) ZenColors.AccentMint else null
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = bubble.content.ifBlank { "..." },
                                style = ZenType.Body.copy(color = ZenColors.TextPrimary)
                            )
                            if (bubble.meta.isNotBlank()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(text = bubble.meta, style = ZenType.MonoBadge)
                                    Icon(
                                        imageVector = ZenIcons.Copy,
                                        contentDescription = "Copy",
                                        tint = ZenColors.TextSecondary,
                                        modifier = Modifier
                                            .size(16.dp)
                                            .tactilePress {
                                                clipboard.setText(AnnotatedString(bubble.content))
                                                Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                                            }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Input Composer
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = ConcentricTokens.ScreenHorizontalPad, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                placeholder = { Text("Ask anything via $selectedModel...", style = ZenType.Body) },
                maxLines = 4,
                shape = RoundedCornerShape(22.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ZenColors.AccentMint,
                    unfocusedBorderColor = ZenColors.HairlineMid,
                    focusedTextColor = ZenColors.TextPrimary,
                    unfocusedTextColor = ZenColors.TextPrimary,
                    focusedContainerColor = ZenColors.SurfaceCard,
                    unfocusedContainerColor = ZenColors.SurfaceCard
                ),
                modifier = Modifier.weight(1f)
            )

            Box(
                modifier = Modifier
                    .size(50.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(if (!isSending && draft.isNotBlank()) ZenColors.AccentMint else ZenColors.SurfaceCardHigh)
                    .tactilePress(enabled = !isSending && draft.isNotBlank(), confirmHaptic = true) {
                        val promptText = draft.trim()
                        draft = ""
                        isSending = true
                        val userBubble = UiChatBubble(System.nanoTime(), "user", promptText)
                        val replyId = System.nanoTime() + 1L
                        bubbles.add(userBubble)
                        bubbles.add(UiChatBubble(replyId, "assistant", "", "Routing..."))

                        val history = bubbles
                            .filter { it.id != replyId }
                            .takeLast(12)
                            .map { ChatMessage(it.role, it.content) }

                        scope.launch {
                            try {
                                val sb = StringBuilder()
                                val res = app.routerEngine.routeChat(
                                    requestedModel = selectedModel,
                                    messages = history,
                                    onStreamDelta = { delta ->
                                        val latest = synchronized(sb) {
                                            sb.append(delta)
                                            sb.toString()
                                        }
                                        scope.launch(Dispatchers.Main.immediate) {
                                            val idx = bubbles.indexOfFirst { it.id == replyId }
                                            if (idx >= 0) {
                                                bubbles[idx] = bubbles[idx].copy(
                                                    content = latest,
                                                    meta = "Streaming..."
                                                )
                                            }
                                        }
                                    }
                                )
                                val idx = bubbles.indexOfFirst { it.id == replyId }
                                if (idx >= 0) {
                                    val failoverTag = if (res.failoverCount > 0) " • failover x${res.failoverCount}" else ""
                                    bubbles[idx] = bubbles[idx].copy(
                                        content = res.content,
                                        meta = "${res.providerName} • ${res.latencyMs}ms$failoverTag"
                                    )
                                }
                            } catch (e: Exception) {
                                val idx = bubbles.indexOfFirst { it.id == replyId }
                                if (idx >= 0) {
                                    bubbles[idx] = bubbles[idx].copy(
                                        content = e.message ?: "Request failed",
                                        meta = "Error"
                                    )
                                }
                            } finally {
                                isSending = false
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = ZenIcons.Send,
                    contentDescription = "Send",
                    tint = if (!isSending && draft.isNotBlank()) ZenColors.VoidBlack else ZenColors.TextTertiary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
