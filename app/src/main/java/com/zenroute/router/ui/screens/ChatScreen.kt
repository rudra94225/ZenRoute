package com.zenroute.router.ui.screens

import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenroute.router.ZenRouteApp
import com.zenroute.router.core.AttachmentReadResult
import com.zenroute.router.core.ChatAttachmentPayload
import com.zenroute.router.core.ChatFileParser
import com.zenroute.router.core.ChatMessage
import com.zenroute.router.core.ChatSegment
import com.zenroute.router.core.ChatSession
import com.zenroute.router.core.ExtractedFile
import com.zenroute.router.core.FileExportHelper
import com.zenroute.router.core.InstalledSkill
import com.zenroute.router.core.PickedAttachment
import com.zenroute.router.core.ProviderSpec
import com.zenroute.router.core.SavedChatMessage
import com.zenroute.router.core.SkillCommand
import com.zenroute.router.core.SkillCommandRouter
import com.zenroute.router.core.SkillInstallRequest
import com.zenroute.router.core.SkillInstaller
import com.zenroute.router.core.SkillPromptComposer
import com.zenroute.router.core.SkillReferenceDoc
import com.zenroute.router.core.SkillTokenEstimator
import com.zenroute.router.core.SlashAction
import com.zenroute.router.core.UpstreamClient
import com.zenroute.router.ui.components.MarkdownText
import com.zenroute.router.ui.components.ModelPickerDialog
import com.zenroute.router.ui.components.ProjectFilesSheet
import com.zenroute.router.ui.components.SkillsManagerSheet
import com.zenroute.router.ui.onboarding.TourAnchors
import com.zenroute.router.ui.theme.ConcentricTokens
import com.zenroute.router.ui.theme.ZenColors
import com.zenroute.router.ui.theme.ZenExtendedColors
import com.zenroute.router.ui.theme.ZenExtendedIcons
import com.zenroute.router.ui.theme.ZenExtendedType
import com.zenroute.router.ui.theme.ZenIcons
import com.zenroute.router.ui.theme.ZenType
import com.zenroute.router.ui.theme.tactilePress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

