package com.zenroute.router.ui.screens

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.zenroute.router.ZenRouteApp
import com.zenroute.router.core.AppPrefs
import com.zenroute.router.core.ProviderRuntimeState
import com.zenroute.router.core.ProviderSpec
import com.zenroute.router.ui.components.ExpressiveSurface
import com.zenroute.router.ui.components.ModelPickerDialog
import com.zenroute.router.ui.components.ProviderHealthRing
import com.zenroute.router.ui.onboarding.TourAnchors
import com.zenroute.router.ui.theme.ConcentricTokens
import com.zenroute.router.ui.theme.ZenColors
import com.zenroute.router.ui.theme.ZenIcons
import com.zenroute.router.ui.theme.ZenType
import com.zenroute.router.ui.theme.staggeredEntrance
import com.zenroute.router.ui.theme.tactilePress
import kotlinx.coroutines.launch

private enum class ProviderFilter(val label: String) {
    ALL("All"),
    CONNECTED("Connected"),
    PRIVATE("Private")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProvidersScreen(
    app: ZenRouteApp,
    onRegisterAnchor: (String, Rect) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val providerStates by app.cooldownManager.states.collectAsState()
    val settings by app.appPrefs.settings.collectAsState()

    var editingState by remember { mutableStateOf<ProviderRuntimeState?>(null) }
    var modelPickerSpec by remember { mutableStateOf<ProviderSpec?>(null) }
    var showAddCustom by remember { mutableStateOf(false) }
    var showBackupDialog by remember { mutableStateOf(false) }
    var activeFilter by remember { mutableStateOf(ProviderFilter.ALL) }

    val connectedCount = providerStates.count { it.hasKey }
    val privateCount = providerStates.count { it.spec.strictPrivacySafe }

    val filteredStates = remember(providerStates, activeFilter) {
        providerStates
            .filter { st ->
                when (activeFilter) {
                    ProviderFilter.ALL -> true
                    ProviderFilter.CONNECTED -> st.hasKey
                    ProviderFilter.PRIVATE -> st.spec.strictPrivacySafe
                }
            }
            .sortedByDescending { it.hasKey }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ZenColors.VoidBlack)
            .statusBarsPadding(),
        contentPadding = PaddingValues(
            start = ConcentricTokens.ScreenHorizontalPad,
            end = ConcentricTokens.ScreenHorizontalPad,
            top = 12.dp,
            bottom = 112.dp
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { onRegisterAnchor(TourAnchors.PROVIDERS_HEADER, it.boundsInRoot()) }
                    .staggeredEntrance(0),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "$connectedCount CONNECTED • HARDWARE ENCRYPTED",
                            style = ZenType.MicroLabel.copy(color = ZenColors.AccentMint)
                        )
                        Text(text = "AI Providers", style = ZenType.DisplayHero)
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(ConcentricTokens.ChipRadius))
                                .background(ZenColors.SurfaceCardHigh)
                                .border(1.dp, ZenColors.HairlineTop, RoundedCornerShape(ConcentricTokens.ChipRadius))
                                .tactilePress { showBackupDialog = true }
                                .padding(horizontal = 12.dp, vertical = 9.dp)
                        ) {
                            Text(text = "Backup", style = ZenType.MicroLabel.copy(color = ZenColors.TextPrimary))
                        }
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(ConcentricTokens.ChipRadius))
                                .background(ZenColors.AccentMint)
                                .tactilePress(confirmHaptic = true) { showAddCustom = true },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = ZenIcons.Plus,
                                contentDescription = "Add Custom Provider",
                                tint = ZenColors.VoidBlack,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                // Filter Pills
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ProviderFilter.entries.forEach { tab ->
                        val active = activeFilter == tab
                        val label = when (tab) {
                            ProviderFilter.ALL -> "${tab.label} (${providerStates.size})"
                            ProviderFilter.CONNECTED -> "${tab.label} ($connectedCount)"
                            ProviderFilter.PRIVATE -> "${tab.label} ($privateCount)"
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(ConcentricTokens.ChipRadius))
                                .background(if (active) ZenColors.AccentMintContainer else ZenColors.SurfaceCard)
                                .border(
                                    1.dp,
                                    if (active) ZenColors.AccentMint.copy(alpha = 0.5f) else ZenColors.HairlineMid,
                                    RoundedCornerShape(ConcentricTokens.ChipRadius)
                                )
                                .tactilePress { activeFilter = tab }
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = label,
                                style = ZenType.MicroLabel.copy(
                                    color = if (active) ZenColors.AccentMint else ZenColors.TextSecondary
                                )
                            )
                        }
                    }
                }
            }
        }

        if (filteredStates.isEmpty()) {
            item {
                ExpressiveSurface(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("No Connected Keys Yet", style = ZenType.CardTitle)
                        Text(
                            "Switch to All and tap any free provider (Groq, Gemini, OpenRouter) to paste your first key.",
                            style = ZenType.Body
                        )
                    }
                }
            }
        }

        itemsIndexed(filteredStates, key = { _, item -> item.spec.id }) { idx, state ->
            val accent = Color(state.spec.accentHex)
            val favCount = settings.favorites.count { it.providerId == state.spec.id }

            ExpressiveSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .staggeredEntrance(idx + 1)
                    .tactilePress { editingState = state },
                accentGlow = if (state.hasKey) accent else null
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ProviderHealthRing(
                            hasKey = state.hasKey,
                            cooldownProgress = state.cooldownProgress(),
                            cooldownSec = state.cooldownRemainingSec(),
                            accentColor = accent
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(text = state.spec.name, style = ZenType.CardTitle)
                                if (state.spec.strictPrivacySafe) {
                                    Text(
                                        text = "PRIVATE",
                                        style = ZenType.MicroLabel.copy(color = ZenColors.AccentBlue),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(ZenColors.AccentBlueContainer)
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(text = state.spec.tagline, style = ZenType.Body)
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(ConcentricTokens.ChipRadius))
                                .background(
                                    if (state.hasKey) accent.copy(alpha = 0.16f)
                                    else ZenColors.SurfaceElevated
                                )
                                .border(
                                    1.dp,
                                    if (state.hasKey) accent.copy(alpha = 0.4f) else ZenColors.HairlineTop,
                                    RoundedCornerShape(ConcentricTokens.ChipRadius)
                                )
                                .padding(horizontal = 11.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = if (state.hasKey) "ACTIVE" else "ADD KEY",
                                style = ZenType.MicroLabel.copy(
                                    color = if (state.hasKey) accent else ZenColors.TextPrimary
                                )
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (state.hasKey) {
                                if (state.isSyncingModels) "Fetching live models..."
                                else "${state.availableModels.size} live models • ★ $favCount/${AppPrefs.MAX_FAVORITES_PER_PROVIDER}"
                            } else {
                                state.spec.freeTierNote
                            },
                            style = ZenType.MicroLabel.copy(
                                color = if (state.hasKey) ZenColors.TextSecondary else ZenColors.TextTertiary
                            ),
                            modifier = Modifier.weight(1f)
                        )

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (state.hasKey) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(ConcentricTokens.ChipRadius))
                                        .background(ZenColors.SurfaceLowest)
                                        .border(1.dp, ZenColors.HairlineTop, RoundedCornerShape(ConcentricTokens.ChipRadius))
                                        .tactilePress { modelPickerSpec = state.spec }
                                        .padding(horizontal = 12.dp, vertical = 7.dp)
                                ) {
                                    Text(
                                        text = "Pick Model",
                                        style = ZenType.MicroLabel.copy(color = ZenColors.AccentMint)
                                    )
                                }
                            }
                            if (state.spec.isCustom) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(ZenColors.AccentCoralContainer)
                                        .tactilePress {
                                            app.providerRegistry.removeCustomProvider(state.spec.id)
                                            app.cooldownManager.refresh()
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = ZenIcons.Trash,
                                        contentDescription = "Delete Custom",
                                        tint = ZenColors.AccentCoral,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Add / Edit Provider API Key Bottom Sheet
    editingState?.let { target ->
        var keyText by remember(target.spec.id) {
            mutableStateOf(app.keyVault.getApiKey(target.spec.id).orEmpty())
        }
        var accountIdText by remember(target.spec.id) {
            mutableStateOf(app.appPrefs.getAccountId(target.spec.id))
        }
        var revealKey by remember(target.spec.id) { mutableStateOf(false) }

        ModalBottomSheet(
            onDismissRequest = { editingState = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = ZenColors.SurfaceSheet,
            shape = RoundedCornerShape(topStart = ConcentricTokens.SheetRadius, topEnd = ConcentricTokens.SheetRadius),
            dragHandle = { SheetDragHandle() }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = ConcentricTokens.ScreenHorizontalPad)
                    .padding(bottom = 22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(target.spec.name, style = ZenType.SectionTitle)
                    Text(target.spec.freeTierNote, style = ZenType.Body)
                }

                val fieldColors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ZenColors.AccentMint,
                    unfocusedBorderColor = ZenColors.HairlineMid,
                    focusedTextColor = ZenColors.TextPrimary,
                    unfocusedTextColor = ZenColors.TextPrimary,
                    cursorColor = ZenColors.AccentMint,
                    focusedContainerColor = ZenColors.SurfaceLowest,
                    unfocusedContainerColor = ZenColors.SurfaceLowest
                )

                if (target.spec.requiresAccountId) {
                    OutlinedTextField(
                        value = accountIdText,
                        onValueChange = { accountIdText = it },
                        label = { Text("Cloudflare Account ID") },
                        placeholder = { Text("32-char hex Account ID") },
                        singleLine = true,
                        shape = RoundedCornerShape(ConcentricTokens.HeroInnerRadius),
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                OutlinedTextField(
                    value = keyText,
                    onValueChange = { keyText = it },
                    label = { Text("API Key / Token") },
                    singleLine = true,
                    visualTransformation = if (revealKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .tactilePress { revealKey = !revealKey },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (revealKey) ZenIcons.EyeOff else ZenIcons.Eye,
                                contentDescription = if (revealKey) "Hide Key" else "Show Key",
                                tint = ZenColors.TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    },
                    shape = RoundedCornerShape(ConcentricTokens.HeroInnerRadius),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (target.spec.consoleUrl.startsWith("https://")) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(ConcentricTokens.ChipRadius))
                                .background(ZenColors.AccentBlueContainer)
                                .tactilePress {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Intent.ACTION_VIEW, Uri.parse(target.spec.consoleUrl))
                                        )
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = "Get Free Key",
                                style = ZenType.MicroLabel.copy(color = ZenColors.AccentBlue)
                            )
                            Icon(
                                imageVector = ZenIcons.ArrowUpRight,
                                contentDescription = null,
                                tint = ZenColors.AccentBlue,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    } else {
                        Box(modifier = Modifier.width(1.dp))
                    }

                    Text(
                        text = "Paste from Clipboard",
                        style = ZenType.MicroLabel.copy(color = ZenColors.AccentMint),
                        modifier = Modifier
                            .tactilePress {
                                val pasted = clipboard.getText()?.text?.trim().orEmpty()
                                if (pasted.isNotBlank()) keyText = pasted
                            }
                            .padding(6.dp)
                    )
                }

                Text(
                    text = "On Save, ZenRoute encrypts this key via Android Keystore and syncs live models available on your account.",
                    style = ZenType.MicroLabel.copy(color = ZenColors.TextTertiary)
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .clip(RoundedCornerShape(ConcentricTokens.HeroInnerRadius + 2.dp))
                        .background(ZenColors.AccentMint)
                        .tactilePress(confirmHaptic = true) {
                            val spec = target.spec
                            app.keyVault.saveApiKey(spec.id, keyText)
                            if (spec.requiresAccountId) {
                                app.appPrefs.saveAccountId(spec.id, accountIdText)
                            }
                            app.cooldownManager.clearCooldown(spec.id)
                            app.cooldownManager.refresh()
                            editingState = null

                            if (keyText.isNotBlank() && (!spec.requiresAccountId || accountIdText.isNotBlank())) {
                                Toast.makeText(context, "Saved! Fetching live ${spec.name} models...", Toast.LENGTH_SHORT).show()
                                scope.launch {
                                    val res = app.providerRegistry.syncModelsForProvider(spec.id)
                                    app.cooldownManager.refresh()
                                    res.fold(
                                        onSuccess = { list ->
                                            Toast.makeText(
                                                context,
                                                "${spec.name}: ${list.size} live models ready!",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        },
                                        onFailure = { err ->
                                            Toast.makeText(
                                                context,
                                                "${spec.name} saved (fallback models used: ${err.message?.take(48)})",
                                                Toast.LENGTH_LONG
                                            ).show()
                                        }
                                    )
                                }
                            } else {
                                app.appPrefs.removeFavoritesForProvider(spec.id)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (keyText.isBlank()) "Clear Saved Key" else "Save & Sync Models",
                        style = ZenType.ButtonLabel.copy(color = ZenColors.VoidBlack)
                    )
                }
            }
        }
    }

    // Live Model Picker Sheet
    modelPickerSpec?.let { prov ->
        val currentSel = if (settings.selectedProviderId == prov.id) settings.selectedModelId else ""
        ModelPickerDialog(
            app = app,
            provider = prov,
            selectedModelId = currentSel,
            onSelectModel = { modelId ->
                app.appPrefs.setActiveSelection(prov.id, modelId)
                Toast.makeText(context, "Active: ${prov.name} • $modelId", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { modelPickerSpec = null }
        )
    }

    // Add Custom OpenAI-Compatible Provider Sheet
    if (showAddCustom) {
        var name by remember { mutableStateOf("") }
        var baseUrl by remember { mutableStateOf("https://") }
        var model by remember { mutableStateOf("") }
        var apiKey by remember { mutableStateOf("") }
        val valid = name.isNotBlank() && baseUrl.startsWith("http") && apiKey.isNotBlank()

        ModalBottomSheet(
            onDismissRequest = { showAddCustom = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = ZenColors.SurfaceSheet,
            shape = RoundedCornerShape(topStart = ConcentricTokens.SheetRadius, topEnd = ConcentricTokens.SheetRadius),
            dragHandle = { SheetDragHandle() }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = ConcentricTokens.ScreenHorizontalPad)
                    .padding(bottom = 22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Custom OpenAI Provider", style = ZenType.SectionTitle)
                Text(
                    "Connect Fireworks, Together, SiliconFlow, DeepSeek, or local Ollama. Leave Model blank to auto-fetch via /models.",
                    style = ZenType.Body
                )
                val colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ZenColors.AccentMint,
                    unfocusedBorderColor = ZenColors.HairlineMid,
                    focusedTextColor = ZenColors.TextPrimary,
                    unfocusedTextColor = ZenColors.TextPrimary,
                    focusedContainerColor = ZenColors.SurfaceLowest,
                    unfocusedContainerColor = ZenColors.SurfaceLowest
                )
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true, shape = RoundedCornerShape(ConcentricTokens.HeroInnerRadius), colors = colors, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = baseUrl, onValueChange = { baseUrl = it }, label = { Text("Base URL (/v1)") }, singleLine = true, shape = RoundedCornerShape(ConcentricTokens.HeroInnerRadius), colors = colors, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = model, onValueChange = { model = it }, label = { Text("Fallback Model ID (optional)") }, singleLine = true, shape = RoundedCornerShape(ConcentricTokens.HeroInnerRadius), colors = colors, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = apiKey, onValueChange = { apiKey = it }, label = { Text("API Key") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), shape = RoundedCornerShape(ConcentricTokens.HeroInnerRadius), colors = colors, modifier = Modifier.fillMaxWidth())

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .clip(RoundedCornerShape(ConcentricTokens.HeroInnerRadius + 2.dp))
                        .background(if (valid) ZenColors.AccentMint else ZenColors.SurfaceCardHigh)
                        .tactilePress(enabled = valid, confirmHaptic = true) {
                            val added = app.providerRegistry.addCustomProvider(name, baseUrl, model, apiKey, true)
                            app.cooldownManager.refresh()
                            showAddCustom = false
                            scope.launch {
                                app.providerRegistry.syncModelsForProvider(added.id)
                                app.cooldownManager.refresh()
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Add & Sync Models",
                        style = ZenType.ButtonLabel.copy(
                            color = if (valid) ZenColors.VoidBlack else ZenColors.TextTertiary
                        )
                    )
                }
            }
        }
    }

    // Encrypted JSON Backup / Restore Sheet
    if (showBackupDialog) {
        var passphrase by remember { mutableStateOf("") }
        var importBlob by remember { mutableStateOf("") }

        ModalBottomSheet(
            onDismissRequest = { showBackupDialog = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = ZenColors.SurfaceSheet,
            shape = RoundedCornerShape(topStart = ConcentricTokens.SheetRadius, topEnd = ConcentricTokens.SheetRadius),
            dragHandle = { SheetDragHandle() }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = ConcentricTokens.ScreenHorizontalPad)
                    .padding(bottom = 22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Encrypted Vault Backup", style = ZenType.SectionTitle)
                Text(
                    "Export or restore all API keys using PBKDF2 + AES-256-GCM encryption.",
                    style = ZenType.Body
                )
                val colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ZenColors.AccentMint,
                    unfocusedBorderColor = ZenColors.HairlineMid,
                    focusedTextColor = ZenColors.TextPrimary,
                    unfocusedTextColor = ZenColors.TextPrimary,
                    focusedContainerColor = ZenColors.SurfaceLowest,
                    unfocusedContainerColor = ZenColors.SurfaceLowest
                )
                OutlinedTextField(
                    value = passphrase,
                    onValueChange = { passphrase = it },
                    label = { Text("Passphrase (6+ chars)") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    shape = RoundedCornerShape(ConcentricTokens.HeroInnerRadius),
                    colors = colors,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = importBlob,
                    onValueChange = { importBlob = it },
                    label = { Text("Paste encrypted JSON to restore") },
                    maxLines = 3,
                    shape = RoundedCornerShape(ConcentricTokens.HeroInnerRadius),
                    colors = colors,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .clip(RoundedCornerShape(ConcentricTokens.HeroInnerRadius))
                            .background(if (passphrase.length >= 6) ZenColors.AccentMint else ZenColors.SurfaceCardHigh)
                            .tactilePress(enabled = passphrase.length >= 6, confirmHaptic = true) {
                                runCatching {
                                    val blob = app.keyVault.exportEncryptedBackup(passphrase)
                                    clipboard.setText(AnnotatedString(blob))
                                    Toast.makeText(context, "Encrypted backup copied!", Toast.LENGTH_SHORT).show()
                                    showBackupDialog = false
                                }.onFailure {
                                    Toast.makeText(context, it.message ?: "Export failed", Toast.LENGTH_SHORT).show()
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Copy Export",
                            style = ZenType.ButtonLabel.copy(
                                color = if (passphrase.length >= 6) ZenColors.VoidBlack else ZenColors.TextTertiary
                            )
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .clip(RoundedCornerShape(ConcentricTokens.HeroInnerRadius))
                            .background(
                                if (passphrase.length >= 6 && importBlob.isNotBlank()) ZenColors.AccentBlueContainer
                                else ZenColors.SurfaceCardHigh
                            )
                            .border(
                                1.dp,
                                if (passphrase.length >= 6 && importBlob.isNotBlank()) ZenColors.AccentBlue.copy(alpha = 0.5f)
                                else ZenColors.HairlineMid,
                                RoundedCornerShape(ConcentricTokens.HeroInnerRadius)
                            )
                            .tactilePress(
                                enabled = passphrase.length >= 6 && importBlob.isNotBlank(),
                                confirmHaptic = true
                            ) {
                                runCatching {
                                    val count = app.keyVault.importEncryptedBackup(importBlob.trim(), passphrase)
                                    app.cooldownManager.refresh()
                                    Toast.makeText(context, "Restored $count keys", Toast.LENGTH_SHORT).show()
                                    showBackupDialog = false
                                }.onFailure {
                                    Toast.makeText(context, "Wrong passphrase or invalid JSON", Toast.LENGTH_SHORT).show()
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Restore",
                            style = ZenType.ButtonLabel.copy(
                                color = if (passphrase.length >= 6 && importBlob.isNotBlank()) ZenColors.AccentBlue
                                else ZenColors.TextTertiary
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SheetDragHandle() {
    Box(
        modifier = Modifier
            .padding(top = 12.dp, bottom = 8.dp)
            .width(40.dp)
            .height(4.dp)
            .clip(RoundedCornerShape(ConcentricTokens.ChipRadius))
            .background(ZenColors.HairlineTop)
    )
}
