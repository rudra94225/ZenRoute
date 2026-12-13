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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.zenroute.router.ZenRouteApp
import com.zenroute.router.core.NetworkUtils
import com.zenroute.router.service.ProxyForegroundService
import com.zenroute.router.ui.components.ExpressiveSurface
import com.zenroute.router.ui.components.QrCodeCanvas
import com.zenroute.router.ui.theme.ConcentricTokens
import com.zenroute.router.ui.theme.ZenColors
import com.zenroute.router.ui.theme.ZenIcons
import com.zenroute.router.ui.theme.ZenType
import com.zenroute.router.ui.theme.staggeredEntrance
import com.zenroute.router.ui.theme.tactilePress

@Composable
fun ConnectScreen(app: ZenRouteApp) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val settings by app.appPrefs.settings.collectAsState()
    val snap by app.routerEngine.snapshot.collectAsState()

    var localToken by remember { mutableStateOf(app.keyVault.getOrCreateLocalToken()) }
    val ip = remember(settings.lanEnabled, snap.isRunning) {
        if (settings.lanEnabled) NetworkUtils.getLocalIpv4Address() else "127.0.0.1"
    }
    val baseUrl = "http://$ip:${settings.port}/v1"
    val activeModelTag = if (settings.selectedProviderId.isNotBlank() && settings.selectedModelId.isNotBlank()) {
        "${settings.selectedProviderId}/${settings.selectedModelId}"
    } else {
        "auto"
    }
    val qrPayload = """{"base_url":"$baseUrl","api_key":"$localToken","model":"$activeModelTag"}"""

    fun copyText(label: String, value: String) {
        clipboard.setText(AnnotatedString(value))
        Toast.makeText(context, "$label copied", Toast.LENGTH_SHORT).show()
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
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(modifier = Modifier.staggeredEntrance(0)) {
                Text(
                    text = "OPTIONAL EXTERNAL CLIENT GATEWAY",
                    style = ZenType.MicroLabel.copy(color = ZenColors.AccentMint)
                )
                Text(text = "Connect Clients", style = ZenType.DisplayHero)
            }
        }

        // Pocket LAN / Hotspot Toggle + QR Card
        item {
            ExpressiveSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .staggeredEntrance(1),
                accentGlow = if (settings.lanEnabled) ZenColors.AccentMint else null
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Pocket LAN / Hotspot Mode (Optional)", style = ZenType.CardTitle)
                            Text(
                                "Leave OFF if you only use ZenRoute on this phone. Turn ON only to let a laptop on your hotspot/Wi-Fi use this phone's keys.",
                                style = ZenType.Body
                            )
                        }
                        Switch(
                            checked = settings.lanEnabled,
                            onCheckedChange = { enabled ->
                                app.appPrefs.setLanEnabled(enabled)
                                if (snap.isRunning) {
                                    ProxyForegroundService.start(context)
                                }
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = ZenColors.VoidBlack,
                                checkedTrackColor = ZenColors.AccentMint,
                                uncheckedThumbColor = ZenColors.TextSecondary,
                                uncheckedTrackColor = ZenColors.SurfaceCardHigh
                            )
                        )
                    }

                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        QrCodeCanvas(payload = qrPayload, size = 180.dp)
                    }

                    CopyableRow(
                        label = "BASE URL",
                        value = baseUrl,
                        onCopy = { copyText("Base URL", baseUrl) }
                    )

                    CopyableRow(
                        label = "LOCAL API KEY",
                        value = localToken,
                        onCopy = { copyText("API Key", localToken) }
                    )

                    Text(
                        text = "Rotate local key",
                        style = ZenType.MicroLabel.copy(color = ZenColors.AccentBlue),
                        modifier = Modifier.tactilePress {
                            localToken = app.keyVault.regenerateLocalToken()
                            Toast.makeText(context, "Generated new local Bearer key", Toast.LENGTH_SHORT).show()
                        }
                    )
                }
            }
        }

        // Coding Agents & curl Snippet
        item {
            val snippet = """
                export OPENAI_BASE_URL="$baseUrl"
                export OPENAI_API_KEY="$localToken"
                # Works with Aider, Cline, OpenCode, or curl:
                curl $baseUrl/chat/completions \
                  -H "Authorization: Bearer $localToken" \
                  -H "Content-Type: application/json" \
                  -d '{"model":"$activeModelTag","messages":[{"role":"user","content":"Hi"}]}'
            """.trimIndent()

            ExpressiveSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .staggeredEntrance(2)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("CODING AGENTS & TERMINAL", style = ZenType.MicroLabel)
                        Text(
                            text = "Copy Snippet",
                            style = ZenType.MicroLabel.copy(color = ZenColors.AccentMint),
                            modifier = Modifier.tactilePress { copyText("CLI snippet", snippet) }
                        )
                    }
                    Text(
                        text = snippet,
                        style = ZenType.MonoBadge.copy(color = ZenColors.TextPrimary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(ConcentricTokens.InnerCardRadius))
                            .background(ZenColors.SurfaceLowest)
                            .border(1.dp, ZenColors.HairlineMid, RoundedCornerShape(ConcentricTokens.InnerCardRadius))
                            .padding(12.dp)
                    )
                }
            }
        }

        // Android System Superpowers Reference Card
        item {
            ExpressiveSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .staggeredEntrance(3)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("ANDROID SYSTEM INTEGRATIONS", style = ZenType.MicroLabel)
                    Text(
                        text = "• Quick Settings Tile: Edit your notification shade and drag 'ZenRoute' in for one-tap ON/OFF.\n" +
                            "• Highlight-Anywhere AI: Select text in Chrome, PDFs, or Notes and tap 'Ask ZenRoute AI'.\n" +
                            "• MacroDroid / Tasker Broadcast (Optional): Send intent action 'com.zenroute.router.ACTION_PROMPT' with string extra 'prompt', listen to 'com.zenroute.router.ACTION_RESPONSE'.",
                        style = ZenType.Body
                    )
                }
            }
        }
    }
}

@Composable
private fun CopyableRow(
    label: String,
    value: String,
    onCopy: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ConcentricTokens.InnerCardRadius))
            .background(ZenColors.SurfaceLowest)
            .border(1.dp, ZenColors.HairlineMid, RoundedCornerShape(ConcentricTokens.InnerCardRadius))
            .tactilePress(onClick = onCopy)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, style = ZenType.MicroLabel)
            Text(text = value, style = ZenType.MonoBadge.copy(color = ZenColors.TextPrimary))
        }
        Icon(
            imageVector = ZenIcons.Copy,
            contentDescription = "Copy $label",
            tint = ZenColors.AccentMint,
            modifier = Modifier.size(18.dp)
        )
    }
}