private const val PLAYGROUND_SYSTEM_PROMPT =
    "You are a direct, helpful AI assistant. Reply directly to the user without narrating your internal thought process. " +
        "Use clean Markdown formatting (headings, bold, italics, bullet lists, tables). " +
        "Whenever the user asks for code, a website, or downloadable files (.html, .css, .js, .tsx, .py, .kt, .java, .md, .json, or multi-file .zip), " +
        "ALWAYS format each file as a fenced code block with its exact relative path on the fence line like ```html:index.html or ```css:css/motion.css or ```tsx:src/components/Hero.tsx so folder structure is preserved in ZIP exports. " +
        "NEVER output data:text/plain or percent-encoded download links. " +
        "ONLY when the user explicitly asks to install a GitHub skill/plugin or save rules as a ZenRoute skill, emit a fenced ```zenroute-skill-install JSON block with either {\"url\":\"https://github.com/owner/repo\",\"plug\":true} or {\"name\":\"skill-name\",\"description\":\"short desc\",\"rules\":\"concise rules\",\"plug\":true}."

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    app: ZenRouteApp,
    onRegisterAnchor: (String, Rect) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val settings by app.appPrefs.settings.collectAsState()
    val providerStates by app.cooldownManager.states.collectAsState()
    val savedSessions by app.chatHistoryStore.sessions.collectAsState()
    val activeTasks by app.chatTaskManager.activeTasks.collectAsState()
    val installedSkills by app.skillStore.skills.collectAsState()

    val isImeVisible = WindowInsets.ime.getBottom(density) > 0

    var sessionId by rememberSaveable {
        mutableStateOf(savedSessions.firstOrNull()?.id ?: UUID.randomUUID().toString())
    }
    var userInitializedSession by rememberSaveable { mutableStateOf(false) }
    var pendingSkillIdsRaw by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(savedSessions) {
        if (!userInitializedSession && savedSessions.isNotEmpty() && savedSessions.none { it.id == sessionId }) {
            sessionId = savedSessions.first().id
            userInitializedSession = true
        }
    }

    val currentSession = remember(savedSessions, sessionId) {
        savedSessions.firstOrNull { it.id == sessionId }
    }
    val bubbles = currentSession?.messages.orEmpty()

    // Per-chat active skill IDs (automatically switch when switching chats; fresh New Chat = empty)
    val activeSkillIds = remember(currentSession?.activeSkillIds, pendingSkillIdsRaw) {
        if (currentSession != null) {
            currentSession.activeSkillIds
        } else {
            pendingSkillIdsRaw.split(',').map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        }
    }
    val activeSkills = remember(installedSkills, activeSkillIds) {
        val byId = installedSkills.associateBy { it.id }
        activeSkillIds.mapNotNull { byId[it] }
    }

    // Multi-turn project file collector for folder-preserving GitHub-ready ZIP export
    val sessionProjectFiles = remember(bubbles) {
        FileExportHelper.collectSessionProjectFiles(bubbles)
    }

    val connectedStates = remember(providerStates) { providerStates.filter { it.hasKey } }
    val activeState = connectedStates.firstOrNull { it.spec.id == settings.selectedProviderId }
        ?: connectedStates.firstOrNull()
    val activeModel = if (activeState != null) {
        val allowed = activeState.availableModels.filterNot {
            app.appPrefs.isModelBlocked(activeState.spec.id, it)
        }
        settings.selectedModelId.takeIf { it.isNotBlank() && it in allowed }
            ?: allowed.firstOrNull().orEmpty()
    } else ""

    val connectedIds = remember(connectedStates) { connectedStates.map { it.spec.id }.toSet() }
    val validFavorites = remember(settings.favorites, connectedIds, settings.blockedModels) {
        settings.favorites.filter {
            it.providerId in connectedIds && !app.appPrefs.isModelBlocked(it.providerId, it.modelId)
        }
    }

    val currentTask = activeTasks[sessionId]
    val isCurrentSessionSending = currentTask != null
    val otherRunningTasks = remember(activeTasks, sessionId) {
        activeTasks.values.filter { it.sessionId != sessionId }
    }
    val busyModelKeysOther = remember(otherRunningTasks) {
        otherRunningTasks.map { it.modelKey }.toSet()
    }

    var pickerProvider by remember { mutableStateOf<ProviderSpec?>(null) }
    var showHistorySheet by remember { mutableStateOf(false) }
    var showSkillsSheet by remember { mutableStateOf(false) }
    var showProjectFilesSheet by remember { mutableStateOf(false) }
    var renamingSession by remember { mutableStateOf<ChatSession?>(null) }
    var confirmClearAll by remember { mutableStateOf(false) }

    var draft by remember { mutableStateOf("") }
    var pendingAttachment by remember { mutableStateOf<PickedAttachment?>(null) }
    var isReadingAttachment by remember { mutableStateOf(false) }
    var isInstallingSkill by remember { mutableStateOf(false) }
    var isCompactingSkill by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    var lastTopBarRect by remember { mutableStateOf<Rect?>(null) }

    val slashSuggestions = remember(draft, installedSkills, activeSkillIds) {
        if (draft.startsWith("/")) {
            SkillCommandRouter.getSuggestions(draft, installedSkills, activeSkillIds)
        } else emptyList()
    }

    val isNearBottom by remember {
        derivedStateOf {
            val total = listState.layoutInfo.totalItemsCount
            if (total == 0) true
            else {
                val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                lastVisible >= total - 2
            }
        }
    }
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

    fun updateCurrentChatSkills(nextIds: List<String>) {
        val clean = nextIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (currentSession != null) {
            app.chatHistoryStore.setSessionSkills(
                sessionId = sessionId,
                skillIds = clean,
                providerId = activeState?.spec?.id.orEmpty(),
                modelId = activeModel
            )
        } else {
            pendingSkillIdsRaw = clean.joinToString(",")
        }
    }

    fun plugSkillToCurrentChat(skill: InstalledSkill) {
        if (skill.id !in activeSkillIds) {
            updateCurrentChatSkills(activeSkillIds + skill.id)
        }
    }

    fun unplugSkillFromCurrentChat(skillId: String) {
        updateCurrentChatSkills(activeSkillIds.filterNot { it == skillId })
    }

    fun unplugAllFromCurrentChat() {
        updateCurrentChatSkills(emptyList())
    }

    fun uninstallSkillCompletely(skill: InstalledSkill) {
        app.skillStore.deleteSkill(skill.id)
        app.chatHistoryStore.removeSkillFromAllSessions(skill.id)
        if (currentSession == null) {
            val filtered = activeSkillIds.filterNot { it == skill.id }
            pendingSkillIdsRaw = filtered.joinToString(",")
        }
    }

    fun postLocalNotice(userCommand: String, markdown: String, updatedSkillIds: List<String> = activeSkillIds) {
        userInitializedSession = true
        app.chatHistoryStore.appendLocalNotice(
            sessionId = sessionId,
            userCommand = userCommand,
            noticeMarkdown = markdown,
            providerId = activeState?.spec?.id.orEmpty(),
            modelId = activeModel,
            activeSkillIds = updatedSkillIds
        )
        pendingSkillIdsRaw = ""
    }

    fun installGitHubSkill(url: String, autoPlug: Boolean, userCommandLine: String? = null) {
        if (isInstallingSkill) return
        isInstallingSkill = true
        scope.launch {
            val res = SkillInstaller.installFromGitHub(url)
            isInstallingSkill = false
            res.fold(
                onSuccess = { fetched ->
                    val saved = app.skillStore.saveSkill(fetched)
                    val nextIds = if (autoPlug && saved.id !in activeSkillIds) activeSkillIds + saved.id else activeSkillIds
                    if (autoPlug) updateCurrentChatSkills(nextIds)

                    val tok = SkillTokenEstimator.format(saved.estimatedTokens)
                    val cmdsText = if (saved.commands.isNotEmpty()) {
                        "\n- **Commands:** " + saved.commands.joinToString(", ") { "`/${it.name}`" }
                    } else ""
                    val refsText = if (saved.references.isNotEmpty()) {
                        "\n- **On-demand docs (`/ref ${saved.id} <doc>`):** ${saved.references.size} saved"
                    } else ""
                    val plugLine = if (autoPlug) {
                        "Plugged into **this chat** (persists across model switches & 429 failover; new chats stay clean)."
                    } else {
                        "Run `/plug ${saved.id}` in any chat to activate it."
                    }

                    Toast.makeText(
                        context,
                        if (autoPlug) "Installed & plugged ${saved.name} ($tok)" else "Installed ${saved.name} ($tok)",
                        Toast.LENGTH_SHORT
                    ).show()

                    if (userCommandLine != null) {
                        postLocalNotice(
                            userCommand = userCommandLine,
                            markdown = "### Installed ${saved.name} (`${saved.id}`)\n" +
                                "- **Storage:** Private app memory (safe from Downloads cleanup)\n" +
                                "- **Footprint:** `$tok` _(auto-compacted)_$cmdsText$refsText\n\n$plugLine",
                            updatedSkillIds = nextIds
                        )
                    }
                },
                onFailure = { err ->
                    val msg = err.message ?: "Failed to install skill from GitHub."
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                    if (userCommandLine != null) {
                        postLocalNotice(
                            userCommand = userCommandLine,
                            markdown = "**Install failed:** $msg"
                        )
                    }
                }
            )
        }
    }

    fun installFromSkillRequest(req: SkillInstallRequest, autoPlug: Boolean) {
        if (!req.url.isNullOrBlank()) {
            installGitHubSkill(req.url, autoPlug, userCommandLine = "/install ${req.url}" + if (autoPlug) " --plug" else "")
            return
        }
        val name = req.name ?: return
        val rules = req.rules ?: return
        val created = SkillInstaller.installFromInlineRules(
            name = name,
            description = req.description.orEmpty(),
            rules = rules
        )
        val saved = app.skillStore.saveSkill(created)
        val nextIds = if (autoPlug && saved.id !in activeSkillIds) activeSkillIds + saved.id else activeSkillIds
        if (autoPlug) updateCurrentChatSkills(nextIds)
        Toast.makeText(
            context,
            if (autoPlug) "Saved & plugged ${saved.name}" else "Saved ${saved.name} locally",
            Toast.LENGTH_SHORT
        ).show()
    }

    fun compactSkillWithAi(skill: InstalledSkill, userCommandLine: String? = null) {
        if (isCompactingSkill) return
        val spec = activeState?.spec
        if (spec == null || activeModel.isBlank()) {
            Toast.makeText(context, "Add an API key first to AI-compact skills.", Toast.LENGTH_SHORT).show()
            return
        }
        isCompactingSkill = true
        Toast.makeText(context, "Compacting ${skill.name}...", Toast.LENGTH_SHORT).show()
        scope.launch {
            val oldTokens = skill.estimatedTokens
            val compactPrompt = listOf(
                ChatMessage(
                    "system",
                    "You compress AI coding/design skill instructions to minimize tokens while preserving 100% of actionable rules, constraints, checklists, and quality bars. Output ONLY the tightened Markdown ruleset with zero preamble or commentary."
                ),
                ChatMessage(
                    "user",
                    "Compress this skill into a crisp, high-signal ruleset under ~45% of its current length without losing any technical or design rules:\n\n${skill.coreRules}"
                )
            )
            val res = runCatching {
                app.routerEngine.routeChat(
                    requestedModel = activeModel,
                    preferredProviderId = spec.id,
                    messages = compactPrompt
                )
            }
            isCompactingSkill = false
            res.fold(
                onSuccess = { routeRes ->
                    val compactedText = routeRes.content.trim()
                    if (compactedText.length >= 40) {
                        val updated = app.skillStore.updateCoreRules(skill.id, compactedText, isCompacted = true)
                        val newTokens = updated?.estimatedTokens ?: SkillTokenEstimator.estimate(compactedText)
                        val msg = "Compacted ${skill.name}: ${SkillTokenEstimator.format(oldTokens)} → ${SkillTokenEstimator.format(newTokens)}"
                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                        if (userCommandLine != null) {
                            postLocalNotice(
                                userCommand = userCommandLine,
                                markdown = "### Compacted ${skill.name} (`${skill.id}`)\n" +
                                    "Reduced token footprint from `${SkillTokenEstimator.format(oldTokens)}` to **`${SkillTokenEstimator.format(newTokens)}`** and saved privately."
                            )
                        }
                    } else {
                        Toast.makeText(context, "Model returned too little text; kept original skill.", Toast.LENGTH_SHORT).show()
                    }
                },
                onFailure = { err ->
                    val readable = UpstreamClient.formatReadableError(err.message)
                    Toast.makeText(context, "Compact failed: $readable", Toast.LENGTH_LONG).show()
                    if (userCommandLine != null) {
                        postLocalNotice(userCommand = userCommandLine, markdown = "**Compact failed:** $readable")
                    }
                }
            )
        }
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            isReadingAttachment = true
            scope.launch(Dispatchers.IO) {
                val res = FileExportHelper.readPickedAttachmentDetailed(context, uri)
                withContext(Dispatchers.Main) {
                    isReadingAttachment = false
                    when (res) {
                        is AttachmentReadResult.Success -> {
                            pendingAttachment = res.attachment
                            Toast.makeText(
                                context,
                                "Attached ${res.attachment.displayName} (${FileExportHelper.formatBytes(res.attachment.sizeBytes)})",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                        is AttachmentReadResult.Error -> {
                            Toast.makeText(context, res.message, Toast.LENGTH_LONG).show()
                        }
                    }
                }
            }
        }
    }

    val skillImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            isInstallingSkill = true
            scope.launch(Dispatchers.IO) {
                val readRes = FileExportHelper.readPickedAttachmentDetailed(context, uri)
                withContext(Dispatchers.Main) {
                    when (readRes) {
                        is AttachmentReadResult.Success -> {
                            val text = readRes.attachment.textContent
                            if (text.isNullOrBlank()) {
                                isInstallingSkill = false
                                Toast.makeText(context, "Pick a .md, .txt, or .zip skill file.", Toast.LENGTH_LONG).show()
                            } else {
                                val installRes = SkillInstaller.installFromLocalFile(readRes.attachment.displayName, text)
                                isInstallingSkill = false
                                installRes.fold(
                                    onSuccess = { parsedSkill ->
                                        val saved = app.skillStore.saveSkill(parsedSkill)
                                        plugSkillToCurrentChat(saved)
                                        Toast.makeText(
                                            context,
                                            "Installed & plugged ${saved.name} (${SkillTokenEstimator.format(saved.estimatedTokens)})",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    },
                                    onFailure = { e ->
                                        Toast.makeText(context, e.message ?: "Import failed", Toast.LENGTH_LONG).show()
                                    }
                                )
                            }
                        }
                        is AttachmentReadResult.Error -> {
                            isInstallingSkill = false
                            Toast.makeText(context, readRes.message, Toast.LENGTH_LONG).show()
                        }
                    }
                }
            }
        }
    }

    fun startNewChat() {
        userInitializedSession = true
        sessionId = UUID.randomUUID().toString()
        pendingSkillIdsRaw = ""
        pendingAttachment = null
        draft = ""
    }

    fun loadSession(session: ChatSession) {
        userInitializedSession = true
        sessionId = session.id
        pendingSkillIdsRaw = ""
        pendingAttachment = null
        if (session.providerId.isNotBlank() && session.modelId.isNotBlank() &&
            !app.appPrefs.isModelBlocked(session.providerId, session.modelId)
        ) {
            app.appPrefs.setActiveSelection(session.providerId, session.modelId)
        }
        showHistorySheet = false
    }

    fun dispatchPrompt(
        promptText: String,
        attached: PickedAttachment?,
        historyToInclude: List<SavedChatMessage>,
        oneTurnCommand: Pair<InstalledSkill, SkillCommand>? = null,
        oneTurnReference: Pair<InstalledSkill, SkillReferenceDoc>? = null,
        displayOverride: String? = null
    ) {
        val spec = activeState?.spec ?: return
        if (activeModel.isBlank()) return
        userInitializedSession = true

        val displayContent = displayOverride ?: promptText.ifBlank {
            when {
                attached?.isImage == true -> "Analyze this image."
                attached != null -> "Analyze this attached file completely."
                else -> ""
            }
        }
        if (displayContent.isBlank()) return

        val composedSystem = SkillPromptComposer.composeSystemPrompt(
            basePrompt = PLAYGROUND_SYSTEM_PROMPT,
            activeSkills = activeSkills,
            oneTurnCommand = oneTurnCommand,
            oneTurnReference = oneTurnReference
        )

        val apiMessages = ArrayList<ChatMessage>()
        apiMessages.add(ChatMessage("system", composedSystem))

        historyToInclude
            .filterNot { it.isLocalNotice }
            .takeLast(12)
            .forEach { msg ->
                val contentForApi = msg.apiContextText.ifBlank { msg.content }
                if (contentForApi.isNotBlank()) {
                    apiMessages.add(ChatMessage(msg.role, contentForApi))
                }
            }

        val effectivePrompt = promptText.ifBlank { displayContent }
        val finalUserText = buildString {
            append(effectivePrompt)
            if (attached != null && !attached.isImage && !attached.isBinaryFile && !attached.textContent.isNullOrBlank()) {
                append("\n\n")
                append(attached.textContent)
            }
        }

        val binaryPayload = if (attached != null && attached.isBinaryFile && !attached.binaryBase64.isNullOrBlank()) {
            ChatAttachmentPayload(
                filename = attached.displayName,
                mimeType = attached.mimeType,
                base64Data = attached.binaryBase64,
                isImage = false
            )
        } else null

        apiMessages.add(
            ChatMessage(
                role = "user",
                content = finalUserText,
                imageBase64 = if (attached?.isImage == true) attached.imageBase64 else null,
                imageMimeType = if (attached?.isImage == true) attached.mimeType else null,
                binaryAttachment = binaryPayload
            )
        )

        val attachmentSummary = if (attached != null) {
            "${attached.displayName} (${FileExportHelper.formatBytes(attached.sizeBytes)})"
        } else ""

        app.chatTaskManager.startTask(
            sessionId = sessionId,
            providerId = spec.id,
            providerName = spec.name,
            modelId = activeModel,
            displayUserText = displayContent,
            attachmentSummary = attachmentSummary,
            apiMessages = apiMessages,
            apiContextText = if (finalUserText != displayContent) finalUserText else "",
            activeSkillIds = activeSkillIds
        )
        pendingSkillIdsRaw = ""
    }

    fun submitComposer() {
        val promptText = draft.trim()
        val attached = pendingAttachment
        if (promptText.isBlank() && attached == null) return

        if (promptText.startsWith("/")) {
            var nextSkillsSnapshot = activeSkillIds
            val action = SkillCommandRouter.handle(
                rawInput = promptText,
                hasAttachedFile = attached != null,
                activeSkillIds = activeSkillIds,
                skillStore = app.skillStore,
                onPlugSkill = { skill ->
                    nextSkillsSnapshot = (activeSkillIds + skill.id).distinct()
                    plugSkillToCurrentChat(skill)
                },
                onUnplugSkill = { id ->
                    nextSkillsSnapshot = activeSkillIds.filterNot { it == id }
                    unplugSkillFromCurrentChat(id)
                },
                onUnplugAll = {
                    nextSkillsSnapshot = emptyList()
                    unplugAllFromCurrentChat()
                },
                onUninstallSkill = { skill ->
                    nextSkillsSnapshot = activeSkillIds.filterNot { it == skill.id }
                    uninstallSkillCompletely(skill)
                }
            )

            when (action) {
                is SlashAction.LocalNotice -> {
                    draft = ""
                    action.toast?.let { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
                    postLocalNotice(action.userLine, action.markdown, updatedSkillIds = nextSkillsSnapshot)
                    return
                }
                is SlashAction.InstallGitHub -> {
                    draft = ""
                    installGitHubSkill(action.url, action.autoPlug, userCommandLine = action.userLine)
                    return
                }
                is SlashAction.InstallAttachedFile -> {
                    draft = ""
                    pendingAttachment = null
                    val text = attached?.textContent
                    if (text.isNullOrBlank()) {
                        postLocalNotice(action.userLine, "Attach a `.md`, `.txt`, or `.zip` skill file first, then run `/install`.")
                    } else {
                        val res = SkillInstaller.installFromLocalFile(attached.displayName, text)
                        res.fold(
                            onSuccess = { parsed ->
                                val saved = app.skillStore.saveSkill(parsed)
                                val updatedIds = if (action.autoPlug) (activeSkillIds + saved.id).distinct() else activeSkillIds
                                if (action.autoPlug) updateCurrentChatSkills(updatedIds)
                                val tok = SkillTokenEstimator.format(saved.estimatedTokens)
                                postLocalNotice(
                                    action.userLine,
                                    "### Imported ${saved.name} (`${saved.id}`)\n" +
                                        "Saved privately inside app storage (`$tok`). " +
                                        if (action.autoPlug) "Plugged into this chat." else "Run `/plug ${saved.id}` to activate here.",
                                    updatedSkillIds = updatedIds
                                )
                            },
                            onFailure = { err ->
                                postLocalNotice(action.userLine, "**Import failed:** ${err.message ?: "Invalid skill file"}")
                            }
                        )
                    }
                    return
                }
                is SlashAction.CompactSkill -> {
                    draft = ""
                    compactSkillWithAi(action.skill, userCommandLine = action.userLine)
                    return
                }
                is SlashAction.RunPluginCommand -> {
                    if (activeState == null || activeModel.isBlank()) {
                        Toast.makeText(context, "Add an API key in Keys first to run /${action.command.name}", Toast.LENGTH_SHORT).show()
                        return
                    }
                    draft = ""
                    pendingAttachment = null
                    val promptBody = action.userArgs.ifBlank {
                        "Execute /${action.command.name} on the current conversation context."
                    }
                    dispatchPrompt(
                        promptText = promptBody,
                        attached = attached,
                        historyToInclude = bubbles,
                        oneTurnCommand = action.skill to action.command,
                        displayOverride = action.userLine
                    )
                    return
                }
                is SlashAction.RunWithReference -> {
                    if (activeState == null || activeModel.isBlank()) {
                        Toast.makeText(context, "Add an API key in Keys first to use /ref", Toast.LENGTH_SHORT).show()
                        return
                    }
                    draft = ""
                    pendingAttachment = null
                    dispatchPrompt(
                        promptText = action.userArgs,
                        attached = attached,
                        historyToInclude = bubbles,
                        oneTurnReference = action.skill to action.refDoc,
                        displayOverride = action.userLine
                    )
                    return
                }
                SlashAction.NotACommand -> Unit
            }
        }

        if (activeState == null || activeModel.isBlank()) return
        draft = ""
        pendingAttachment = null
        dispatchPrompt(
            promptText = promptText,
            attached = attached,
            historyToInclude = bubbles
        )
    }

    val lastBubbleLength = bubbles.lastOrNull()?.content?.length ?: 0
    LaunchedEffect(bubbles.size, sessionId) {
        if (bubbles.isNotEmpty()) {
            listState.animateScrollToItem(bubbles.lastIndex)
        }
    }
    LaunchedEffect(lastBubbleLength) {
        if (isCurrentSessionSending && isNearBottom && bubbles.isNotEmpty()) {
            listState.scrollToItem(bubbles.lastIndex, scrollOffset = Int.MAX_VALUE / 2)
        }
    }

    val userBubbleShape = remember {
        RoundedCornerShape(
            topStart = ConcentricTokens.HeroCardRadius,
            topEnd = ConcentricTokens.HeroCardRadius,
            bottomStart = ConcentricTokens.HeroCardRadius,
            bottomEnd = 8.dp
        )
    }
    val userBubbleBorder = remember {
        Brush.verticalGradient(listOf(ZenColors.HairlineTop, ZenColors.HairlineMid, ZenColors.HairlineBottom))
    }
    val composerShape = remember { RoundedCornerShape(ConcentricTokens.NavDockRadius) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ZenColors.VoidBlack)
            .statusBarsPadding()
            .imePadding()
            .padding(bottom = if (isImeVisible) 6.dp else 96.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .onGloballyPositioned { coords ->
                    val rect = coords.boundsInRoot()
                    val prev = lastTopBarRect
                    val changed = prev == null ||
                        abs(prev.left - rect.left) > 0.5f ||
                        abs(prev.top - rect.top) > 0.5f ||
                        abs(prev.right - rect.right) > 0.5f ||
                        abs(prev.bottom - rect.bottom) > 0.5f
                    if (changed) {
                        lastTopBarRect = rect
                        onRegisterAnchor(TourAnchors.CHAT_TOP_BAR, rect)
                    }
                }
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .heightIn(min = 40.dp)
                        .clip(RoundedCornerShape(ConcentricTokens.ChipRadius))
                        .background(
                            if (otherRunningTasks.isNotEmpty()) ZenColors.AccentAmberContainer
                            else ZenColors.SurfaceCard
                        )
                        .border(
                            1.dp,
                            if (otherRunningTasks.isNotEmpty()) ZenColors.AccentAmber.copy(alpha = 0.55f)
                            else ZenColors.HairlineMid,
                            RoundedCornerShape(ConcentricTokens.ChipRadius)
                        )
                        .tactilePress { showHistorySheet = true }
                        .padding(horizontal = 11.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = ZenIcons.History,
                            contentDescription = "Chat History",
                            tint = if (otherRunningTasks.isNotEmpty()) ZenColors.AccentAmber else ZenColors.TextPrimary,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = if (otherRunningTasks.isNotEmpty())
                                "${savedSessions.size} • ${otherRunningTasks.size}"
                            else "${savedSessions.size}",
                            style = ZenType.MonoBadge.copy(
                                color = if (otherRunningTasks.isNotEmpty()) ZenColors.AccentAmber else ZenColors.TextPrimary
                            )
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 40.dp)
                        .clip(RoundedCornerShape(ConcentricTokens.ChipRadius))
                        .background(ZenColors.SurfaceCard)
                        .border(1.dp, ZenColors.HairlineTop, RoundedCornerShape(ConcentricTokens.ChipRadius))
                        .tactilePress(enabled = activeState != null) {
                            activeState?.let { pickerProvider = it.spec }
                        }
                        .padding(horizontal = 11.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f, fill = false),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = if (activeModel.isNotBlank()) activeModel.substringAfterLast('/')
                            else "Add a free key",
                            style = ZenType.CardTitle.copy(fontSize = 13.sp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (currentSession != null) {
                            Text(
                                text = currentSession.title,
                                style = ZenType.MicroLabel.copy(color = ZenColors.TextTertiary),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Icon(
                        imageVector = ZenIcons.ChevronDown,
                        contentDescription = "Pick Model",
                        tint = ZenColors.TextSecondary,
                        modifier = Modifier
                            .padding(start = 3.dp)
                            .size(14.dp)
                    )
                }

                // Local Skills Manager Button
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(
                            if (activeSkills.isNotEmpty()) ZenColors.AccentMintContainer else ZenColors.SurfaceCard
                        )
                        .border(
                            1.dp,
                            if (activeSkills.isNotEmpty()) ZenColors.AccentMint.copy(alpha = 0.55f) else ZenColors.HairlineMid,
                            CircleShape
                        )
                        .tactilePress { showSkillsSheet = true },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = ZenIcons.Spark,
                        contentDescription = "Local Skills & Plugins",
                        tint = if (activeSkills.isNotEmpty()) ZenColors.AccentMint else ZenColors.TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    if (activeSkills.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .offset(x = (-5).dp, y = 5.dp)
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(ZenColors.AccentMint)
                        )
                    }
                }

                if (currentSession != null) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(ZenColors.SurfaceCard)
                            .border(1.dp, ZenColors.HairlineMid, CircleShape)
                            .tactilePress { renamingSession = currentSession },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = ZenIcons.Edit,
                            contentDescription = "Rename Chat",
                            tint = ZenColors.TextSecondary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(ZenColors.AccentMintContainer)
                        .border(1.dp, ZenColors.AccentMint.copy(alpha = 0.45f), CircleShape)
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

            if (validFavorites.isNotEmpty() || connectedStates.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    validFavorites.forEach { fav ->
                        val isCurrent = activeState?.spec?.id == fav.providerId && activeModel == fav.modelId
                        val isBusyOther = "${fav.providerId}::${fav.modelId}" in busyModelKeysOther
                        Row(
                            modifier = Modifier
                                .heightIn(min = 34.dp)
                                .clip(RoundedCornerShape(ConcentricTokens.ChipRadius))
                                .background(
                                    if (isCurrent) ZenExtendedColors.FavoriteGoldContainer
                                    else ZenColors.SurfaceLowest
                                )
                                .border(
                                    1.dp,
                                    if (isCurrent) ZenExtendedColors.FavoriteGold.copy(alpha = 0.65f)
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
                                tint = ZenExtendedColors.FavoriteGold,
                                modifier = Modifier.size(11.dp)
                            )
                            Text(
                                text = fav.modelId.substringAfterLast('/'),
                                style = ZenType.MicroLabel.copy(
                                    color = if (isCurrent) ZenExtendedColors.FavoriteGold else ZenColors.TextPrimary
                                ),
                                maxLines = 1
                            )
                            if (isBusyOther) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(ZenColors.AccentAmber)
                                )
                            }
                        }
                    }

                    connectedStates.forEach { st ->
                        val active = activeState?.spec?.id == st.spec.id
                        val accent = Color(st.spec.accentHex)
                        val provHasBusy = otherRunningTasks.any { it.providerId == st.spec.id }
                        Row(
                            modifier = Modifier
                                .heightIn(min = 34.dp)
                                .clip(RoundedCornerShape(ConcentricTokens.ChipRadius))
                                .background(if (active) accent.copy(alpha = 0.16f) else ZenColors.SurfaceLowest)
                                .border(
                                    1.dp,
                                    if (active) accent.copy(alpha = 0.55f) else ZenColors.HairlineMid,
                                    RoundedCornerShape(ConcentricTokens.ChipRadius)
                                )
                                .tactilePress {
                                    val allowedModels = st.availableModels.filterNot {
                                        app.appPrefs.isModelBlocked(st.spec.id, it)
                                    }
                                    val pick = allowedModels.firstOrNull { "${st.spec.id}::$it" !in busyModelKeysOther }
                                        ?: allowedModels.firstOrNull().orEmpty()
                                    app.appPrefs.setActiveSelection(st.spec.id, pick)
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(if (provHasBusy) ZenColors.AccentAmber else accent)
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

            if (activeSkills.isNotEmpty() || sessionProjectFiles.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    activeSkills.forEach { skill ->
                        Row(
                            modifier = Modifier
                                .heightIn(min = 30.dp)
                                .clip(RoundedCornerShape(ConcentricTokens.ChipRadius))
                                .background(ZenColors.AccentMintContainer)
                                .border(
                                    1.dp,
                                    ZenColors.AccentMint.copy(alpha = 0.4f),
                                    RoundedCornerShape(ConcentricTokens.ChipRadius)
                                )
                                .tactilePress { showSkillsSheet = true }
                                .padding(start = 10.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = ZenIcons.Spark,
                                contentDescription = null,
                                tint = ZenColors.AccentMint,
                                modifier = Modifier.size(11.dp)
                            )
                            Text(
                                text = "${skill.id} • ${SkillTokenEstimator.format(skill.estimatedTokens)}",
                                style = ZenType.MonoBadge.copy(
                                    fontSize = 11.sp,
                                    color = ZenColors.AccentMint
                                ),
                                maxLines = 1
                            )
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .tactilePress {
                                        unplugSkillFromCurrentChat(skill.id)
                                        Toast.makeText(context, "Unplugged ${skill.name}", Toast.LENGTH_SHORT).show()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = ZenIcons.Close,
                                    contentDescription = "Unplug ${skill.name}",
                                    tint = ZenColors.AccentMint.copy(alpha = 0.85f),
                                    modifier = Modifier.size(11.dp)
                                )
                            }
                        }
                    }

                    if (sessionProjectFiles.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .heightIn(min = 30.dp)
                                .clip(RoundedCornerShape(ConcentricTokens.ChipRadius))
                                .background(ZenExtendedColors.AccentBlueContainer)
                                .border(
                                    1.dp,
                                    ZenColors.AccentBlue.copy(alpha = 0.45f),
                                    RoundedCornerShape(ConcentricTokens.ChipRadius)
                                )
                                .tactilePress { showProjectFilesSheet = true }
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = ZenExtendedIcons.FileCode,
                                contentDescription = null,
                                tint = ZenColors.AccentBlue,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = "Project ZIP (${sessionProjectFiles.size})",
                                style = ZenType.MonoBadge.copy(
                                    fontSize = 11.sp,
                                    color = ZenColors.AccentBlue
                                ),
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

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
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                if (bubbles.isEmpty()) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 40.dp, bottom = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = if (settings.profile.username.isNotBlank())
                                    "Hi ${settings.profile.username}"
                                else "ZenRoute",
                                style = ZenType.DisplayHero.copy(color = ZenColors.AccentMint)
                            )
                            Text(
                                text = "What would you like to build or explore today?",
                                style = ZenType.SectionTitle.copy(color = ZenColors.TextSecondary)
                            )
                            Text(
                                text = "Type / to install or plug local GitHub skills per chat (0 tokens), switch models mid-chat without losing plugins, and export multi-folder websites as .ZIP.",
                                style = ZenType.Body,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                    }
                }

                items(bubbles, key = { it.id }) { bubble ->
                    val isUser = bubble.role == "user"
                    if (isUser) {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.CenterEnd
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth(if (bubble.isLocalNotice) 0.78f else 0.84f)
                                    .clip(userBubbleShape)
                                    .background(
                                        if (bubble.isLocalNotice) ZenColors.SurfaceCard
                                        else ZenExtendedColors.SurfaceUserBubble
                                    )
                                    .border(
                                        1.dp,
                                        if (bubble.isLocalNotice) {
                                            Brush.verticalGradient(
                                                listOf(
                                                    ZenColors.AccentMint.copy(alpha = 0.45f),
                                                    ZenColors.AccentMint.copy(alpha = 0.14f)
                                                )
                                            )
                                        } else userBubbleBorder,
                                        userBubbleShape
                                    )
                                    .padding(horizontal = 15.dp, vertical = 11.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                if (bubble.attachmentSummary.isNotBlank()) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(
                                            imageVector = ZenIcons.Attach,
                                            contentDescription = null,
                                            tint = ZenColors.AccentBlue,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            text = bubble.attachmentSummary,
                                            style = ZenType.MicroLabel.copy(color = ZenColors.AccentBlue),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Text(
                                    text = bubble.content,
                                    style = if (bubble.isLocalNotice) {
                                        ZenType.MonoBadge.copy(fontSize = 13.sp, color = ZenColors.AccentMint)
                                    } else ZenExtendedType.ChatUserBody
                                )
                            }
                        }
                    } else if (bubble.isLocalNotice) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(ConcentricTokens.HeroInnerRadius))
                                .background(ZenColors.SurfaceCard)
                                .border(1.dp, ZenColors.HairlineMid, RoundedCornerShape(ConcentricTokens.HeroInnerRadius))
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = ZenIcons.Spark,
                                    contentDescription = null,
                                    tint = ZenColors.AccentMint,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "ZENROUTE LOCAL • 0 TOKENS",
                                    style = ZenType.MicroLabel.copy(color = ZenColors.AccentMint)
                                )
                            }
                            MarkdownText(markdown = bubble.content)
                        }
                    } else {
                        val bubbleIndex = bubbles.indexOfFirst { it.id == bubble.id }
                        val precedingUserMsg = if (bubbleIndex > 0) bubbles[bubbleIndex - 1] else null

                        AssistantFullWidthMessage(
                            bubble = bubble,
                            canRetry = !isCurrentSessionSending && precedingUserMsg?.role == "user" && !precedingUserMsg.isLocalNotice,
                            isInstallingSkill = isInstallingSkill,
                            onRetry = {
                                if (precedingUserMsg != null) {
                                    val priorHistory = if (bubbleIndex >= 2) bubbles.subList(0, bubbleIndex - 1) else emptyList()
                                    val retryPrompt = precedingUserMsg.apiContextText.ifBlank { precedingUserMsg.content }
                                    dispatchPrompt(
                                        promptText = retryPrompt,
                                        attached = null,
                                        historyToInclude = priorHistory
                                    )
                                }
                            },
                            onSwitchModel = { activeState?.let { pickerProvider = it.spec } },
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
                                    Toast.makeText(context, "Copied ${file.relativePath}", Toast.LENGTH_SHORT).show()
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
                                val zipName = "zenroute_project_${System.currentTimeMillis() % 10000}.zip"
                                val res = FileExportHelper.saveToDownloads(
                                    context, zipName, "application/zip", zipBytes
                                )
                                Toast.makeText(
                                    context,
                                    res.fold({ "Saved ZIP: $it" }, { it.message ?: "ZIP failed" }),
                                    Toast.LENGTH_LONG
                                ).show()
                            },
                            onInstallSkillRequest = { req, autoPlug ->
                                installFromSkillRequest(req, autoPlug)
                            }
                        )
                    }
                }
            }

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
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(ZenExtendedColors.SurfaceScrollFab)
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
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }

        if (slashSuggestions.isNotEmpty() && !isCurrentSessionSending) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(ConcentricTokens.HeroInnerRadius))
                    .background(ZenColors.SurfaceSheet)
                    .border(1.dp, ZenColors.HairlineTop, RoundedCornerShape(ConcentricTokens.HeroInnerRadius))
                    .padding(vertical = 4.dp)
            ) {
                slashSuggestions.take(5).forEach { sug ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .tactilePress { draft = sug.insertText }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = sug.label,
                            style = ZenType.MonoBadge.copy(color = ZenColors.AccentMint),
                            maxLines = 1
                        )
                        Text(
                            text = sug.detail,
                            style = ZenType.Body.copy(fontSize = 12.sp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = sug.badge,
                            style = ZenType.MicroLabel.copy(
                                fontSize = 10.sp,
                                color = ZenColors.TextTertiary
                            ),
                            maxLines = 1
                        )
                    }
                }
            }
        }

        if (isInstallingSkill || isCompactingSkill || isReadingAttachment) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(ConcentricTokens.InnerCardRadius + 2.dp))
                    .background(ZenColors.SurfaceCardHigh)
                    .border(
                        1.dp,
                        ZenColors.AccentMint.copy(alpha = 0.45f),
                        RoundedCornerShape(ConcentricTokens.InnerCardRadius + 2.dp)
                    )
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CircularProgressIndicator(
                    color = ZenColors.AccentMint,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = when {
                        isInstallingSkill -> "Installing skill into private app storage..."
                        isCompactingSkill -> "Compacting skill rules with AI..."
                        else -> "Reading attachment..."
                    },
                    style = ZenType.MonoBadge.copy(color = ZenColors.AccentMint)
                )
            }
        }

        pendingAttachment?.let { att ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(ConcentricTokens.InnerCardRadius + 2.dp))
                    .background(ZenColors.SurfaceCardHigh)
                    .border(
                        1.dp,
                        ZenColors.AccentBlue.copy(alpha = 0.45f),
                        RoundedCornerShape(ConcentricTokens.InnerCardRadius + 2.dp)
                    )
                    .padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = ZenIcons.Attach,
                    contentDescription = null,
                    tint = ZenColors.AccentBlue,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = "${att.displayName} (${FileExportHelper.formatBytes(att.sizeBytes)})",
                    style = ZenType.MonoBadge.copy(color = ZenColors.AccentBlue),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .heightIn(min = 38.dp)
                        .clip(RoundedCornerShape(ConcentricTokens.ChipRadius))
                        .tactilePress { pendingAttachment = null }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Remove",
                        style = ZenType.MicroLabel.copy(color = ZenColors.AccentCoral)
                    )
                }
            }
        }

        val composerBorderBrush = remember(isCurrentSessionSending) {
            if (isCurrentSessionSending) {
                Brush.verticalGradient(
                    listOf(ZenColors.AccentCoral.copy(alpha = 0.6f), ZenColors.AccentCoral.copy(alpha = 0.25f))
                )
            } else {
                Brush.verticalGradient(
                    listOf(ZenColors.HairlineTop, ZenColors.HairlineMid, ZenColors.HairlineBottom)
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp)
                .clip(composerShape)
                .background(ZenExtendedColors.SurfaceComposer)
                .border(width = 1.dp, brush = composerBorderBrush, shape = composerShape)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(if (pendingAttachment != null) ZenExtendedColors.AccentBlueContainer else Color.Transparent)
                    .tactilePress(enabled = !isCurrentSessionSending && !isReadingAttachment) {
                        filePickerLauncher.launch(arrayOf("*/*"))
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = ZenIcons.Attach,
                    contentDescription = "Attach File",
                    tint = if (pendingAttachment != null) ZenColors.AccentBlue else ZenColors.TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (draft.isEmpty()) {
                    Text(
                        text = when {
                            isCurrentSessionSending -> "Streaming — tap + for new chat or stop"
                            activeModel.isNotBlank() -> "Ask ${activeModel.substringAfterLast('/')} or type /..."
                            else -> "Type /install or add an API key in Keys..."
                        },
                        style = ZenExtendedType.ComposerPlaceholder,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    maxLines = 5,
                    cursorBrush = SolidColor(ZenColors.AccentMint),
                    textStyle = ZenExtendedType.ComposerInput,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (isCurrentSessionSending) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(ZenColors.AccentCoral)
                        .tactilePress(confirmHaptic = true) {
                            app.chatTaskManager.stopTask(sessionId)
                            Toast.makeText(context, "Stopped this chat", Toast.LENGTH_SHORT).show()
                        },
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
                val isZeroTokenCmd = SkillCommandRouter.isLocalZeroTokenCommand(draft)
                val hasInput = draft.isNotBlank() || pendingAttachment != null
                val canSend = hasInput &&
                    !isReadingAttachment &&
                    !isInstallingSkill &&
                    (isZeroTokenCmd || (activeState != null && activeModel.isNotBlank()))

                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(if (canSend) ZenColors.AccentMint else ZenExtendedColors.SurfaceDisabledButton)
                        .tactilePress(enabled = canSend, confirmHaptic = true) {
                            submitComposer()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = ZenExtendedIcons.Send,
                        contentDescription = "Send Prompt",
                        tint = if (canSend) ZenColors.VoidBlack else ZenColors.TextTertiary,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
    }

    pickerProvider?.let { spec ->
        ModelPickerDialog(
            app = app,
            provider = spec,
            selectedModelId = activeModel,
            onSelectModel = { model ->
                app.appPrefs.setActiveSelection(spec.id, model)
            },
            onDismiss = { pickerProvider = null },
            busyModelKeys = busyModelKeysOther
        )
    }

    if (showSkillsSheet) {
        SkillsManagerSheet(
            installedSkills = installedSkills,
            activeSkillIds = activeSkillIds,
            isInstalling = isInstallingSkill,
            isCompacting = isCompactingSkill,
            canCompactWithAi = activeState != null && activeModel.isNotBlank(),
            onInstallGitHubUrl = { url, autoPlug ->
                installGitHubSkill(url, autoPlug, userCommandLine = null)
            },
            onImportLocalFile = {
                skillImportLauncher.launch(arrayOf("*/*"))
            },
            onTogglePlug = { skill ->
                if (skill.id in activeSkillIds) {
                    unplugSkillFromCurrentChat(skill.id)
                    Toast.makeText(context, "Unplugged ${skill.name} from this chat", Toast.LENGTH_SHORT).show()
                } else {
                    plugSkillToCurrentChat(skill)
                    Toast.makeText(context, "Plugged ${skill.name} into this chat", Toast.LENGTH_SHORT).show()
                }
            },
            onCompactSkill = { skill ->
                compactSkillWithAi(skill, userCommandLine = null)
            },
            onInsertCommand = { cmd ->
                draft = cmd
            },
            onUninstallSkill = { skill ->
                uninstallSkillCompletely(skill)
                Toast.makeText(context, "Uninstalled ${skill.name}", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showSkillsSheet = false }
        )
    }

    if (showProjectFilesSheet) {
        ProjectFilesSheet(
            files = sessionProjectFiles,
            onDownloadZip = {
                val zipBytes = FileExportHelper.bundleAsZip(sessionProjectFiles)
                val slug = SkillTokenEstimator.slugify(currentSession?.title ?: "zenroute-project").take(28)
                val zipName = "${slug}_project.zip"
                val res = FileExportHelper.saveToDownloads(context, zipName, "application/zip", zipBytes)
                Toast.makeText(
                    context,
                    res.fold({ "Saved Project ZIP: $it" }, { it.message ?: "ZIP export failed" }),
                    Toast.LENGTH_LONG
                ).show()
            },
            onShareZip = {
                val zipBytes = FileExportHelper.bundleAsZip(sessionProjectFiles)
                val slug = SkillTokenEstimator.slugify(currentSession?.title ?: "zenroute-project").take(28)
                FileExportHelper.shareFile(context, "${slug}_project.zip", "application/zip", zipBytes)
            },
            onDownloadSingle = { file ->
                val res = FileExportHelper.saveToDownloads(context, file.filename, file.mimeType, file.bytes)
                Toast.makeText(
                    context,
                    res.fold({ "Saved: $it" }, { it.message ?: "Save failed" }),
                    Toast.LENGTH_SHORT
                ).show()
            },
            onDismiss = { showProjectFilesSheet = false }
        )
    }

    if (showHistorySheet) {
        ChatHistorySheet(
            sessions = savedSessions,
            activeSessionId = sessionId,
            activeTaskIds = activeTasks.keys,
            onSelectSession = { loadSession(it) },
            onRenameSession = { renamingSession = it },
            onDeleteSession = { sess ->
                app.chatTaskManager.stopTask(sess.id)
                app.chatHistoryStore.deleteSession(sess.id)
                if (sess.id == sessionId) startNewChat()
            },
            onClearAll = { confirmClearAll = true },
            onDismiss = { showHistorySheet = false }
        )
    }

    renamingSession?.let { target ->
        var newName by remember(target.id) { mutableStateOf(target.title) }
        AlertDialog(
            onDismissRequest = { renamingSession = null },
            containerColor = ZenColors.SurfaceSheet,
            titleContentColor = ZenColors.TextPrimary,
            textContentColor = ZenColors.TextPrimary,
            title = { Text("Rename Chat", style = ZenType.SectionTitle) },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    singleLine = true,
                    placeholder = { Text("Chat title", style = ZenType.Body) },
                    shape = RoundedCornerShape(ConcentricTokens.InnerCardRadius),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ZenColors.AccentMint,
                        unfocusedBorderColor = ZenColors.HairlineMid,
                        focusedTextColor = ZenColors.TextPrimary,
                        unfocusedTextColor = ZenColors.TextPrimary,
                        cursorColor = ZenColors.AccentMint,
                        focusedContainerColor = ZenColors.SurfaceLowest,
                        unfocusedContainerColor = ZenColors.SurfaceLowest
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (app.chatHistoryStore.renameSession(target.id, newName)) {
                            renamingSession = null
                        }
                    }
                ) {
                    Text("Save", style = ZenType.MicroLabel.copy(color = ZenColors.AccentMint))
                }
            },
            dismissButton = {
                TextButton(onClick = { renamingSession = null }) {
                    Text("Cancel", style = ZenType.MicroLabel.copy(color = ZenColors.TextSecondary))
                }
            }
        )
    }

    if (confirmClearAll) {
        AlertDialog(
            onDismissRequest = { confirmClearAll = false },
            containerColor = ZenColors.SurfaceSheet,
            titleContentColor = ZenColors.TextPrimary,
            textContentColor = ZenColors.TextSecondary,
            title = { Text("Clear all chats?", style = ZenType.SectionTitle) },
            text = {
                Text(
                    "This deletes all saved chat history from this device. Installed local skills stay untouched in private storage.",
                    style = ZenType.Body
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        activeTasks.keys.forEach { app.chatTaskManager.stopTask(it) }
                        app.chatHistoryStore.clearAll()
                        startNewChat()
                        confirmClearAll = false
                        showHistorySheet = false
                    }
                ) {
                    Text("Clear All", style = ZenType.MicroLabel.copy(color = ZenColors.AccentCoral))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearAll = false }) {
                    Text("Cancel", style = ZenType.MicroLabel.copy(color = ZenColors.TextSecondary))
                }
            }
        )
    }
}

