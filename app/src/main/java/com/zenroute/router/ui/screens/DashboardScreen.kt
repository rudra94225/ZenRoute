package com.zenroute.router.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.zenroute.router.ZenRouteApp
import com.zenroute.router.service.ProxyForegroundService
import com.zenroute.router.ui.components.ExpressiveSurface
import com.zenroute.router.ui.components.ProviderHealthRing
import com.zenroute.router.ui.components.RouterPowerOrb
import com.zenroute.router.ui.theme.ConcentricTokens
import com.zenroute.router.ui.theme.LocalGraphicsTier
import com.zenroute.router.ui.theme.ZenColors
import com.zenroute.router.ui.theme.ZenIcons
import com.zenroute.router.ui.theme.ZenMotion
import com.zenroute.router.ui.theme.ZenType
import com.zenroute.router.ui.theme.staggeredEntrance
import com.zenroute.router.ui.theme.tactilePress
import kotlinx.coroutines.delay

@Composable
fun DashboardScreen(
    app: ZenRouteApp,
    onGoToProviders: () -> Unit
) {
    val context = LocalContext.current
    val settings by app.appPrefs.settings.collectAsState()
    val snap by app.routerEngine.snapshot.collectAsState()
    val providerStates by app.cooldownManager.states.collectAsState()
    val tier = LocalGraphicsTier.current

    // 1-second ticker so live cooldown rings count down smoothly
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L)
            nowMs = System.currentTimeMillis()
            app.cooldownManager.refresh()
        }
    }

    val activeKeyCount = providerStates.count { it.hasKey }
    val healthyCount = providerStates.count { it.hasKey && !it.isCoolingDown(nowMs) }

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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .staggeredEntrance(0),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = if (settings.profile.username.isNotBlank())
                            "ZENROUTE • ${settings.profile.username.uppercase()}"
                        else "ZENROUTE",
                        style = ZenType.MicroLabel.copy(color = ZenColors.AccentMint)
                    )
                    Text(text = "Control Center", style = ZenType.DisplayHero)
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(ConcentricTokens.ChipRadius))
                        .background(ZenColors.SurfaceCard)
                        .border(1.dp, ZenColors.HairlineMid, RoundedCornerShape(ConcentricTokens.ChipRadius))
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = tier.name,
                        style = ZenType.MicroLabel.copy(color = ZenColors.TextSecondary)
                    )
                }
            }
        }

        // Hero Power Orb Card
        item {
            ExpressiveSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .staggeredEntrance(1),
                cornerRadius = ConcentricTokens.HeroCardRadius,
                contentPadding = 18.dp,
                accentGlow = if (snap.isRunning) ZenColors.AccentMint else null
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    RouterPowerOrb(
                        isRunning = snap.isRunning,
                        port = settings.port,
                        onToggle = {
                            if (snap.isRunning) {
                                ProxyForegroundService.stop(context)
                            } else {
                                ProxyForegroundService.start(context)
                            }
                        }
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(
                                    if (snap.isRunning) ZenColors.AccentMint else ZenColors.TextTertiary
                                )
                        )
                        Text(
                            text = snap.recentLog,
                            style = ZenType.MonoBadge
                        )
                    }
                }
            }
        }

        // Bento Metrics Row (Tabular numerals)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .staggeredEntrance(2),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                BentoMetricCard(
                    label = "SERVED",
                    value = snap.totalRequestsServed.toString(),
                    sub = "${snap.totalFailovers} failovers",
                    modifier = Modifier.weight(1f)
                )
                BentoMetricCard(
                    label = "LATENCY",
                    value = if (snap.lastLatencyMs > 0) "${snap.lastLatencyMs}ms" else "—",
                    sub = snap.activeProviderName,
                    modifier = Modifier.weight(1f)
                )
                BentoMetricCard(
                    label = "POOL",
                    value = "$healthyCount/$activeKeyCount",
                    sub = "ready keys",
                    modifier = Modifier
                        .weight(1f)
                        .tactilePress(onClick = onGoToProviders)
                )
            }
        }

        // Smart Task-Based Routing Mode Selector
        item {
            ExpressiveSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .staggeredEntrance(3)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(text = "SMART ROUTING PROFILE", style = ZenType.MicroLabel)
                    val profiles = listOf(
                        Triple("auto-fast", "Fast", "Groq → Cerebras"),
                        Triple("auto-smart", "Smart", "Gemini → 70B"),
                        Triple("auto-code", "Code", "Cerebras → Code")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        profiles.forEach { (id, title, hint) ->
                            val selected = settings.defaultVirtualModel == id
                            val bg by animateColorAsState(
                                targetValue = if (selected) ZenColors.AccentMintContainer else ZenColors.SurfaceLowest,
                                animationSpec = ZenMotion.expressiveSpring(),
                                label = "modeBg_$id"
                            )
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(ConcentricTokens.InnerCardRadius))
                                    .background(bg)
                                    .border(
                                        width = 1.dp,
                                        color = if (selected) ZenColors.AccentMint.copy(alpha = 0.45f) else ZenColors.HairlineMid,
                                        shape = RoundedCornerShape(ConcentricTokens.InnerCardRadius)
                                    )
                                    .tactilePress { app.appPrefs.setDefaultVirtualModel(id) }
                                    .padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = title,
                                    style = ZenType.CardTitle.copy(
                                        color = if (selected) ZenColors.AccentMint else ZenColors.TextPrimary
                                    )
                                )
                                Text(
                                    text = hint,
                                    style = ZenType.MicroLabel.copy(color = ZenColors.TextTertiary)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Strict Privacy Mode Toggle
        item {
            ExpressiveSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .staggeredEntrance(4),
                accentGlow = if (settings.strictPrivacyMode) ZenColors.AccentBlue else null
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(ConcentricTokens.InnerCardRadius))
                            .background(
                                if (settings.strictPrivacyMode) ZenColors.AccentBlue.copy(alpha = 0.16f)
                                else ZenColors.SurfaceCardHigh
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = ZenIcons.Shield,
                            contentDescription = "Strict Privacy",
                            tint = if (settings.strictPrivacyMode) ZenColors.AccentBlue else ZenColors.TextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = "Strict Privacy Mode", style = ZenType.CardTitle)
                        Text(
                            text = "Route only to zero-training providers (Groq, Cerebras, SambaNova).",
                            style = ZenType.Body
                        )
                    }
                    Switch(
                        checked = settings.strictPrivacyMode,
                        onCheckedChange = { app.appPrefs.setStrictPrivacyMode(it) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = ZenColors.VoidBlack,
                            checkedTrackColor = ZenColors.AccentBlue,
                            uncheckedThumbColor = ZenColors.TextSecondary,
                            uncheckedTrackColor = ZenColors.SurfaceCardHigh
                        )
                    )
                }
            }
        }

        // Live Provider Health Strip
        item {
            ExpressiveSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .staggeredEntrance(5)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(text = "PROVIDER HEALTH", style = ZenType.MicroLabel)
                        Text(
                            text = "Manage Keys →",
                            style = ZenType.MicroLabel.copy(color = ZenColors.AccentMint),
                            modifier = Modifier.tactilePress(onClick = onGoToProviders)
                        )
                    }

                    if (activeKeyCount == 0) {
                        Text(
                            text = "No free API keys added yet. Tap Manage Keys to plug in Groq, Cerebras, or Gemini in 30 seconds.",
                            style = ZenType.Body
                        )
                    } else {
                        providerStates.filter { it.hasKey }.forEach { state ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ProviderHealthRing(
                                    hasKey = state.hasKey,
                                    cooldownProgress = state.cooldownProgress(nowMs),
                                    cooldownSec = state.cooldownRemainingSec(nowMs),
                                    accentColor = Color(state.spec.accentHex)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(text = state.spec.name, style = ZenType.CardTitle)
                                    Text(
                                        text = state.lastError ?: state.spec.tagline,
                                        style = ZenType.Body
                                    )
                                }
                                Text(
                                    text = state.lastLatencyMs?.let { "${it}ms" } ?: "${state.totalRequests} req",
                                    style = ZenType.MonoBadge
                                )
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(6.dp)) }
    }
}

@Composable
private fun BentoMetricCard(
    label: String,
    value: String,
    sub: String,
    modifier: Modifier = Modifier
) {
    ExpressiveSurface(
        modifier = modifier,
        cornerRadius = 24.dp,
        contentPadding = 13.dp
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(text = label, style = ZenType.MicroLabel)
            Text(text = value, style = ZenType.MetricValue, maxLines = 1)
            Text(
                text = sub,
                style = ZenType.MicroLabel.copy(color = ZenColors.TextSecondary),
                maxLines = 1
            )
        }
    }
}
