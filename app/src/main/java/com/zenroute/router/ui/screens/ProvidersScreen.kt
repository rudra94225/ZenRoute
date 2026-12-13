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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.zenroute.router.ZenRouteApp
import com.zenroute.router.core.AppPrefs
import com.zenroute.router.core.ProviderRuntimeState
import com.zenroute.router.core.ProviderSpec
import com.zenroute.router.ui.components.ExpressiveSurface
import com.zenroute.router.ui.components.ModelPickerDialog
import com.zenroute.router.ui.components.ProviderHealthRing
import com.zenroute.router.ui.theme.ConcentricTokens
import com.zenroute.router.ui.theme.ZenColors
import com.zenroute.router.ui.theme.ZenIcons
import com.zenroute.router.ui.theme.ZenType
import com.zenroute.router.ui.theme.staggeredEntrance
import com.zenroute.router.ui.theme.tactilePress
import kotlinx.coroutines.launch

@Composable
fun ProvidersScreen(app: ZenRouteApp) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val providerStates by app.cooldownManager.states.collectAsState()
    val settings by app.appPrefs.settings.collectAsState()

    var editingState by remember { mutableStateOf<ProviderRuntimeState?>(null) }
    var modelPickerSpec by remember { mutableStateOf<ProviderSpec?>(null) }
    var showAddCustom by remember { mutableStateOf(false) }
    var showBackupDialog by remember { mutableStateOf(false) }

    // Keep connected free providers first, then remaining free providers
    val sortedStates = remember(providerStates) {
        providerStates.sortedByDescending { it.hasKey }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ZenColors.VoidBlack)
            .statusBarsPadding(),
        contentPadding = PaddingValues(
            start = ConcentricTokens.ScreenHorizontalPad,
            end = ConcentricTokens.ScreenHorizontalPad,
            top = 14.dp,
            bottom = 112.dp
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .staggeredEntrance(0),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "FREE-TIER PROVIDERS • LIVE CATALOG",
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
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(text = "Backup", style = ZenType.MicroLabel.copy(color = ZenColors.TextPrimary))
                    }
                    Box(
                        modifier = Modifier
                            .size(34.dp)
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
        }

        itemsIndexed(sortedStates, key = { _, item -> item.spec.id }) { idx, state ->
            val accent = Color(state.spec.accentHex)
            val favCount = settings.favorites.count { it.providerId == state.spec.id }

            ExpressiveSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .staggeredEntrance(idx + 1)
                    .tactilePress { editingState = state },
                accentGlow = if (state.hasKey) accent else null
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                        Column(modifier = Modifier.weight(1f)) {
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
                                            .background(ZenColors.AccentBlue.copy(alpha = 0.14f))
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
                                    else ZenColors.SurfaceCardHigh
                                )
                                .padding(horizontal = 11.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = if (state.hasKey) "KEY" else "ADD KEY",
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
                                        .padding(horizontal = 10.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        text = "Pick Model",
                                        style = ZenType.MicroLabel.copy(color = ZenColors.AccentMint)
                                    )
                                }
                            }
                            if (state.spec.isCustom) {
                                Icon(
                                    imageVector = ZenIcons.Trash,
                                    contentDescription = "Delete Custom",
                                    tint = ZenColors.AccentCoral,
                                    modifier = Modifier
                                        .size(18.dp)
                                        .tactilePress {
                                            app.providerRegistry.removeCustomProvider(state.spec.id)
                                            app.cooldownManager.refresh()
                                        }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Add / Edit Provider API Key Dialog (auto-fetches live models immediately on Save!)
    editingState?.let { target ->
        var keyText by remember(target.spec.id) {
            mutableStateOf(app.keyVault.getApiKey(target.spec.id).orEmpty())
        }
        var accountIdText by remember(target.spec.id) {
            mutableStateOf(app.appPrefs.getAccountId(target.spec.id))
        }

        AlertDialog(
            onDismissRequest = { editingState = null },
            containerColor = ZenColors.SurfaceCardHigh,
            title = { Text(target.spec.name, style = ZenType.SectionTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(target.spec.freeTierNote, style = ZenType.Body)
                    val fieldColors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ZenColors.AccentMint,
                        unfocusedBorderColor = ZenColors.HairlineMid,
                        focusedTextColor = ZenColors.TextPrimary,
                        unfocusedTextColor = ZenColors.TextPrimary
                    )
                    if (target.spec.requiresAccountId) {
                        OutlinedTextField(
                            value = accountIdText,
                            onValueChange = { accountIdText = it },
                            label = { Text("Cloudflare Account ID") },
                            placeholder = { Text("32-char hex Account ID") },
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    OutlinedTextField(
                        value = keyText,
                        onValueChange = { keyText = it },
                        label = { Text("API Key / Token") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "On Save, ZenRoute automatically queries ${target.spec.name} to list only the models your key can access.",
                        style = ZenType.MicroLabel.copy(color = ZenColors.TextTertiary)
                    )
                    if (target.spec.consoleUrl.startsWith("https://")) {
                        Text(
                            text = "Open free key console →",
                            style = ZenType.MicroLabel.copy(color = ZenColors.AccentMint),
                            modifier = Modifier.tactilePress {
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse(target.spec.consoleUrl))
                                    )
                                }
                            }
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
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
                }) {
                    Text("Save & Sync Models", color = ZenColors.AccentMint)
                }
            },
            dismissButton = {
                TextButton(onClick = { editingState = null }) {
                    Text("Cancel", color = ZenColors.TextSecondary)
                }
            }
        )
    }

    // Live Model Picker Dialog opened directly from Provider card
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

    // Add Custom OpenAI-Compatible Provider Dialog
    if (showAddCustom) {
        var name by remember { mutableStateOf("") }
        var baseUrl by remember { mutableStateOf("https://") }
        var model by remember { mutableStateOf("") }
        var apiKey by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddCustom = false },
            containerColor = ZenColors.SurfaceCardHigh,
            title = { Text("Custom OpenAI Provider", style = ZenType.SectionTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Add any free OpenAI-compatible API (Fireworks, Together, SiliconFlow, DeepSeek, Ollama). Leave Model blank to auto-fetch via /models.",
                        style = ZenType.Body
                    )
                    val colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ZenColors.AccentMint,
                        unfocusedBorderColor = ZenColors.HairlineMid,
                        focusedTextColor = ZenColors.TextPrimary,
                        unfocusedTextColor = ZenColors.TextPrimary
                    )
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true, colors = colors)
                    OutlinedTextField(value = baseUrl, onValueChange = { baseUrl = it }, label = { Text("Base URL (/v1)") }, singleLine = true, colors = colors)
                    OutlinedTextField(value = model, onValueChange = { model = it }, label = { Text("Fallback Model ID (optional)") }, singleLine = true, colors = colors)
                    OutlinedTextField(value = apiKey, onValueChange = { apiKey = it }, label = { Text("API Key") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), colors = colors)
                }
            },
            confirmButton = {
                TextButton(
                    enabled = name.isNotBlank() && baseUrl.startsWith("http") && apiKey.isNotBlank(),
                    onClick = {
                        val added = app.providerRegistry.addCustomProvider(name, baseUrl, model, apiKey, true)
                        app.cooldownManager.refresh()
                        showAddCustom = false
                        scope.launch {
                            app.providerRegistry.syncModelsForProvider(added.id)
                            app.cooldownManager.refresh()
                        }
                    }
                ) {
                    Text("Add & Sync", color = ZenColors.AccentMint)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddCustom = false }) {
                    Text("Cancel", color = ZenColors.TextSecondary)
                }
            }
        )
    }

    // Encrypted JSON Backup / Restore Dialog
    if (showBackupDialog) {
        var passphrase by remember { mutableStateOf("") }
        var importBlob by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showBackupDialog = false },
            containerColor = ZenColors.SurfaceCardHigh,
            title = { Text("Encrypted Vault Backup", style = ZenType.SectionTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Export or restore all API keys using PBKDF2 + AES-256-GCM encryption.",
                        style = ZenType.Body
                    )
                    val colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ZenColors.AccentMint,
                        unfocusedBorderColor = ZenColors.HairlineMid,
                        focusedTextColor = ZenColors.TextPrimary,
                        unfocusedTextColor = ZenColors.TextPrimary
                    )
                    OutlinedTextField(
                        value = passphrase,
                        onValueChange = { passphrase = it },
                        label = { Text("Passphrase (6+ chars)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        colors = colors,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = importBlob,
                        onValueChange = { importBlob = it },
                        label = { Text("Paste encrypted JSON to restore") },
                        maxLines = 3,
                        colors = colors,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(
                        enabled = passphrase.length >= 6,
                        onClick = {
                            runCatching {
                                val blob = app.keyVault.exportEncryptedBackup(passphrase)
                                clipboard.setText(AnnotatedString(blob))
                                Toast.makeText(context, "Encrypted backup copied!", Toast.LENGTH_SHORT).show()
                                showBackupDialog = false
                            }.onFailure {
                                Toast.makeText(context, it.message ?: "Export failed", Toast.LENGTH_SHORT).show()
                            }
                        }
                    ) {
                        Text("Copy Export", color = ZenColors.AccentMint)
                    }
                    TextButton(
                        enabled = passphrase.length >= 6 && importBlob.isNotBlank(),
                        onClick = {
                            runCatching {
                                val count = app.keyVault.importEncryptedBackup(importBlob.trim(), passphrase)
                                app.cooldownManager.refresh()
                                Toast.makeText(context, "Restored $count keys", Toast.LENGTH_SHORT).show()
                                showBackupDialog = false
                            }.onFailure {
                                Toast.makeText(context, "Wrong passphrase or invalid JSON", Toast.LENGTH_SHORT).show()
                            }
                        }
                    ) {
                        Text("Restore", color = ZenColors.AccentBlue)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showBackupDialog = false }) {
                    Text("Close", color = ZenColors.TextSecondary)
                }
            }
        )
    }
}
