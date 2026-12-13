package com.zenroute.router.ui.screens

import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zenroute.router.ZenRouteApp
import com.zenroute.router.core.AppPrefs
import com.zenroute.router.core.FavoriteToggleResult
import com.zenroute.router.core.ProviderSpec
import com.zenroute.router.service.ProxyForegroundService
import com.zenroute.router.ui.components.ExpressiveSurface
import com.zenroute.router.ui.components.ModelPickerDialog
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

    var pickerProvider by remember { mutableStateOf<ProviderSpec?>(null) }

    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L)
            nowMs = System.currentTimeMillis()
            app.cooldownManager.refresh()
        }
    }

    val connectedStates = providerStates.filter { it.hasKey }
    val activeKeyCount = connectedStates.size
    val healthyCount = connectedStates.count { !it.isCoolingDown(nowMs) }

    val activeState = connectedStates.firstOrNull { it.spec.id == settings.selectedProviderId }
        ?: connectedStates.firstOrNull()
    val activeModel = if (activeState != null) {
        settings.selectedModelId.takeIf { it.isNotBlank() && it in activeState.availableModels }
            ?: activeState.availableModels.firstOrNull().orEmpty()
    } else ""

    val connectedIds = connectedStates.map { it.spec.id }.toSet()
    val validFavorites = settings.favorites.filter { it.providerId in connectedIds }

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
                    verticalArrangement = Arrangement.spacedBy(10.dp)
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
                            style = ZenType.MonoBadge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Text(
                        text = "Local API server for external apps/laptop • Built-in Chat works even when OFF",
                        style = ZenType.MicroLabel.copy(color = ZenColors.TextTertiary)
                    )
                }
            }
        }

        // Bento Metrics Row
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

        // Favorites Quick-Switch Strip (Across All Providers, Max 2 per Provider)
        if (validFavorites.isNotEmpty()) {
            item {
                ExpressiveSurface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .staggeredEntrance(3),
                    accentGlow = ZenColors.AccentAmber
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "FAVORITE MODELS (ONE-TAP SWITCH)",
                            style = ZenType.MicroLabel.copy(color = ZenColors.AccentAmber)
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            validFavorites.forEach { fav ->
                                val prov = app.providerRegistry.findById(fav.providerId)
                                val isCurrent = activeState?.spec?.id == fav.providerId && activeModel == fav.modelId
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(ConcentricTokens.InnerCardRadius))
                                        .background(
                                            if (isCurrent) ZenColors.AccentMintContainer
                                            else ZenColors.SurfaceLowest
                                        )
                                        .border(
                                            width = 1.dp,
                                            color = if (isCurrent) ZenColors.AccentMint.copy(alpha = 0.55f)
                                            else ZenColors.HairlineMid,
                                            shape = RoundedCornerShape(ConcentricTokens.InnerCardRadius)
                                        )
                                        .tactilePress {
                                            app.appPrefs.setActiveSelection(fav.providerId, fav.modelId)
                                        }
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = ZenIcons.StarFilled,
                                        contentDescription = null,
                                        tint = ZenColors.AccentAmber,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Column {
                                        Text(
                                            text = fav.modelId.substringAfterLast('/'),
                                            style = ZenType.MonoBadge.copy(
                                                color = if (isCurrent) ZenColors.AccentMint else ZenColors.TextPrimary
                                            ),
                                            maxLines = 1
                                        )
                                        Text(
                                            text = prov?.name ?: fav.providerId,
                                            style = ZenType.MicroLabel.copy(color = ZenColors.TextTertiary)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Direct Provider & Model Selector Card (Replaced Auto-Fast/Smart/Code)
        item {
            ExpressiveSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .staggeredEntrance(4)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(text = "ACTIVE PROVIDER & MODEL", style = ZenType.MicroLabel)
                        Text(
                            text = "Add Keys →",
                            style = ZenType.MicroLabel.copy(color = ZenColors.AccentMint),
                            modifier = Modifier.tactilePress(onClick = onGoToProviders)
                        )
                    }

                    if (connectedStates.isEmpty()) {
                        Text(
                            text = "Connect any free API key in the Keys tab to pick your provider and live models.",
                            style = ZenType.Body
                        )
                    } else {
                        // Horizontal Provider Switcher Pills
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            connectedStates.forEach { st ->
                                val selected = activeState?.spec?.id == st.spec.id
                                val accent = Color(st.spec.accentHex)
                                val bg by animateColorAsState(
                                    targetValue = if (selected) accent.copy(alpha = 0.18f) else ZenColors.SurfaceLowest,
                                    animationSpec = ZenMotion.expressiveSpring(),
                                    label = "provBg_${st.spec.id}"
                                )
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(ConcentricTokens.ChipRadius))
                                        .background(bg)
                                        .border(
                                            width = 1.dp,
                                            color = if (selected) accent.copy(alpha = 0.6f) else ZenColors.HairlineMid,
                                            shape = RoundedCornerShape(ConcentricTokens.ChipRadius)
                                        )
                                        .tactilePress {
                                            val firstModel = st.availableModels.firstOrNull().orEmpty()
                                            app.appPrefs.setActiveSelection(st.spec.id, firstModel)
                                        }
                                        .padding(horizontal = 13.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(if (st.isCoolingDown(nowMs)) ZenColors.AccentAmber else accent)
                                    )
                                    Text(
                                        text = st.spec.name,
                                        style = ZenType.MicroLabel.copy(
                                            color = if (selected) ZenColors.TextPrimary else ZenColors.TextSecondary
                                        )
                                    )
                                }
                            }
                        }

                        // Active Model Selector Row
                        if (activeState != null) {
                            val isFav = activeModel.isNotBlank() &&
                                app.appPrefs.isFavorite(activeState.spec.id, activeModel)

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(ConcentricTokens.InnerCardRadius))
                                    .background(ZenColors.SurfaceLowest)
                                    .border(
                                        1.dp,
                                        ZenColors.HairlineTop,
                                        RoundedCornerShape(ConcentricTokens.InnerCardRadius)
                                    )
                                    .tactilePress { pickerProvider = activeState.spec }
                                    .padding(horizontal = 12.dp, vertical = 11.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "SELECTED MODEL (${activeState.availableModels.size} LIVE)",
                                        style = ZenType.MicroLabel
                                    )
                                    Text(
                                        text = activeModel.ifBlank { "Tap to pick or sync models" },
                                        style = ZenType.MonoBadge.copy(color = ZenColors.AccentMint),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                if (activeModel.isNotBlank()) {
                                    Icon(
                                        imageVector = if (isFav) ZenIcons.StarFilled else ZenIcons.StarOutline,
                                        contentDescription = "Toggle Favorite",
                                        tint = if (isFav) ZenColors.AccentAmber else ZenColors.TextSecondary,
                                        modifier = Modifier
                                            .size(20.dp)
                                            .tactilePress {
                                                when (app.appPrefs.toggleFavorite(activeState.spec.id, activeModel)) {
                                                    FavoriteToggleResult.ADDED -> Toast.makeText(context, "Starred in Favorites", Toast.LENGTH_SHORT).show()
                                                    FavoriteToggleResult.REMOVED -> Toast.makeText(context, "Unstarred", Toast.LENGTH_SHORT).show()
                                                    FavoriteToggleResult.LIMIT_REACHED -> Toast.makeText(
                                                        context,
                                                        "Max ${AppPrefs.MAX_FAVORITES_PER_PROVIDER} favorites on ${activeState.spec.name}",
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                }
                                            }
                                    )
                                }

                                Icon(
                                    imageVector = ZenIcons.ChevronDown,
                                    contentDescription = "Choose Model",
                                    tint = ZenColors.TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            // Auto-Failover toggle
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Auto-Failover on 429 Limit", style = ZenType.CardTitle)
                                    Text(
                                        "If this model hits a limit, fall back to Favorites then other keys.",
                                        style = ZenType.Body
                                    )
                                }
                                Switch(
                                    checked = settings.autoFailoverEnabled,
                                    onCheckedChange = { app.appPrefs.setAutoFailoverEnabled(it) },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = ZenColors.VoidBlack,
                                        checkedTrackColor = ZenColors.AccentMint,
                                        uncheckedThumbColor = ZenColors.TextSecondary,
                                        uncheckedTrackColor = ZenColors.SurfaceCardHigh
                                    )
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
                    .staggeredEntrance(5),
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
                            text = "Route only to zero-training endpoints (Groq, NVIDIA, Cloudflare, Cerebras, SambaNova).",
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
                    .staggeredEntrance(6)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(text = "CONNECTED PROVIDERS", style = ZenType.MicroLabel)
                        Text(
                            text = "Manage Keys →",
                            style = ZenType.MicroLabel.copy(color = ZenColors.AccentMint),
                            modifier = Modifier.tactilePress(onClick = onGoToProviders)
                        )
                    }

                    if (connectedStates.isEmpty()) {
                        Text(
                            text = "No API keys added yet. Tap Manage Keys to connect Groq, OpenRouter, Gemini, NVIDIA NIM, Z.ai, or Cloudflare.",
                            style = ZenType.Body
                        )
                    } else {
                        connectedStates.forEach { state ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .tactilePress { pickerProvider = state.spec },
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
                                        text = state.lastError ?: "${state.availableModels.size} models synced • tap to choose",
                                        style = ZenType.Body,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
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
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
