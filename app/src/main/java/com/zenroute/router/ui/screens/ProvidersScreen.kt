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
import com.zenroute.router.core.ProviderRuntimeState
import com.zenroute.router.ui.components.ExpressiveSurface
import com.zenroute.router.ui.components.ProviderHealthRing
import com.zenroute.router.ui.theme.ConcentricTokens
import com.zenroute.router.ui.theme.ZenColors
import com.zenroute.router.ui.theme.ZenIcons
import com.zenroute.router.ui.theme.ZenType
import com.zenroute.router.ui.theme.staggeredEntrance
import com.zenroute.router.ui.theme.tactilePress

@Composable
fun ProvidersScreen(app: ZenRouteApp) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val providerStates by app.cooldownManager.states.collectAsState()

    var editingState by remember { mutableStateOf<ProviderRuntimeState?>(null) }
    var showAddCustom by remember { mutableStateOf(false) }
    var showBackupDialog by remember { mutableStateOf(false) }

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
                        text = "AES-256-GCM KEYSTORE VAULT",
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

        itemsIndexed(providerStates, key = { _, item -> item.spec.id }) { idx, state ->
            val accent = Color(state.spec.accentHex)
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
                                text = if (state.hasKey) "EDIT" else "ADD KEY",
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
                            text = state.spec.freeTierNote,
                            style = ZenType.MicroLabel.copy(color = ZenColors.TextTertiary),
                            modifier = Modifier.weight(1f)
                        )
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

    // Add / Edit Provider API Key Dialog
    editingState?.let { target ->
        var keyText by remember(target.spec.id) {
            mutableStateOf(app.keyVault.getApiKey(target.spec.id).orEmpty())
        }
        AlertDialog(
            onDismissRequest = { editingState = null },
            containerColor = ZenColors.SurfaceCardHigh,
            title = { Text(target.spec.name, style = ZenType.SectionTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(target.spec.freeTierNote, style = ZenType.Body)
                    OutlinedTextField(
                        value = keyText,
                        onValueChange = { keyText = it },
                        label = { Text("API Key") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ZenColors.AccentMint,
                            unfocusedBorderColor = ZenColors.HairlineMid,
                            focusedTextColor = ZenColors.TextPrimary,
                            unfocusedTextColor = ZenColors.TextPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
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
                    app.keyVault.saveApiKey(target.spec.id, keyText)
                    app.cooldownManager.clearCooldown(target.spec.id)
                    app.cooldownManager.refresh()
                    editingState = null
                }) {
                    Text("Save Key", color = ZenColors.AccentMint)
                }
            },
            dismissButton = {
                TextButton(onClick = { editingState = null }) {
                    Text("Cancel", color = ZenColors.TextSecondary)
                }
            }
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
                        "Add any of the 80+ OpenAI-compatible free tiers (HuggingFace, Cloudflare, DeepSeek, Ollama).",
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
                    OutlinedTextField(value = model, onValueChange = { model = it }, label = { Text("Model ID") }, singleLine = true, colors = colors)
                    OutlinedTextField(value = apiKey, onValueChange = { apiKey = it }, label = { Text("API Key") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), colors = colors)
                }
            },
            confirmButton = {
                TextButton(
                    enabled = name.isNotBlank() && baseUrl.startsWith("http") && model.isNotBlank(),
                    onClick = {
                        app.providerRegistry.addCustomProvider(name, baseUrl, model, apiKey, true)
                        app.cooldownManager.refresh()
                        showAddCustom = false
                    }
                ) {
                    Text("Add", color = ZenColors.AccentMint)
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
