package com.zenroute.router.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zenroute.router.ZenRouteApp
import com.zenroute.router.core.ChatMessage
import com.zenroute.router.core.ProviderSpec
import com.zenroute.router.ui.components.ExpressiveSurface
import com.zenroute.router.ui.components.ModelPickerDialog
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
    val providerStates by app.cooldownManager.states.collectAsState()

    val connectedStates = providerStates.filter { it.hasKey }
    val activeState = connectedStates.firstOrNull { it.spec.id == settings.selectedProviderId }
        ?: connectedStates.firstOrNull()
    val activeModel = if (activeState != null) {
        settings.selectedModelId.takeIf { it.isNotBlank() && it in activeState.availableModels }
            ?: activeState.availableModels.firstOrNull().orEmpty()
    } else ""

    val connectedIds = connectedStates.map { it.spec.id }.toSet()
    val validFavorites = settings.favorites.filter { it.providerId in connectedIds }

    var pickerProvider by remember { mutableStateOf<ProviderSpec?>(null) }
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
        // Header + Direct Provider & Model Controls + Favorites
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = ConcentricTokens.ScreenHorizontalPad, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "LIVE PROVIDER & MODEL CHAT",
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

            // Favorites Quick-Switch Strip
            if (validFavorites.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    validFavorites.forEach { fav ->
                        val isCurrent = activeState?.spec?.id == fav.providerId && activeModel == fav.modelId
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(ConcentricTokens.ChipRadius))
                                .background(
                                    if (isCurrent) ZenColors.AccentAmber.copy(alpha = 0.2f)
                                    else ZenColors.SurfaceCard
                                )
                                .border(
                                    1.dp,
                                    if (isCurrent) ZenColors.AccentAmber.copy(alpha = 0.6f)
                                    else ZenColors.HairlineMid,
                                    RoundedCornerShape(ConcentricTokens.ChipRadius)
                                )
                                .tactilePress {
                                    app.appPrefs.setActiveSelection(fav.providerId, fav.modelId)
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = ZenIcons.StarFilled,
                                contentDescription = null,
                                tint = ZenColors.AccentAmber,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = fav.modelId.substringAfterLast('/'),
                                style = ZenType.MonoBadge.copy(
                                    color = if (isCurrent) ZenColors.AccentAmber else ZenColors.TextPrimary
                                ),
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Connected Providers Row
            if (connectedStates.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    connectedStates.forEach { st ->
                        val active = activeState?.spec?.id == st.spec.id
                        val accent = Color(st.spec.accentHex)
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(ConcentricTokens.ChipRadius))
                                .background(if (active) accent.copy(alpha = 0.18f) else ZenColors.SurfaceCard)
                                .border(
                                    1.dp,
                                    if (active) accent.copy(alpha = 0.55f) else ZenColors.HairlineMid,
                                    RoundedCornerShape(ConcentricTokens.ChipRadius)
                                )
                                .tactilePress {
                                    app.appPrefs.setActiveSelection(
                                        st.spec.id,
                                        st.availableModels.firstOrNull().orEmpty()
                                    )
                                }
                                .padding(horizontal = 11.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(accent)
                            )
                            Text(
                                text = st.spec.name,
                                style = ZenType.MicroLabel.copy(
                                    color = if (active) ZenColors.TextPrimary else ZenColors.TextSecondary
                                )
                            )
                        }
                    }
                }

                // Tappable Model Picker Pill for Current Provider
                if (activeState != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(ConcentricTokens.InnerCardRadius))
                            .background(ZenColors.SurfaceCard)
                            .border(
                                1.dp,
                                ZenColors.HairlineTop,
                                RoundedCornerShape(ConcentricTokens.InnerCardRadius)
                            )
                            .tactilePress { pickerProvider = activeState.spec }
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${activeState.spec.name} / ${activeModel.ifBlank { "Pick model" }}",
                            style = ZenType.MonoBadge.copy(color = ZenColors.AccentMint),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = ZenIcons.ChevronDown,
                            contentDescription = "Switch Model",
                            tint = ZenColors.TextSecondary,
                            modifier = Modifier.size(16.dp)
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
                            Text("Pick any provider & live model", style = ZenType.CardTitle)
                            Text(
                                "Switch providers above, tap the model bar to choose or star favorites (max 2 per provider), and chat directly—no need to turn on START :8080.",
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
                                    Text(
                                        text = bubble.meta,
                                        style = ZenType.MonoBadge,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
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
                placeholder = {
                    Text(
                        if (activeModel.isNotBlank()) "Ask ${activeModel.substringAfterLast('/')}..."
                        else "Add a free API key in Keys first...",
                        style = ZenType.Body,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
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

                        val targetProvider = activeState?.spec?.id
                        val targetModel = activeModel

                        scope.launch {
                            try {
                                val sb = StringBuilder()
                                val res = app.routerEngine.routeChat(
                                    requestedModel = targetModel,
                                    preferredProviderId = targetProvider,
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
                                        meta = "${res.providerName} • ${res.modelUsed.substringAfterLast('/')} • ${res.latencyMs}ms$failoverTag"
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

    pickerProvider?.let { prov ->
        val currentSel = if (settings.selectedProviderId == prov.id) settings.selectedModelId else ""
        ModelPickerDialog(
            app = app,
            provider = prov,
            selectedModelId = currentSel,
            onSelectModel = { modelId ->
                app.appPrefs.setActiveSelection(prov.id, modelId)
            },
            onDismiss = { pickerProvider = null }
        )
    }
}
