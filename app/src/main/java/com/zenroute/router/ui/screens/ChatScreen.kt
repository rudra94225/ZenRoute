package com.zenroute.router.ui.screens

import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zenroute.router.ZenRouteApp
import com.zenroute.router.core.ChatFileParser
import com.zenroute.router.core.ChatHistoryStore
import com.zenroute.router.core.ChatMessage
import com.zenroute.router.core.ChatSegment
import com.zenroute.router.core.ChatSession
import com.zenroute.router.core.ExtractedFile
import com.zenroute.router.core.FileExportHelper
import com.zenroute.router.core.PickedAttachment
import com.zenroute.router.core.ProviderSpec
import com.zenroute.router.core.SavedChatMessage
import com.zenroute.router.ui.components.ExpressiveSurface
import com.zenroute.router.ui.components.ModelPickerDialog
import com.zenroute.router.ui.theme.ConcentricTokens
import com.zenroute.router.ui.theme.ZenColors
import com.zenroute.router.ui.theme.ZenIcons
import com.zenroute.router.ui.theme.ZenType
import com.zenroute.router.ui.theme.tactilePress
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference

private const val PLAYGROUND_SYSTEM_PROMPT =
    "You are a helpful AI assistant inside ZenRoute on Android. " +
        "Whenever the user asks for code or any downloadable file (.py, .txt, .md, .html, .json, .csv, .java, .kt, or multi-file .zip), " +
        "ALWAYS format each file as a normal Markdown fenced code block with the filename on the fence line like ```python:example.py or ```txt:notes.txt. " +
        "NEVER generate data:text/plain or percent-encoded download URLs — the app automatically converts every fenced code block into a real downloadable file and .zip bundle."