@Composable
private fun AssistantFullWidthMessage(
    bubble: SavedChatMessage,
    canRetry: Boolean,
    isInstallingSkill: Boolean,
    onRetry: () -> Unit,
    onSwitchModel: () -> Unit,
    onCopyAll: () -> Unit,
    onSaveExt: (String, String) -> Unit,
    onCopyFile: (ExtractedFile) -> Unit,
    onDownloadFile: (ExtractedFile) -> Unit,
    onShareFile: (ExtractedFile) -> Unit,
    onDownloadZip: (List<ExtractedFile>) -> Unit,
    onInstallSkillRequest: (SkillInstallRequest, Boolean) -> Unit
) {
    val isLiveStatus = bubble.meta == "Routing..." || bubble.meta == "Thinking..." || bubble.meta == "Streaming..."
    val isError = bubble.meta == "Error"
    val isStopped = bubble.meta == "Stopped by user"
    var showThinking by remember(bubble.id) { mutableStateOf(false) }

    val parsed = remember(bubble.content) { ChatFileParser.parse(bubble.content) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (bubble.thinking.isNotBlank()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(ConcentricTokens.InnerCardRadius))
                    .background(ZenColors.SurfaceLowest)
                    .border(1.dp, ZenColors.HairlineMid, RoundedCornerShape(ConcentricTokens.InnerCardRadius))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 40.dp)
                        .tactilePress { showThinking = !showThinking }
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = ZenIcons.Spark,
                            contentDescription = null,
                            tint = ZenColors.AccentBlue,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = if (showThinking) "Hide reasoning" else "View reasoning",
                            style = ZenType.MicroLabel.copy(color = ZenColors.AccentBlue)
                        )
                    }
                    Icon(
                        imageVector = ZenIcons.ChevronDown,
                        contentDescription = null,
                        tint = ZenColors.TextTertiary,
                        modifier = Modifier
                            .size(14.dp)
                            .graphicsLayer { rotationZ = if (showThinking) 180f else 0f }
                    )
                }
                AnimatedVisibility(visible = showThinking) {
                    Text(
                        text = bubble.thinking,
                        style = ZenType.Body.copy(fontSize = 13.sp, lineHeight = 19.sp),
                        modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp)
                    )
                }
            }
        }

        when {
            isError -> {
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
                        text = "REQUEST FAILED",
                        style = ZenType.MicroLabel.copy(color = ZenColors.AccentCoral)
                    )
                    Text(
                        text = bubble.content,
                        style = ZenExtendedType.ChatUserBody
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (canRetry) {
                            ActionChipPill(
                                icon = ZenIcons.Refresh,
                                label = "Retry",
                                tint = ZenColors.AccentMint,
                                container = ZenColors.AccentMintContainer,
                                onClick = onRetry
                            )
                        }
                        ActionChipPill(
                            icon = ZenIcons.ChevronDown,
                            label = "Switch Model",
                            tint = ZenColors.TextPrimary,
                            container = ZenColors.SurfaceCardHigh,
                            onClick = onSwitchModel
                        )
                    }
                }
            }

            isLiveStatus && bubble.content.isBlank() -> {
                LiveStatusIndicator(label = bubble.meta)
            }

            else -> {
                SelectionContainer {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        parsed.segments.forEach { seg ->
                            when (seg) {
                                is ChatSegment.TextBlock -> MarkdownText(markdown = seg.text)
                                is ChatSegment.FileBlock -> ExtractedFileCard(
                                    file = seg.file,
                                    onCopy = { onCopyFile(seg.file) },
                                    onDownload = { onDownloadFile(seg.file) },
                                    onShare = { onShareFile(seg.file) }
                                )
                                is ChatSegment.SkillInstallBlock -> SkillInstallActionCard(
                                    request = seg.request,
                                    isInstalling = isInstallingSkill,
                                    onInstallAndPlug = { onInstallSkillRequest(seg.request, true) },
                                    onInstallOnly = { onInstallSkillRequest(seg.request, false) }
                                )
                            }
                        }
                    }
                }

                if (parsed.files.size > 1 && !isLiveStatus) {
                    Row(
                        modifier = Modifier
                            .heightIn(min = 42.dp)
                            .clip(RoundedCornerShape(ConcentricTokens.ChipRadius))
                            .background(ZenColors.AccentMintContainer)
                            .border(1.dp, ZenColors.AccentMint.copy(alpha = 0.45f), RoundedCornerShape(ConcentricTokens.ChipRadius))
                            .tactilePress(confirmHaptic = true) { onDownloadZip(parsed.files) }
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = ZenExtendedIcons.Download,
                            contentDescription = null,
                            tint = ZenColors.AccentMint,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "Download All ${parsed.files.size} Files (.ZIP)",
                            style = ZenType.MicroLabel.copy(color = ZenColors.AccentMint)
                        )
                    }
                }
            }
        }

        if (!isError) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isLiveStatus) {
                    LiveStatusIndicator(label = bubble.meta)
                } else {
                    if (bubble.content.isNotBlank()) {
                        ActionChipPill(
                            icon = ZenIcons.Copy,
                            label = "Copy",
                            tint = ZenColors.TextSecondary,
                            container = ZenColors.SurfaceCard,
                            onClick = onCopyAll
                        )
                        ActionChipPill(
                            icon = ZenExtendedIcons.Download,
                            label = ".md",
                            tint = ZenColors.TextSecondary,
                            container = ZenColors.SurfaceCard,
                            onClick = { onSaveExt("md", "text/markdown") }
                        )
                        ActionChipPill(
                            icon = ZenExtendedIcons.Download,
                            label = ".txt",
                            tint = ZenColors.TextSecondary,
                            container = ZenColors.SurfaceCard,
                            onClick = { onSaveExt("txt", "text/plain") }
                        )
                    }
                    if (isStopped && canRetry) {
                        ActionChipPill(
                            icon = ZenIcons.Refresh,
                            label = "Retry",
                            tint = ZenColors.AccentMint,
                            container = ZenColors.AccentMintContainer,
                            onClick = onRetry
                        )
                    }
                    if (bubble.meta.isNotBlank()) {
                        Text(
                            text = bubble.meta,
                            style = ZenType.MonoBadge.copy(color = ZenColors.TextTertiary),
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SkillInstallActionCard(
    request: SkillInstallRequest,
    isInstalling: Boolean,
    onInstallAndPlug: () -> Unit,
    onInstallOnly: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ConcentricTokens.HeroInnerRadius))
            .background(ZenColors.SurfaceCard)
            .border(1.dp, ZenColors.AccentMint.copy(alpha = 0.45f), RoundedCornerShape(ConcentricTokens.HeroInnerRadius))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Icon(
                imageVector = ZenIcons.Spark,
                contentDescription = null,
                tint = ZenColors.AccentMint,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = "INSTALL ZENROUTE SKILL (PRIVATE STORAGE)",
                style = ZenType.MicroLabel.copy(color = ZenColors.AccentMint)
            )
        }

        Text(
            text = request.url ?: request.name ?: "Custom Skill",
            style = ZenType.MonoBadge.copy(color = ZenColors.TextPrimary),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        if (!request.description.isNullOrBlank()) {
            Text(
                text = request.description,
                style = ZenType.Body.copy(fontSize = 13.sp)
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .heightIn(min = 40.dp)
                    .clip(RoundedCornerShape(ConcentricTokens.ChipRadius))
                    .background(ZenColors.AccentMint)
                    .tactilePress(enabled = !isInstalling, confirmHaptic = true, onClick = onInstallAndPlug)
                    .padding(horizontal = 14.dp, vertical = 9.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (isInstalling) "Installing..." else "Install & Plug Here",
                    style = ZenType.MicroLabel.copy(color = ZenColors.VoidBlack)
                )
            }

            Box(
                modifier = Modifier
                    .heightIn(min = 40.dp)
                    .clip(RoundedCornerShape(ConcentricTokens.ChipRadius))
                    .background(ZenColors.SurfaceCardHigh)
                    .border(1.dp, ZenColors.HairlineTop, RoundedCornerShape(ConcentricTokens.ChipRadius))
                    .tactilePress(enabled = !isInstalling, onClick = onInstallOnly)
                    .padding(horizontal = 14.dp, vertical = 9.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Install Only",
                    style = ZenType.MicroLabel.copy(color = ZenColors.TextPrimary)
                )
            }
        }
    }
}

