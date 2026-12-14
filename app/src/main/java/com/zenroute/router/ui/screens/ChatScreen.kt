package com.zenroute.router.ui.screens

import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.zenroute.router.core.ReasoningCleaner
import com.zenroute.router.core.SavedChatMessage
import com.zenroute.router.ui.components.MarkdownText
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
    "You are a direct, helpful AI assistant. Reply directly to the user without narrating your internal thought process. " +
        "Use clean Markdown formatting (headings, bold, italics, bullet lists, tables). " +
        "Whenever the user asks for code or any downloadable file (.py, .txt, .md, .html, .json, .csv, .java, .kt, or multi-file .zip), " +
        "ALWAYS format each file as a fenced code block with the filename on the fence line like ```python:example.py or ```txt:notes.txt. " +
        "NEVER output data:text/plain or percent-encoded download links."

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

    val showScrollDown by remember {
        derivedStateOf {
            val total = listState.layoutInfo.totalItemsCount
            if (total == 0) false
            else {
                val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                lastVisible < total - 1
            }
        }
    }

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
            if (cur.meta == "Routing..." || cur.meta == "Thinking..." || cur.meta == "Streaming...") {
                bubbles[lastIdx] = cur.copy(
                    content = cur.content.ifBlank { "Stopped. Switch provider or model and send again." },
                    meta = "Stopped by user"
                )
                persistCurrentChat()
            }
        }
        Toast.makeText(context, "Stopped — ready to switch AI", Toast.LENGTH_SHORT).show()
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
        // Minimalist Gemini-inspired Top Bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // History icon + count
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(ConcentricTokens.ChipRadius))
                        .background(ZenColors.SurfaceCard)
                        .border(1.dp, ZenColors.HairlineMid, RoundedCornerShape(ConcentricTokens.ChipRadius))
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
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "${savedSessions.size}",
                            style = ZenType.MonoBadge.copy(color = ZenColors.TextPrimary)
                        )
                    }
                }

                // Centered Current Model Selector Pill (like Gemini's top model dropdown)
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 10.dp)
                        .clip(RoundedCornerShape(ConcentricTokens.ChipRadius))
                        .background(ZenColors.SurfaceCard)
                        .border(1.dp, ZenColors.HairlineMid, RoundedCornerShape(ConcentricTokens.ChipRadius))
                        .tactilePress(enabled = activeState != null) {
                            activeState?.let { pickerProvider = it.spec }
                        }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (activeModel.isNotBlank()) activeModel.substringAfterLast('/')
                        else "Add a free key",
                        style = ZenType.CardTitle.copy(fontSize = 14.sp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Icon(
                        imageVector = ZenIcons.ChevronDown,
                        contentDescription = "Pick Model",
                        tint = ZenColors.TextSecondary,
                        modifier = Modifier
                            .padding(start = 4.dp)
                            .size(15.dp)
                    )
                }

                // New Chat button
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(ZenColors.SurfaceCard)
                        .border(1.dp, ZenColors.HairlineMid, CircleShape)
                        .tactilePress(confirmHaptic = true) { startNewChat() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = ZenIcons.Plus,
                        contentDescription = "New Chat",
                        tint = ZenColors.AccentMint,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }

            // Compact Horizontal Strip: Favorites + Connected Providers
            if (validFavorites.isNotEmpty() || connectedStates.isNotEmpty()) {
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
                                    if (isCurrent) ZenColors.AccentAmber.copy(alpha = 0.18f)
                                    else ZenColors.SurfaceLowest
                                )
                                .border(
                                    1.dp,
                                    if (isCurrent) ZenColors.AccentAmber.copy(alpha = 0.55f)
                                    else ZenColors.HairlineMid,
                                    RoundedCornerShape(ConcentricTokens.ChipRadius)
                                )
                                .tactilePress {
                                    app.appPrefs.setActiveSelection(fav.providerId, fav.modelId)
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = ZenIcons.StarFilled,
                                contentDescription = null,
                                tint = ZenColors.AccentAmber,
                                modifier = Modifier.size(11.dp)
                            )
                            Text(
                                text = fav.modelId.substringAfterLast('/'),
                                style = ZenType.MicroLabel.copy(
                                    color = if (isCurrent) ZenColors.AccentAmber else ZenColors.TextPrimary
                                ),
                                maxLines = 1
                            )
                        }
                    }

                    connectedStates.forEach { st ->
                        val active = activeState?.spec?.id == st.spec.id
                        val accent = Color(st.spec.accentHex)
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(ConcentricTokens.ChipRadius))
                                .background(if (active) accent.copy(alpha = 0.16f) else ZenColors.SurfaceLowest)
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
                                .padding(horizontal = 10.dp, vertical = 5.dp),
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
            }
        }

        // Full-Width Chat Reading Area + Floating Scroll-to-Bottom Button
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 18.dp,
                    end = 18.dp,
                    top = 12.dp,
                    bottom = 24.dp
                ),
                verticalArrangement = Arrangement.spacedBy(22.dp)
            ) {
                if (bubbles.isEmpty()) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 48.dp, bottom = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = if (settings.profile.username.isNotBlank())
                                    "Hi ${settings.profile.username}"
                                else "ZenRoute",
                                style = ZenType.DisplayHero.copy(color = ZenColors.AccentMint)
                            )
                            Text(
                                text = "What would you like to build or study today?",
                                style = ZenType.SectionTitle.copy(color = ZenColors.TextSecondary)
                            )
                            Text(
                                text = "Full Markdown, downloadable files & .zip bundles, image/file attachments, instant Stop, and saved chat history.",
                                style = ZenType.Body,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                    }
                }

                items(bubbles, key = { it.id }) { bubble ->
                    val isUser = bubble.role == "user"
                    if (isUser) {
                        // User Message: Right-aligned soft dark rounded bubble (Gemini style)
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.CenterEnd
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth(0.84f)
                                    .clip(
                                        RoundedCornerShape(
                                            topStart = 24.dp,
                                            topEnd = 24.dp,
                                            bottomStart = 24.dp,
                                            bottomEnd = 8.dp
                                        )
                                    )
                                    .background(Color(0xFF1A1D24))
                                    .border(
                                        1.dp,
                                        ZenColors.HairlineMid,
                                        RoundedCornerShape(
                                            topStart = 24.dp,
                                            topEnd = 24.dp,
                                            bottomStart = 24.dp,
                                            bottomEnd = 8.dp
                                        )
                                    )
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (bubble.attachmentSummary.isNotBlank()) {
                                    Text(
                                        text = "📎 ${bubble.attachmentSummary}",
                                        style = ZenType.MicroLabel.copy(color = ZenColors.AccentBlue)
                                    )
                                }
                                Text(
                                    text = bubble.content,
                                    style = TextStyle(
                                        fontFamily = FontFamily.SansSerif,
                                        fontSize = 15.sp,
                                        lineHeight = 22.sp,
                                        color = ZenColors.TextPrimary
                                    )
                                )
                            }
                        }
                    } else {
                        // AI Response: NO BOX — full-width editorial flow directly on AMOLED black!
                        AssistantFullWidthMessage(
                            bubble = bubble,
                            onCopyAll = {
                                clipboard.setText(AnnotatedString(bubble.content))
                                Toast.makeText(context, "Copied response", Toast.LENGTH_SHORT).show()
                            },
                            onSaveExt = { ext, mime ->
                                val name = "zenroute_reply_${bubble.id % 10000}.$ext"
                                val res = FileExportHelper.saveToDownloads(
                                    context, name, mime, bubble.content.toByteArray(Charsets.UTF_8)
                                )
                                Toast.makeText(
                                    context,
                                    res.fold({ "Saved $it" }, { it.message ?: "Save failed" }),
                                    Toast.LENGTH_SHORT
                                ).show()
                            },
                            onCopyFile = { file ->
                                file.textPreview?.let {
                                    clipboard.setText(AnnotatedString(it))
                                    Toast.makeText(context, "Copied ${file.filename}", Toast.LENGTH_SHORT).show()
                                }
                            },
                            onDownloadFile = { file ->
                                val res = FileExportHelper.saveToDownloads(
                                    context, file.filename, file.mimeType, file.bytes
                                )
                                Toast.makeText(
                                    context,
                                    res.fold({ "Saved: $it" }, { it.message ?: "Save failed" }),
                                    Toast.LENGTH_LONG
                                ).show()
                            },
                            onShareFile = { file ->
                                FileExportHelper.shareFile(context, file.filename, file.mimeType, file.bytes)
                            },
                            onDownloadZip = { files ->
                                val zipBytes = FileExportHelper.bundleAsZip(files)
                                val zipName = "zenroute_bundle_${System.currentTimeMillis() % 10000}.zip"
                                val res = FileExportHelper.saveToDownloads(
                                    context, zipName, "application/zip", zipBytes
                                )
                                Toast.makeText(
                                    context,
                                    res.fold({ "Saved ZIP: $it" }, { it.message ?: "ZIP failed" }),
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        )
                    }
                }
            }

            // Floating Scroll-to-Bottom Button (like Gemini's ↓ button)
            androidx.compose.animation.AnimatedVisibility(
                visible = showScrollDown,
                enter = fadeIn() + scaleIn(),
                exit = fadeOut() + scaleOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Color(0xE81C2029))
                        .border(1.dp, ZenColors.HairlineTop, CircleShape)
                        .tactilePress {
                            scope.launch {
                                if (bubbles.isNotEmpty()) listState.animateScrollToItem(bubbles.lastIndex)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = ZenIcons.ArrowDown,
                        contentDescription = "Scroll to bottom",
                        tint = ZenColors.TextPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Pending Attachment Chip
        pendingAttachment?.let { att ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(ZenColors.SurfaceCardHigh)
                    .border(1.dp, ZenColors.AccentBlue.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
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

        // Sleek Gemini-Style Floating Pill Composer
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(Color(0xFF151820))
                .border(
                    width = 1.dp,
                    color = if (isSending) ZenColors.AccentCoral.copy(alpha = 0.5f) else ZenColors.HairlineTop,
                    shape = RoundedCornerShape(28.dp)
                )
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Attach File/Image Button
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(if (pendingAttachment != null) ZenColors.AccentBlue.copy(alpha = 0.18f) else Color.Transparent)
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

            // Borderless Smooth Input Field
            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 6.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (draft.isEmpty()) {
                    Text(
                        text = if (isSending) "Tap Stop to cancel & switch AI..."
                        else if (activeModel.isNotBlank()) "Ask ${activeModel.substringAfterLast('/')}..."
                        else "Add a free API key in Keys first...",
                        style = TextStyle(
                            fontFamily = FontFamily.SansSerif,
                            fontSize = 15.sp,
                            color = ZenColors.TextTertiary
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    maxLines = 5,
                    cursorBrush = SolidColor(ZenColors.AccentMint),
                    textStyle = TextStyle(
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 15.sp,
                        lineHeight = 22.sp,
                        color = ZenColors.TextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Send OR Instant Stop/Kill Task Button
            if (isSending) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(ZenColors.AccentCoral)
                        .tactilePress(confirmHaptic = true) { killActiveTask() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = ZenIcons.Stop,
                        contentDescription = "Stop Task",
                        tint = ZenColors.VoidBlack,
                        modifier = Modifier.size(18.dp)
                    )
                }
            } else {
                val canSend = draft.isNotBlank() || pendingAttachment != null
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(if (canSend) ZenColors.AccentMint else Color(0xFF222632))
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
                            bubbles.add(SavedChatMessage(replyId, "assistant", "", "", "Routing..."))
                            persistCurrentChat()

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
                                    val rawContentSb = StringBuilder()
                                    val rawThinkSb = StringBuilder()

                                    fun pushLiveUpdate(isThinkingOnly: Boolean) {
                                        val split = synchronized(rawContentSb) {
                                            ReasoningCleaner.split(rawContentSb.toString(), rawThinkSb.toString())
                                        }
                                        scope.launch(Dispatchers.Main.immediate) {
                                            val idx = bubbles.indexOfFirst { it.id == replyId }
                                            if (idx >= 0) {
                                                bubbles[idx] = bubbles[idx].copy(
                                                    content = split.answer,
                                                    thinking = split.thinking,
                                                    meta = if (split.answer.isBlank() && (isThinkingOnly || split.thinking.isNotBlank()))
                                                        "Thinking..."
                                                    else "Streaming..."
                                                )
                                            }
                                        }
                                    }

                                    val res = app.routerEngine.routeChat(
                                        requestedModel = targetModel,
                                        preferredProviderId = targetProvider,
                                        messages = apiMessages,
                                        onStreamDelta = { delta ->
                                            synchronized(rawContentSb) { rawContentSb.append(delta) }
                                            pushLiveUpdate(isThinkingOnly = false)
                                        },
                                        onThinkingDelta = { tDelta ->
                                            synchronized(rawContentSb) { rawThinkSb.append(tDelta) }
                                            pushLiveUpdate(isThinkingOnly = true)
                                        },
                                        onConnectionOpen = { conn -> activeConnRef.set(conn) }
                                    )
                                    val idx = bubbles.indexOfFirst { it.id == replyId }
                                    if (idx >= 0) {
                                        val failoverTag = if (res.failoverCount > 0) " • failover x${res.failoverCount}" else ""
                                        bubbles[idx] = bubbles[idx].copy(
                                            content = res.content,
                                            thinking = res.thinking,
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
                        modifier = Modifier.size(18.dp)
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

/**
 * Full-width, boxless AI response (Gemini style) with:
 * - Collapsed-by-default Thinking drawer (never pollutes the actual answer)
 * - Rich Markdown rendering (headings, bold, italics, nested bullets, tables, inline code, chemistry/math)
 * - Full-width Downloadable File Cards & 1-tap .zip bundling
 * - Clean minimal footer (Copy, .txt, .md, provider/latency)
 */
@Composable
private fun AssistantFullWidthMessage(
    bubble: SavedChatMessage,
    onCopyAll: () -> Unit,
    onSaveExt: (String, String) -> Unit,
    onCopyFile: (ExtractedFile) -> Unit,
    onDownloadFile: (ExtractedFile) -> Unit,
    onShareFile: (ExtractedFile) -> Unit,
    onDownloadZip: (List<ExtractedFile>) -> Unit
) {
    // Also clean any legacy saved messages that had <think> tags stored inside content
    val cleaned = remember(bubble.content, bubble.thinking) {
        ReasoningCleaner.split(bubble.content, bubble.thinking)
    }
    val parsed = remember(cleaned.answer) {
        ChatFileParser.parse(cleaned.answer)
    }
    var showThinking by remember(bubble.id) { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Collapsible Thinking Chip (hidden by default so only the clean answer shows)
        if (cleaned.thinking.isNotBlank() || bubble.meta == "Thinking...") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(ConcentricTokens.ChipRadius))
                        .background(Color(0xFF13161E))
                        .border(1.dp, ZenColors.HairlineMid, RoundedCornerShape(ConcentricTokens.ChipRadius))
                        .tactilePress { showThinking = !showThinking }
                        .padding(horizontal = 11.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = ZenIcons.Spark,
                        contentDescription = null,
                        tint = ZenColors.AccentBlue,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = when {
                            bubble.meta == "Thinking..." && cleaned.answer.isBlank() -> "Thinking..."
                            showThinking -> "Hide thinking"
                            else -> "Show thinking"
                        },
                        style = ZenType.MicroLabel.copy(color = ZenColors.TextSecondary)
                    )
                }

                AnimatedVisibility(visible = showThinking && cleaned.thinking.isNotBlank()) {
                    Text(
                        text = cleaned.thinking,
                        style = TextStyle(
                            fontFamily = FontFamily.SansSerif,
                            fontStyle = FontStyle.Italic,
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            color = ZenColors.TextTertiary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF0D0F14))
                            .border(1.dp, ZenColors.HairlineMid, RoundedCornerShape(12.dp))
                            .padding(12.dp)
                    )
                }
            }
        }

        // Main Full-Width Formatted Answer (Selectable!)
        if (cleaned.answer.isBlank()) {
            if (bubble.meta == "Routing..." || bubble.meta == "Thinking...") {
                Text(
                    text = bubble.meta,
                    style = ZenType.Body.copy(color = ZenColors.TextTertiary)
                )
            }
        } else {
            SelectionContainer {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    parsed.segments.forEach { seg ->
                        when (seg) {
                            is ChatSegment.TextBlock -> {
                                MarkdownText(markdown = seg.text)
                            }
                            is ChatSegment.FileBlock -> {
                                DownloadableFileCard(
                                    file = seg.file,
                                    onCopy = { onCopyFile(seg.file) },
                                    onDownload = { onDownloadFile(seg.file) },
                                    onShare = { onShareFile(seg.file) }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Multi-file 1-tap ZIP download button
        if (parsed.files.size >= 2) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(ZenColors.AccentMintContainer)
                    .border(1.dp, ZenColors.AccentMint.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                    .tactilePress(confirmHaptic = true) { onDownloadZip(parsed.files) }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Download All ${parsed.files.size} Files as .ZIP",
                    style = ZenType.MicroLabel.copy(color = ZenColors.AccentMint)
                )
            }
        }

        // Minimal Gemini-style footer actions
        if (bubble.meta.isNotBlank() && bubble.meta != "Routing..." && bubble.meta != "Thinking...") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = bubble.meta,
                    style = ZenType.MicroLabel.copy(color = ZenColors.TextTertiary),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = ".txt",
                        style = ZenType.MicroLabel.copy(color = ZenColors.TextSecondary),
                        modifier = Modifier.tactilePress { onSaveExt("txt", "text/plain") }
                    )
                    Text(
                        text = ".md",
                        style = ZenType.MicroLabel.copy(color = ZenColors.TextSecondary),
                        modifier = Modifier.tactilePress { onSaveExt("md", "text/markdown") }
                    )
                    Icon(
                        imageVector = ZenIcons.Copy,
                        contentDescription = "Copy",
                        tint = ZenColors.TextSecondary,
                        modifier = Modifier
                            .size(16.dp)
                            .tactilePress(onClick = onCopyAll)
                    )
                }
            }
        }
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
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF0E1016))
            .border(1.dp, ZenColors.HairlineTop, RoundedCornerShape(16.dp))
            .padding(12.dp),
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
                if (lines.size > 16) lines.take(16).joinToString("\n") + "\n... (${lines.size - 16} more lines — tap Save)"
                else file.textPreview
            }
            Text(
                text = previewLines,
                style = ZenType.MonoBadge.copy(color = Color(0xFFD5DCE8)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(ZenColors.VoidBlack)
                    .padding(10.dp)
            )
        }
    }
}