@Composable
fun ChatScreen(app: ZenRouteApp) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val settings by app.appPrefs.settings.collectAsState()
    val providerStates by app.cooldownManager.states.collectAsState()
    val savedSessions by app.chatHistoryStore.sessions.collectAsState()

    val connectedStates = providerStates.filter { it.hasKey }
    val activeState = connectedStates.firstOrNull { it.spec.id == settings.selectedProviderId }
        ?: connectedStates.firstOrNull()
    val activeModel = if (activeState != null) {
        val allowed = activeState.availableModels.filterNot {
            app.appPrefs.isModelBlocked(activeState.spec.id, it)
        }
        settings.selectedModelId.takeIf { it.isNotBlank() && it in allowed }
            ?: allowed.firstOrNull().orEmpty()
    } else ""

    val connectedIds = connectedStates.map { it.spec.id }.toSet()
    val validFavorites = settings.favorites.filter {
        it.providerId in connectedIds && !app.appPrefs.isModelBlocked(it.providerId, it.modelId)
    }

    var pickerProvider by remember { mutableStateOf<ProviderSpec?>(null) }
    var showHistoryDialog by remember { mutableStateOf(false) }

    // Persistent conversation state
    var sessionId by remember { mutableStateOf(savedSessions.firstOrNull()?.id ?: UUID.randomUUID().toString()) }
    var sessionCreatedAt by remember { mutableLongStateOf(savedSessions.firstOrNull()?.createdAtMs ?: System.currentTimeMillis()) }
    val bubbles = remember {
        mutableStateListOf<SavedChatMessage>().apply {
            savedSessions.firstOrNull()?.messages?.let { addAll(it) }
        }
    }

    var draft by remember { mutableStateOf("") }
    var pendingAttachment by remember { mutableStateOf<PickedAttachment?>(null) }
    var isSending by remember { mutableStateOf(false) }
    var activeJob by remember { mutableStateOf<Job?>(null) }
    val activeConnRef = remember { AtomicReference<HttpURLConnection?>(null) }
    val listState = rememberLazyListState()

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                val parsed = FileExportHelper.readPickedAttachment(context, uri)
                withContext(Dispatchers.Main) {
                    if (parsed != null) {
                        pendingAttachment = parsed
                        Toast.makeText(context, "Attached ${parsed.displayName}", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "Could not read selected file", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    fun persistCurrentChat() {
        if (bubbles.isEmpty()) return
        val firstUser = bubbles.firstOrNull { it.role == "user" }?.content.orEmpty()
        app.chatHistoryStore.upsertSession(
            ChatSession(
                id = sessionId,
                title = ChatHistoryStore.buildTitle(firstUser),
                createdAtMs = sessionCreatedAt,
                updatedAtMs = System.currentTimeMillis(),
                providerId = activeState?.spec?.id.orEmpty(),
                modelId = activeModel,
                messages = bubbles.toList()
            )
        )
    }

    fun killActiveTask() {
        // Immediately disconnect active HTTP socket on IO thread so readLine() unblocks in milliseconds
        val conn = activeConnRef.getAndSet(null)
        if (conn != null) {
            scope.launch(Dispatchers.IO) { runCatching { conn.disconnect() } }
        }
        activeJob?.cancel()
        activeJob = null
        isSending = false
        val lastIdx = bubbles.lastIndex
        if (lastIdx >= 0 && bubbles[lastIdx].role == "assistant") {
            val cur = bubbles[lastIdx]
            if (cur.meta == "Routing..." || cur.meta == "Streaming...") {
                bubbles[lastIdx] = cur.copy(
                    content = cur.content.ifBlank { "Task stopped by user. Switch provider or model and try again." },
                    meta = "Stopped by user"
                )
                persistCurrentChat()
            }
        }
        Toast.makeText(context, "Stopped task — ready to switch AI", Toast.LENGTH_SHORT).show()
    }

    fun startNewChat() {
        if (isSending) killActiveTask()
        sessionId = UUID.randomUUID().toString()
        sessionCreatedAt = System.currentTimeMillis()
        bubbles.clear()
        pendingAttachment = null
    }

    fun loadSession(session: ChatSession) {
        if (isSending) killActiveTask()
        sessionId = session.id
        sessionCreatedAt = session.createdAtMs
        bubbles.clear()
        bubbles.addAll(session.messages)
        if (session.providerId.isNotBlank() && session.modelId.isNotBlank() &&
            !app.appPrefs.isModelBlocked(session.providerId, session.modelId)
        ) {
            app.appPrefs.setActiveSelection(session.providerId, session.modelId)
        }
        showHistoryDialog = false
    }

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
        // Header + History / New Chat + Provider & Model Switcher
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "LIVE PROVIDER & MODEL CHAT",
                        style = ZenType.MicroLabel.copy(color = ZenColors.AccentMint)
                    )
                    Text(text = "Playground", style = ZenType.DisplayHero)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Chat History Button
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(ConcentricTokens.ChipRadius))
                            .background(ZenColors.SurfaceCard)
                            .border(1.dp, ZenColors.HairlineTop, RoundedCornerShape(ConcentricTokens.ChipRadius))
                            .tactilePress { showHistoryDialog = true }
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = ZenIcons.History,
                                contentDescription = "Chat History",
                                tint = ZenColors.TextPrimary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "Chats (${savedSessions.size})",
                                style = ZenType.MicroLabel.copy(color = ZenColors.TextPrimary)
                            )
                        }
                    }

                    // New Chat Button
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(ConcentricTokens.ChipRadius))
                            .background(ZenColors.AccentMint)
                            .tactilePress(confirmHaptic = true) { startNewChat() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = ZenIcons.Plus,
                            contentDescription = "New Chat",
                            tint = ZenColors.VoidBlack,
                            modifier = Modifier.size(16.dp)
                        )
                    }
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
                                    val firstAllowed = st.availableModels.firstOrNull {
                                        !app.appPrefs.isModelBlocked(st.spec.id, it)
                                    }.orEmpty()
                                    app.appPrefs.setActiveSelection(st.spec.id, firstAllowed)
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

        // Messages List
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
                            Text("Files, Images, History & Instant Stop", style = ZenType.CardTitle)
                            Text(
                                "• Attach .txt, .md, .py, .zip, or images with the clip icon.\n" +
                                    "• Any code or file returned by AI becomes a 1-tap Downloadable Card (plus .zip bundle for multi-file answers).\n" +
                                    "• Tap the red Stop button anytime if an AI hangs, then switch provider immediately.\n" +
                                    "• All chats save automatically under Chats.",
                                style = ZenType.Body
                            )
                        }
                    }
                }
            }

            items(bubbles, key = { it.id }) { bubble ->
                val isUser = bubble.role == "user"
                val parsed = remember(bubble.content, isUser) {
                    if (isUser) null else ChatFileParser.parse(bubble.content)
                }

                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = if (isUser) Alignment.CenterEnd else Alignment.CenterStart
                ) {
                    ExpressiveSurface(
                        modifier = Modifier.fillMaxWidth(0.94f),
                        cornerRadius = 22.dp,
                        contentPadding = 14.dp,
                        containerColor = if (isUser) ZenColors.SurfaceCardHigh else ZenColors.SurfaceCard,
                        accentGlow = if (isUser) ZenColors.AccentMint else null
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (isUser && bubble.attachmentSummary.isNotBlank()) {
                                Text(
                                    text = "📎 ${bubble.attachmentSummary}",
                                    style = ZenType.MicroLabel.copy(color = ZenColors.AccentBlue)
                                )
                            }

                            if (isUser || parsed == null) {
                                Text(
                                    text = bubble.content.ifBlank { "..." },
                                    style = ZenType.Body.copy(color = ZenColors.TextPrimary)
                                )
                            } else {
                                parsed.segments.forEach { seg ->
                                    when (seg) {
                                        is ChatSegment.TextBlock -> {
                                            Text(
                                                text = seg.text,
                                                style = ZenType.Body.copy(color = ZenColors.TextPrimary)
                                            )
                                        }
                                        is ChatSegment.FileBlock -> {
                                            DownloadableFileCard(
                                                file = seg.file,
                                                onCopy = {
                                                    seg.file.textPreview?.let {
                                                        clipboard.setText(AnnotatedString(it))
                                                        Toast.makeText(context, "Copied ${seg.file.filename}", Toast.LENGTH_SHORT).show()
                                                    }
                                                },
                                                onDownload = {
                                                    val res = FileExportHelper.saveToDownloads(
                                                        context,
                                                        seg.file.filename,
                                                        seg.file.mimeType,
                                                        seg.file.bytes
                                                    )
                                                    Toast.makeText(
                                                        context,
                                                        res.fold(
                                                            onSuccess = { "Saved: $it" },
                                                            onFailure = { it.message ?: "Save failed" }
                                                        ),
                                                        Toast.LENGTH_LONG
                                                    ).show()
                                                },
                                                onShare = {
                                                    FileExportHelper.shareFile(
                                                        context,
                                                        seg.file.filename,
                                                        seg.file.mimeType,
                                                        seg.file.bytes
                                                    )
                                                }
                                            )
                                        }
                                    }
                                }

                                // Multi-file 1-tap ZIP download button
                                if (parsed.files.size >= 2) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(ConcentricTokens.InnerCardRadius))
                                            .background(ZenColors.AccentMintContainer)
                                            .border(
                                                1.dp,
                                                ZenColors.AccentMint.copy(alpha = 0.45f),
                                                RoundedCornerShape(ConcentricTokens.InnerCardRadius)
                                            )
                                            .tactilePress(confirmHaptic = true) {
                                                val zipBytes = FileExportHelper.bundleAsZip(parsed.files)
                                                val zipName = "zenroute_bundle_${System.currentTimeMillis() % 10000}.zip"
                                                val res = FileExportHelper.saveToDownloads(
                                                    context,
                                                    zipName,
                                                    "application/zip",
                                                    zipBytes
                                                )
                                                Toast.makeText(
                                                    context,
                                                    res.fold(
                                                        onSuccess = { "Saved ZIP: $it" },
                                                        onFailure = { it.message ?: "ZIP failed" }
                                                    ),
                                                    Toast.LENGTH_LONG
                                                ).show()
                                            }
                                            .padding(vertical = 9.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "Download All ${parsed.files.size} Files as .ZIP",
                                            style = ZenType.MicroLabel.copy(color = ZenColors.AccentMint)
                                        )
                                    }
                                }
                            }

                            if (!isUser && bubble.meta.isNotBlank()) {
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
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = ".txt",
                                            style = ZenType.MicroLabel.copy(color = ZenColors.AccentBlue),
                                            modifier = Modifier.tactilePress {
                                                val name = "zenroute_reply_${bubble.id % 10000}.txt"
                                                val res = FileExportHelper.saveToDownloads(
                                                    context, name, "text/plain", bubble.content.toByteArray(Charsets.UTF_8)
                                                )
                                                Toast.makeText(
                                                    context,
                                                    res.fold({ "Saved $it" }, { it.message ?: "Failed" }),
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        )
                                        Text(
                                            text = ".md",
                                            style = ZenType.MicroLabel.copy(color = ZenColors.AccentMint),
                                            modifier = Modifier.tactilePress {
                                                val name = "zenroute_reply_${bubble.id % 10000}.md"
                                                val res = FileExportHelper.saveToDownloads(
                                                    context, name, "text/markdown", bubble.content.toByteArray(Charsets.UTF_8)
                                                )
                                                Toast.makeText(
                                                    context,
                                                    res.fold({ "Saved $it" }, { it.message ?: "Failed" }),
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        )
                                        Icon(
                                            imageVector = ZenIcons.Copy,
                                            contentDescription = "Copy",
                                            tint = ZenColors.TextSecondary,
                                            modifier = Modifier
                                                .size(15.dp)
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
        }

        // Active Task Running Indicator with 1-Tap Kill Banner
        if (isSending) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = ConcentricTokens.ScreenHorizontalPad, vertical = 4.dp)
                    .clip(RoundedCornerShape(ConcentricTokens.InnerCardRadius))
                    .background(ZenColors.AccentCoral.copy(alpha = 0.14f))
                    .border(1.dp, ZenColors.AccentCoral.copy(alpha = 0.45f), RoundedCornerShape(ConcentricTokens.InnerCardRadius))
                    .tactilePress(confirmHaptic = true) { killActiveTask() }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Waiting on ${activeState?.spec?.name ?: "AI"}...",
                    style = ZenType.MonoBadge.copy(color = ZenColors.TextPrimary)
                )
                Text(
                    text = "STOP & SWITCH",
                    style = ZenType.MicroLabel.copy(color = ZenColors.AccentCoral)
                )
            }
        }

        // Pending Attachment Chip
        pendingAttachment?.let { att ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = ConcentricTokens.ScreenHorizontalPad, vertical = 4.dp)
                    .clip(RoundedCornerShape(ConcentricTokens.InnerCardRadius))
                    .background(ZenColors.SurfaceCardHigh)
                    .border(1.dp, ZenColors.AccentBlue.copy(alpha = 0.45f), RoundedCornerShape(ConcentricTokens.InnerCardRadius))
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "📎 ${att.displayName} (${FileExportHelper.formatBytes(att.sizeBytes)})",
                    style = ZenType.MonoBadge.copy(color = ZenColors.AccentBlue),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "Remove",
                    style = ZenType.MicroLabel.copy(color = ZenColors.AccentCoral),
                    modifier = Modifier.tactilePress { pendingAttachment = null }
                )
            }
        }

        // Input Composer (Attach + TextField + Send OR Kill/Stop Button)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = ConcentricTokens.ScreenHorizontalPad, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(ZenColors.SurfaceCard)
                    .border(1.dp, ZenColors.HairlineTop, RoundedCornerShape(16.dp))
                    .tactilePress(enabled = !isSending) {
                        filePickerLauncher.launch(arrayOf("*/*"))
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = ZenIcons.Attach,
                    contentDescription = "Attach File or Image",
                    tint = if (pendingAttachment != null) ZenColors.AccentBlue else ZenColors.TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }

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

            // Send Button OR Instant Stop/Kill Task Button while running
            if (isSending) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(ZenColors.AccentCoral)
                        .tactilePress(confirmHaptic = true) { killActiveTask() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = ZenIcons.Stop,
                        contentDescription = "Stop Task",
                        tint = ZenColors.VoidBlack,
                        modifier = Modifier.size(20.dp)
                    )
                }
            } else {
                val canSend = draft.isNotBlank() || pendingAttachment != null
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (canSend) ZenColors.AccentMint else ZenColors.SurfaceCardHigh)
                        .tactilePress(enabled = canSend, confirmHaptic = true) {
                            val promptText = draft.trim()
                            val attached = pendingAttachment
                            draft = ""
                            pendingAttachment = null
                            isSending = true

                            val displayContent = promptText.ifBlank {
                                if (attached?.isImage == true) "Analyze this image." else "Analyze this file."
                            }
                            val userBubble = SavedChatMessage(
                                id = System.nanoTime(),
                                role = "user",
                                content = displayContent,
                                attachmentSummary = attached?.displayName.orEmpty()
                            )
                            val replyId = System.nanoTime() + 1L
                            bubbles.add(userBubble)
                            bubbles.add(SavedChatMessage(replyId, "assistant", "", "Routing..."))
                            persistCurrentChat()

                            // Build API message history including system file-format guidance & attachment payload
                            val apiMessages = ArrayList<ChatMessage>()
                            apiMessages.add(ChatMessage("system", PLAYGROUND_SYSTEM_PROMPT))
                            val prior = bubbles.filter { it.id != replyId && it.id != userBubble.id }.takeLast(12)
                            prior.forEach { apiMessages.add(ChatMessage(it.role, it.content)) }

                            val finalUserText = buildString {
                                append(displayContent)
                                if (attached != null && !attached.isImage && !attached.textContent.isNullOrBlank()) {
                                    append("\n\n")
                                    append(attached.textContent)
                                }
                            }
                            apiMessages.add(
                                ChatMessage(
                                    role = "user",
                                    content = finalUserText,
                                    imageBase64 = if (attached?.isImage == true) attached.imageBase64 else null,
                                    imageMimeType = if (attached?.isImage == true) attached.mimeType else null
                                )
                            )

                            val targetProvider = activeState?.spec?.id
                            val targetModel = activeModel

                            activeJob = scope.launch {
                                try {
                                    val sb = StringBuilder()
                                    val res = app.routerEngine.routeChat(
                                        requestedModel = targetModel,
                                        preferredProviderId = targetProvider,
                                        messages = apiMessages,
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
                                        },
                                        onConnectionOpen = { conn -> activeConnRef.set(conn) }
                                    )
                                    val idx = bubbles.indexOfFirst { it.id == replyId }
                                    if (idx >= 0) {
                                        val failoverTag = if (res.failoverCount > 0) " • failover x${res.failoverCount}" else ""
                                        bubbles[idx] = bubbles[idx].copy(
                                            content = res.content,
                                            meta = "${res.providerName} • ${res.modelUsed.substringAfterLast('/')} • ${res.latencyMs}ms$failoverTag"
                                        )
                                    }
                                    persistCurrentChat()
                                } catch (_: CancellationException) {
                                    // Handled cleanly by killActiveTask()
                                } catch (e: Exception) {
                                    val idx = bubbles.indexOfFirst { it.id == replyId }
                                    if (idx >= 0) {
                                        bubbles[idx] = bubbles[idx].copy(
                                            content = e.message ?: "Request failed",
                                            meta = "Error"
                                        )
                                    }
                                    persistCurrentChat()
                                } finally {
                                    activeConnRef.set(null)
                                    isSending = false
                                    activeJob = null
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = ZenIcons.Send,
                        contentDescription = "Send",
                        tint = if (canSend) ZenColors.VoidBlack else ZenColors.TextTertiary,
                        modifier = Modifier.size(20.dp)
                    )
                }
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

    // Persistent Chat History Dialog
    if (showHistoryDialog) {
        val dateFmt = remember { SimpleDateFormat("dd MMM • HH:mm", Locale.getDefault()) }
        AlertDialog(
            onDismissRequest = { showHistoryDialog = false },
            containerColor = ZenColors.SurfaceCardHigh,
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Chat History", style = ZenType.SectionTitle)
                    Text(
                        text = "+ New Chat",
                        style = ZenType.MicroLabel.copy(color = ZenColors.AccentMint),
                        modifier = Modifier.tactilePress {
                            startNewChat()
                            showHistoryDialog = false
                        }
                    )
                }
            },
            text = {
                if (savedSessions.isEmpty()) {
                    Text("No saved conversations yet. Start chatting and your history will appear here.", style = ZenType.Body)
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(savedSessions, key = { it.id }) { sess ->
                            val isCurrent = sess.id == sessionId
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(ConcentricTokens.InnerCardRadius))
                                    .background(
                                        if (isCurrent) ZenColors.AccentMintContainer else ZenColors.SurfaceLowest
                                    )
                                    .border(
                                        1.dp,
                                        if (isCurrent) ZenColors.AccentMint.copy(alpha = 0.5f) else ZenColors.HairlineMid,
                                        RoundedCornerShape(ConcentricTokens.InnerCardRadius)
                                    )
                                    .tactilePress { loadSession(sess) }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = sess.title,
                                        style = ZenType.CardTitle.copy(
                                            color = if (isCurrent) ZenColors.AccentMint else ZenColors.TextPrimary
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${sess.messages.size} msgs • ${dateFmt.format(Date(sess.updatedAtMs))}",
                                        style = ZenType.MicroLabel.copy(color = ZenColors.TextTertiary)
                                    )
                                }
                                Icon(
                                    imageVector = ZenIcons.Trash,
                                    contentDescription = "Delete Chat",
                                    tint = ZenColors.AccentCoral,
                                    modifier = Modifier
                                        .size(18.dp)
                                        .tactilePress {
                                            app.chatHistoryStore.deleteSession(sess.id)
                                            if (sess.id == sessionId) startNewChat()
                                        }
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showHistoryDialog = false }) {
                    Text("Close", color = ZenColors.AccentMint)
                }
            }
        )
    }
}

