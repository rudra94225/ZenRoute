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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.zenroute.router.ZenRouteApp
import com.zenroute.router.core.NetworkUtils
import com.zenroute.router.service.ProxyForegroundService
import com.zenroute.router.ui.components.ExpressiveSurface
import com.zenroute.router.ui.components.QrCodeCanvas
import com.zenroute.router.ui.onboarding.TourAnchors
import com.zenroute.router.ui.theme.ConcentricTokens
import com.zenroute.router.ui.theme.ZenColors
import com.zenroute.router.ui.theme.ZenIcons
import com.zenroute.router.ui.theme.ZenType
import com.zenroute.router.ui.theme.staggeredEntrance
import com.zenroute.router.ui.theme.tactilePress

@Composable
fun ConnectScreen(
    app: ZenRouteApp,
    onRegisterAnchor: (String, Rect) -> Unit = { _, _ -> }
) {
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
            top = 12.dp,
            bottom = 112.dp
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(modifier = Modifier.staggeredEntrance(0)) {
                Text(
                    text = "EXTERNAL CLIENT GATEWAY",
                    style = ZenType.MicroLabel.copy(color = ZenColors.AccentMint)
                )
                Text(text = "Connect Clients", style = ZenType.DisplayHero)
            }
        }

        // Live Gateway Status + One-Tap Start/Stop right on ConnectScreen
        item {
            ExpressiveSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .staggeredEntrance(1),
                accentGlow = if (snap.isRunning) ZenColors.AccentMint else null
            ) {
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
                                .background(
                                    if (snap.isRunning) ZenColors.AccentMintContainer else ZenColors.SurfaceCardHigh
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = ZenIcons.Wifi,
                                contentDescription = null,
                                tint = if (snap.isRunning) ZenColors.AccentMint else ZenColors.TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column {
                            Text(
                                text = if (snap.isRunning) "Gateway Online (:${settings.port})" else "Gateway Offline",
                                style = ZenType.CardTitle
                            )
                            Text(
                                text = if (snap.isRunning) "Accepting OpenAI /v1 calls" else "Start gateway to connect laptop or CLI",
                                style = ZenType.Body
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(ConcentricTokens.ChipRadius))
                            .background(if (snap.isRunning) ZenColors.AccentCoralContainer else ZenColors.AccentMint)
                            .border(
                                1.dp,
                                if (snap.isRunning) ZenColors.AccentCoral.copy(alpha = 0.5f) else ZenColors.AccentMint,
                                RoundedCornerShape(ConcentricTokens.ChipRadius)
                            )
                            .tactilePress(confirmHaptic = true) {
                                if (snap.isRunning) {
                                    ProxyForegroundService.stop(context)
                                } else {
                                    ProxyForegroundService.start(context)
                                }
                            }
                            .padding(horizontal = 14.dp, vertical = 9.dp)
                    ) {
                        Text(
                            text = if (snap.isRunning) "Stop" else "Start",
                            style = ZenType.MicroLabel.copy(
                                color = if (snap.isRunning) ZenColors.AccentCoral else ZenColors.VoidBlack
                            )
                        )
                    }
                }
            }
        }

        // Pocket LAN / Hotspot Toggle + QR Card
        item {
            ExpressiveSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { onRegisterAnchor(TourAnchors.CONNECT_LAN_CARD, it.boundsInRoot()) }
                    .staggeredEntrance(2),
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
                            Text("Pocket LAN / Hotspot Mode", style = ZenType.CardTitle)
                            Text(
                                "Keep OFF for on-device use. Turn ON to let a laptop on your hotspot or Wi-Fi route through this phone.",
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
                        label = "LOCAL BEARER KEY",
                        value = localToken,
                        onCopy = { copyText("API Key", localToken) }
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Required for non-loopback LAN clients",
                            style = ZenType.MicroLabel.copy(color = ZenColors.TextTertiary)
                        )
                        Text(
                            text = "Rotate Key",
                            style = ZenType.MicroLabel.copy(color = ZenColors.AccentBlue),
                            modifier = Modifier
                                .tactilePress {
                                    localToken = app.keyVault.regenerateLocalToken()
                                    Toast.makeText(context, "Generated new local Bearer key", Toast.LENGTH_SHORT).show()
                                }
                                .padding(4.dp)
                        )
                    }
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
                    .staggeredEntrance(3)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("CODING AGENTS & TERMINAL", style = ZenType.MicroLabel)
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(ConcentricTokens.ChipRadius))
                                .background(ZenColors.AccentMintContainer)
                                .tactilePress { copyText("CLI snippet", snippet) }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = "Copy Snippet",
                                style = ZenType.MicroLabel.copy(color = ZenColors.AccentMint)
                            )
                        }
                    }
                    Text(
                        text = snippet,
                        style = ZenType.MonoBadge.copy(color = ZenColors.TextPrimary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(ConcentricTokens.HeroInnerRadius))
                            .background(ZenColors.SurfaceLowest)
                            .border(1.dp, ZenColors.HairlineMid, RoundedCornerShape(ConcentricTokens.HeroInnerRadius))
                            .padding(12.dp)
                    )
                }
            }
        }

        // Android System Superpowers Card (Clean icon-paired rows)
        item {
            ExpressiveSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .staggeredEntrance(4)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("ANDROID SYSTEM INTEGRATIONS", style = ZenType.MicroLabel)
                    IntegrationFeatureRow(
                        icon = ZenIcons.Power,
                        accent = ZenColors.AccentMint,
                        title = "Quick Settings Tile",
                        desc = "Drag 'ZenRoute' into your notification shade for one-tap ON/OFF."
                    )
                    IntegrationFeatureRow(
                        icon = ZenIcons.Spark,
                        accent = ZenColors.AccentBlue,
                        title = "Highlight-Anywhere AI",
                        desc = "Select text in Chrome, PDFs, or Notes and tap 'Ask ZenRoute AI'."
                    )
                    IntegrationFeatureRow(
                        icon = ZenIcons.Pulse,
                        accent = ZenColors.AccentAmber,
                        title = "Automation Broadcast",
                        desc = "Send 'com.zenroute.router.ACTION_PROMPT' with 'prompt' extra (MacroDroid/Tasker)."
                    )
                }
            }
        }
    }
}

@Composable
private fun IntegrationFeatureRow(
    icon: ImageVector,
    accent: Color,
    title: String,
    desc: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ConcentricTokens.HeroInnerRadius))
            .background(ZenColors.SurfaceLowest)
            .border(1.dp, ZenColors.HairlineMid, RoundedCornerShape(ConcentricTokens.HeroInnerRadius))
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(text = title, style = ZenType.CardTitle)
            Text(text = desc, style = ZenType.Body)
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
            .clip(RoundedCornerShape(ConcentricTokens.HeroInnerRadius))
            .background(ZenColors.SurfaceLowest)
            .border(1.dp, ZenColors.HairlineMid, RoundedCornerShape(ConcentricTokens.HeroInnerRadius))
            .tactilePress(onClick = onCopy)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(text = label, style = ZenType.MicroLabel)
            Text(text = value, style = ZenType.MonoBadge.copy(color = ZenColors.TextPrimary))
        }
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(ZenColors.AccentMintContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = ZenIcons.Copy,
                contentDescription = "Copy $label",
                tint = ZenColors.AccentMint,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}