@Composable
private fun LiveStatusIndicator(label: String) {
    val infinite = rememberInfiniteTransition(label = "liveDot")
    val alpha by infinite.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 750),
            repeatMode = RepeatMode.Reverse
        ),
        label = "liveDotAlpha"
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        modifier = Modifier.padding(vertical = 4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(ZenColors.AccentMint.copy(alpha = alpha))
        )
        Text(
            text = label,
            style = ZenType.MonoBadge.copy(color = ZenColors.AccentMint)
        )
    }
}

@Composable
private fun ActionChipPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    container: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .heightIn(min = 38.dp)
            .clip(RoundedCornerShape(ConcentricTokens.ChipRadius))
            .background(container)
            .border(1.dp, ZenColors.HairlineMid, RoundedCornerShape(ConcentricTokens.ChipRadius))
            .tactilePress(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(13.dp)
        )
        Text(
            text = label,
            style = ZenType.MicroLabel.copy(color = tint)
        )
    }
}

@Composable
private fun ExtractedFileCard(
    file: ExtractedFile,
    onCopy: () -> Unit,
    onDownload: () -> Unit,
    onShare: () -> Unit
) {
    val shape = remember { RoundedCornerShape(ConcentricTokens.HeroInnerRadius) }
    val bitmap = remember(file.bytes, file.isImage) {
        if (file.isImage) {
            runCatching { BitmapFactory.decodeByteArray(file.bytes, 0, file.bytes.size)?.asImageBitmap() }.getOrNull()
        } else null
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(ZenExtendedColors.SurfaceCodeBlock)
            .border(1.dp, ZenColors.HairlineMid, shape)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(ZenExtendedColors.SurfaceTableHeader)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = ZenExtendedIcons.FileCode,
                    contentDescription = null,
                    tint = ZenColors.AccentMint,
                    modifier = Modifier.size(15.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = file.relativePath.ifBlank { file.filename },
                        style = ZenType.MonoBadge.copy(color = ZenColors.TextPrimary),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${file.extension.uppercase()} • ${FileExportHelper.formatBytes(file.bytes.size)}",
                        style = ZenType.MicroLabel.copy(color = ZenColors.TextTertiary)
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (file.textPreview != null) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(ZenColors.SurfaceCardHigh)
                            .tactilePress(onClick = onCopy),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = ZenIcons.Copy,
                            contentDescription = "Copy file",
                            tint = ZenColors.TextPrimary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(ZenColors.AccentMintContainer)
                        .tactilePress(confirmHaptic = true, onClick = onDownload),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = ZenExtendedIcons.Download,
                        contentDescription = "Download file",
                        tint = ZenColors.AccentMint,
                        modifier = Modifier.size(15.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(ZenColors.SurfaceCardHigh)
                        .tactilePress(onClick = onShare),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = ZenExtendedIcons.Share,
                        contentDescription = "Share file",
                        tint = ZenColors.AccentBlue,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }

        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = file.filename,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 240.dp)
                    .padding(10.dp)
                    .clip(RoundedCornerShape(10.dp))
            )
        } else if (!file.textPreview.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 260.dp)
                    .horizontalScroll(rememberScrollState())
                    .padding(12.dp)
            ) {
                Text(
                    text = file.textPreview.take(4000) + if (file.textPreview.length > 4000) "\n… (tap Download for full file)" else "",
                    style = ZenType.MonoBadge.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp,
                        color = ZenExtendedColors.TextReadingPrimary
                    )
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChatHistorySheet(
    sessions: List<ChatSession>,
    activeSessionId: String,
    activeTaskIds: Set<String>,
    onSelectSession: (ChatSession) -> Unit,
    onRenameSession: (ChatSession) -> Unit,
    onDeleteSession: (ChatSession) -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val screenHeightDp = LocalConfiguration.current.screenHeightDp
    val listMaxHeight = remember(screenHeightDp) {
        (screenHeightDp * 0.52f).dp.coerceIn(260.dp, 500.dp)
    }
    val timeFmt = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ZenColors.SurfaceSheet,
        contentColor = ZenColors.TextPrimary,
        shape = RoundedCornerShape(topStart = ConcentricTokens.SheetRadius, topEnd = ConcentricTokens.SheetRadius),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 8.dp)
                    .width(40.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(ConcentricTokens.ChipRadius))
                    .background(ZenColors.HairlineTop)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = ConcentricTokens.ScreenHorizontalPad)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Chat History", style = ZenType.SectionTitle)
                    Text(
                        text = "${sessions.size} saved conversations",
                        style = ZenType.MicroLabel.copy(color = ZenColors.TextSecondary)
                    )
                }
                if (sessions.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .clip(RoundedCornerShape(ConcentricTokens.ChipRadius))
                            .background(ZenColors.AccentCoralContainer)
                            .border(1.dp, ZenColors.AccentCoral.copy(alpha = 0.45f), RoundedCornerShape(ConcentricTokens.ChipRadius))
                            .tactilePress(onClick = onClearAll)
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Clear All",
                            style = ZenType.MicroLabel.copy(color = ZenColors.AccentCoral)
                        )
                    }
                }
            }

            if (sessions.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(ConcentricTokens.HeroInnerRadius))
                        .background(ZenColors.SurfaceLowest)
                        .border(1.dp, ZenColors.HairlineMid, RoundedCornerShape(ConcentricTokens.HeroInnerRadius))
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("No saved chats yet. Start a conversation to see it here.", style = ZenType.Body)
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = listMaxHeight),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(sessions, key = { it.id }) { sess ->
                        val isActive = sess.id == activeSessionId
                        val isRunning = sess.id in activeTaskIds
                        val skillLabel = if (sess.activeSkillIds.isNotEmpty()) {
                            " • ${sess.activeSkillIds.joinToString(",")}"
                        } else ""
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(ConcentricTokens.HeroInnerRadius))
                                .background(if (isActive) ZenColors.AccentMintContainer else ZenColors.SurfaceLowest)
                                .border(
                                    1.dp,
                                    when {
                                        isRunning -> ZenColors.AccentAmber.copy(alpha = 0.55f)
                                        isActive -> ZenColors.AccentMint.copy(alpha = 0.5f)
                                        else -> ZenColors.HairlineMid
                                    },
                                    RoundedCornerShape(ConcentricTokens.HeroInnerRadius)
                                )
                                .tactilePress { onSelectSession(sess) }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (isRunning) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(ZenColors.AccentAmber)
                                        )
                                    }
                                    Text(
                                        text = sess.title,
                                        style = ZenType.CardTitle.copy(
                                            fontSize = 14.sp,
                                            color = if (isActive) ZenColors.AccentMint else ZenColors.TextPrimary
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = "${sess.messages.size} msgs • ${timeFmt.format(Date(sess.updatedAtMs))}" +
                                        skillLabel +
                                        if (isRunning) " • Streaming" else "",
                                    style = ZenType.MonoBadge.copy(color = ZenColors.TextTertiary),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(ZenColors.SurfaceCardHigh)
                                    .tactilePress { onRenameSession(sess) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = ZenIcons.Edit,
                                    contentDescription = "Rename Chat",
                                    tint = ZenColors.TextSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(ZenColors.AccentCoralContainer)
                                    .tactilePress(confirmHaptic = true) { onDeleteSession(sess) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = ZenExtendedIcons.Trash,
                                    contentDescription = "Delete Chat",
                                    tint = ZenColors.AccentCoral,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
        }
    }
}