@Composable
private fun DownloadableFileCard(
    file: ExtractedFile,
    onCopy: () -> Unit,
    onDownload: () -> Unit,
    onShare: () -> Unit
) {
    val bitmap = remember(file.bytes, file.isImage) {
        if (file.isImage) runCatching {
            BitmapFactory.decodeByteArray(file.bytes, 0, file.bytes.size)?.asImageBitmap()
        }.getOrNull() else null
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ConcentricTokens.InnerCardRadius))
            .background(ZenColors.SurfaceLowest)
            .border(1.dp, ZenColors.HairlineTop, RoundedCornerShape(ConcentricTokens.InnerCardRadius))
            .padding(11.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = file.filename,
                    style = ZenType.MonoBadge.copy(color = ZenColors.AccentMint),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${file.extension.uppercase()} • ${FileExportHelper.formatBytes(file.bytes.size)}",
                    style = ZenType.MicroLabel.copy(color = ZenColors.TextTertiary)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (!file.isImage) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(ZenColors.SurfaceCardHigh)
                            .tactilePress(onClick = onCopy),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(ZenIcons.Copy, contentDescription = "Copy Code", tint = ZenColors.TextPrimary, modifier = Modifier.size(15.dp))
                    }
                }
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(ZenColors.SurfaceCardHigh)
                        .tactilePress(onClick = onShare),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(ZenIcons.Share, contentDescription = "Share File", tint = ZenColors.AccentBlue, modifier = Modifier.size(15.dp))
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(9.dp))
                        .background(ZenColors.AccentMint)
                        .tactilePress(confirmHaptic = true, onClick = onDownload)
                        .padding(horizontal = 9.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(ZenIcons.Download, contentDescription = "Save", tint = ZenColors.VoidBlack, modifier = Modifier.size(14.dp))
                        Text("Save", style = ZenType.MicroLabel.copy(color = ZenColors.VoidBlack))
                    }
                }
            }
        }

        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = file.filename,
                contentScale = ContentScale.FillWidth,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 220.dp)
                    .clip(RoundedCornerShape(10.dp))
            )
        } else if (!file.textPreview.isNullOrBlank()) {
            val previewLines = remember(file.textPreview) {
                val lines = file.textPreview.lines()
                if (lines.size > 14) lines.take(14).joinToString("\n") + "\n... (${lines.size - 14} more lines — tap Save)"
                else file.textPreview
            }
            Text(
                text = previewLines,
                style = ZenType.MonoBadge.copy(color = ZenColors.TextSecondary),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(ZenColors.VoidBlack)
                    .padding(9.dp)
            )
        }
    }
}
