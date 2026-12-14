package com.zenroute.router.ui.screens

import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zenroute.router.BuildConfig
import com.zenroute.router.ZenRouteApp
import com.zenroute.router.core.AppPrefs
import com.zenroute.router.core.AppUpdater
import com.zenroute.router.core.DownloadProgress
import com.zenroute.router.core.FavoriteToggleResult
import com.zenroute.router.core.FileExportHelper
import com.zenroute.router.core.ProviderSpec
import com.zenroute.router.core.ReleaseInfo
import com.zenroute.router.core.UpdateCheckResult
import com.zenroute.router.service.ProxyForegroundService
import com.zenroute.router.ui.components.ExpressiveSurface
import com.zenroute.router.ui.components.ModelPickerDialog
import com.zenroute.router.ui.components.ProviderHealthRing
import com.zenroute.router.ui.components.RouterPowerOrb
import com.zenroute.router.ui.onboarding.TourAnchors
import com.zenroute.router.ui.theme.ConcentricTokens
import com.zenroute.router.ui.theme.LocalGraphicsTier
import com.zenroute.router.ui.theme.ZenColors
import com.zenroute.router.ui.theme.ZenIcons
import com.zenroute.router.ui.theme.ZenMotion
import com.zenroute.router.ui.theme.ZenType
import com.zenroute.router.ui.theme.staggeredEntrance
import com.zenroute.router.ui.theme.tactilePress
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun DashboardScreen(
    app: ZenRouteApp,
    onGoToProviders: () -> Unit,
    onReplayTour: () -> Unit = {},
    onRegisterAnchor: (String, Rect) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val settings by app.appPrefs.settings.collectAsState()
    val snap by app.routerEngine.snapshot.collectAsState()
    val providerStates by app.cooldownManager.states.collectAsState()
    val tier = LocalGraphicsTier.current

    var pickerProvider by remember { mutableStateOf<ProviderSpec?>(null) }

    // In-App Updater state
    var showRepoEdit by remember { mutableStateOf(false) }
    var isCheckingUpdate by remember { mutableStateOf(false) }
    var updateStatusText by remember { mutableStateOf("v${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE})") }
    var availableRelease by remember { mutableStateOf<ReleaseInfo?>(null) }
    var downloadProgress by remember { mutableStateOf<DownloadProgress?>(null) }
    var downloadedApkFile by remember { mutableStateOf<File?>(null) }
    var downloadJob by remember { mutableStateOf<Job?>(null) }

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
        val allowedModels = activeState.availableModels.filterNot {
            app.appPrefs.isModelBlocked(activeState.spec.id, it)
        }
        settings.selectedModelId.takeIf { it.isNotBlank() && it in allowedModels }
            ?: allowedModels.firstOrNull().orEmpty()
    } else ""

    val connectedIds = connectedStates.map { it.spec.id }.toSet()
    val validFavorites = settings.favorites.filter {
        it.providerId in connectedIds && !app.appPrefs.isModelBlocked(it.providerId, it.modelId)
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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .staggeredEntrance(0),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (settings.profile.username.isNotBlank())
                            "ZENROUTE • ${settings.profile.username.uppercase()}"
                        else "ZENROUTE",
                        style = ZenType.MicroLabel.copy(color = ZenColors.AccentMint)
                    )
                    Text(text = "Control Center", style = ZenType.DisplayHero)
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Replay Guided Tour button
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(ConcentricTokens.ChipRadius))
                            .background(ZenColors.SurfaceCard)
                            .border(1.dp, ZenColors.HairlineTop, RoundedCornerShape(ConcentricTokens.ChipRadius))
                            .tactilePress(onClick = onReplayTour)
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = ZenIcons.Compass,
                            contentDescription = "Replay App Tour",
                            tint = ZenColors.AccentMint,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Tour",
                            style = ZenType.MicroLabel.copy(color = ZenColors.TextPrimary)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(ConcentricTokens.ChipRadius))
                            .background(ZenColors.SurfaceCard)
                            .border(1.dp, ZenColors.HairlineMid, RoundedCornerShape(ConcentricTokens.ChipRadius))
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = tier.name,
                            style = ZenType.MicroLabel.copy(color = ZenColors.TextSecondary)
                        )
                    }
                }
            }
        }

        // Hero Power Orb Card
        item {
            ExpressiveSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { onRegisterAnchor(TourAnchors.POWER_ORB, it.boundsInRoot()) }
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(ConcentricTokens.ChipRadius))
                                .background(
                                    if (snap.isRunning) ZenColors.AccentMintContainer else ZenColors.SurfaceLowest
                                )
                                .border(
                                    1.dp,
                                    if (snap.isRunning) ZenColors.AccentMint.copy(alpha = 0.45f) else ZenColors.HairlineMid,
                                    RoundedCornerShape(ConcentricTokens.ChipRadius)
                                )
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(if (snap.isRunning) ZenColors.AccentMint else ZenColors.TextTertiary)
                            )
                            Text(
                                text = when {
                                    snap.isRunning && snap.lanEnabled -> "ONLINE • POCKET LAN"
                                    snap.isRunning -> "ONLINE • LOOPBACK"
                                    else -> "LOCAL GATEWAY STANDBY"
                                },
                                style = ZenType.MicroLabel.copy(
                                    color = if (snap.isRunning) ZenColors.AccentMint else ZenColors.TextSecondary
                                )
                            )
                        }

                        if (snap.isRunning) {
                            val endpoint = "http://127.0.0.1:${settings.port}/v1"
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(ConcentricTokens.ChipRadius))
                                    .background(ZenColors.SurfaceLowest)
                                    .border(1.dp, ZenColors.HairlineMid, RoundedCornerShape(ConcentricTokens.ChipRadius))
                                    .tactilePress {
                                        clipboard.setText(AnnotatedString(endpoint))
                                        Toast.makeText(context, "Copied $endpoint", Toast.LENGTH_SHORT).show()
                                    }
                                    .padding(horizontal = 9.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = ZenIcons.Copy,
                                    contentDescription = "Copy Endpoint",
                                    tint = ZenColors.TextSecondary,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = "/v1",
                                    style = ZenType.MonoBadge.copy(color = ZenColors.TextPrimary)
                                )
                            }
                        }
                    }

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

                    Text(
                        text = snap.recentLog,
                        style = ZenType.MonoBadge.copy(color = ZenColors.TextPrimary),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Text(
                        text = "Local API server for laptop & external apps • Built-in Chat works even when OFF",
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
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                BentoMetricCard(
                    label = "SERVED",
                    value = snap.totalRequestsServed.toString(),
                    sub = "${snap.totalFailovers} failovers",
                    dotColor = ZenColors.AccentMint,
                    modifier = Modifier.weight(1f)
                )
                BentoMetricCard(
                    label = "LATENCY",
                    value = if (snap.lastLatencyMs > 0) "${snap.lastLatencyMs}ms" else "—",
                    sub = snap.activeProviderName,
                    dotColor = ZenColors.AccentBlue,
                    modifier = Modifier.weight(1f)
                )
                BentoMetricCard(
                    label = "POOL",
                    value = "$healthyCount/$activeKeyCount",
                    sub = if (activeKeyCount == 0) "add keys" else "ready keys",
                    dotColor = if (healthyCount > 0) ZenColors.AccentMint else ZenColors.AccentAmber,
                    modifier = Modifier
                        .weight(1f)
                        .tactilePress(onClick = onGoToProviders)
                )
            }
        }

        // Favorites Quick-Switch Strip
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
                            text = "FAVORITE MODELS • ONE-TAP SWITCH",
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
                                        .clip(RoundedCornerShape(ConcentricTokens.HeroInnerRadius))
                                        .background(
                                            if (isCurrent) ZenColors.AccentMintContainer
                                            else ZenColors.SurfaceLowest
                                        )
                                        .border(
                                            width = 1.dp,
                                            color = if (isCurrent) ZenColors.AccentMint.copy(alpha = 0.55f)
                                            else ZenColors.HairlineMid,
                                            shape = RoundedCornerShape(ConcentricTokens.HeroInnerRadius)
                                        )
                                        .tactilePress {
                                            app.appPrefs.setActiveSelection(fav.providerId, fav.modelId)
                                        }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(7.dp)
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

        // Direct Provider & Model Selector Card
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
                        Row(
                            modifier = Modifier.tactilePress(onClick = onGoToProviders),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = "Add Keys",
                                style = ZenType.MicroLabel.copy(color = ZenColors.AccentMint)
                            )
                            Icon(
                                imageVector = ZenIcons.ChevronRight,
                                contentDescription = null,
                                tint = ZenColors.AccentMint,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }

                    if (connectedStates.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(ConcentricTokens.HeroInnerRadius))
                                .background(ZenColors.SurfaceLowest)
                                .border(1.dp, ZenColors.HairlineMid, RoundedCornerShape(ConcentricTokens.HeroInnerRadius))
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Connect your first free API key to pick live models and enable automatic 429 failover.",
                                style = ZenType.Body
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(ConcentricTokens.ChipRadius))
                                    .background(ZenColors.AccentMint)
                                    .tactilePress(confirmHaptic = true, onClick = onGoToProviders)
                                    .padding(horizontal = 14.dp, vertical = 9.dp)
                            ) {
                                Text(
                                    text = "Open Keys Tab",
                                    style = ZenType.MicroLabel.copy(color = ZenColors.VoidBlack)
                                )
                            }
                        }
                    } else {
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
                                            val firstAllowed = st.availableModels.firstOrNull {
                                                !app.appPrefs.isModelBlocked(st.spec.id, it)
                                            }.orEmpty()
                                            app.appPrefs.setActiveSelection(st.spec.id, firstAllowed)
                                        }
                                        .padding(horizontal = 13.dp, vertical = 9.dp),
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

                        if (activeState != null) {
                            val isFav = activeModel.isNotBlank() &&
                                app.appPrefs.isFavorite(activeState.spec.id, activeModel)

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(ConcentricTokens.HeroInnerRadius))
                                    .background(ZenColors.SurfaceLowest)
                                    .border(
                                        1.dp,
                                        ZenColors.HairlineTop,
                                        RoundedCornerShape(ConcentricTokens.HeroInnerRadius)
                                    )
                                    .tactilePress { pickerProvider = activeState.spec }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "SELECTED MODEL • ${activeState.availableModels.size} LIVE",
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
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (isFav) ZenColors.AccentAmberContainer else ZenColors.SurfaceCardHigh)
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
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (isFav) ZenIcons.StarFilled else ZenIcons.StarOutline,
                                            contentDescription = "Toggle Favorite",
                                            tint = if (isFav) ZenColors.AccentAmber else ZenColors.TextSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }

                                Icon(
                                    imageVector = ZenIcons.ChevronDown,
                                    contentDescription = "Choose Model",
                                    tint = ZenColors.TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Auto-Failover on 429 Limit", style = ZenType.CardTitle)
                                    Text(
                                        "Falls back to Favorites & healthy keys, skipping blocked models.",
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
                            .size(42.dp)
                            .clip(RoundedCornerShape(ConcentricTokens.InnerCardRadius + 2.dp))
                            .background(
                                if (settings.strictPrivacyMode) ZenColors.AccentBlueContainer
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
                            text = "Route strictly to zero-training endpoints (Groq, NVIDIA, Cloudflare, Cerebras, SambaNova).",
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
        if (connectedStates.isNotEmpty()) {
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

                        connectedStates.forEach { state ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(ConcentricTokens.InnerCardRadius + 2.dp))
                                    .background(ZenColors.SurfaceLowest)
                                    .border(1.dp, ZenColors.HairlineMid, RoundedCornerShape(ConcentricTokens.InnerCardRadius + 2.dp))
                                    .tactilePress { pickerProvider = state.spec }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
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
                                        text = state.lastError ?: "${state.availableModels.size} models • tap to pick",
                                        style = ZenType.Body,
                                        maxLines = 1,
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

        // In-App GitHub Release Updater Card
        item {
            ExpressiveSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .staggeredEntrance(7),
                accentGlow = if (availableRelease != null) ZenColors.AccentMint else null
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("IN-APP UPDATER", style = ZenType.MicroLabel.copy(color = ZenColors.AccentMint))
                            Text(updateStatusText, style = ZenType.CardTitle)
                        }
                        Text(
                            text = "Set Repo",
                            style = ZenType.MicroLabel.copy(color = ZenColors.AccentBlue),
                            modifier = Modifier
                                .tactilePress { showRepoEdit = true }
                                .padding(6.dp)
                        )
                    }

                    Text(
                        text = "GitHub: ${settings.updateRepo.ifBlank { "Not set" }}",
                        style = ZenType.MonoBadge
                    )

                    availableRelease?.let { rel ->
                        Text(
                            text = "${rel.title} (${FileExportHelper.formatBytes(rel.sizeBytes.toInt())})\n${rel.notes.take(180)}",
                            style = ZenType.Body
                        )
                    }

                    downloadProgress?.let { prog ->
                        val frac by animateFloatAsState(
                            targetValue = prog.fraction.coerceIn(0f, 1f),
                            animationSpec = ZenMotion.settleSpring(),
                            label = "dlBar"
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(ConcentricTokens.ChipRadius))
                                    .background(ZenColors.SurfaceLowest)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(if (prog.totalBytes > 0L) frac else 0.45f)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(ConcentricTokens.ChipRadius))
                                        .background(ZenColors.AccentMint)
                                )
                            }
                            val pct = if (prog.totalBytes > 0L) "${(prog.fraction * 100).toInt()}%" else "..."
                            val speedMb = String.format("%.2f MB/s", prog.speedBytesPerSec / (1024.0 * 1024.0))
                            Text(
                                text = "$pct • ${FileExportHelper.formatBytes(prog.downloadedBytes.toInt())} / ${FileExportHelper.formatBytes(prog.totalBytes.toInt())} • $speedMb",
                                style = ZenType.MonoBadge.copy(color = ZenColors.AccentMint)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val isDownloading = downloadJob?.isActive == true
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(ConcentricTokens.InnerCardRadius + 2.dp))
                                .background(ZenColors.SurfaceCardHigh)
                                .border(1.dp, ZenColors.HairlineTop, RoundedCornerShape(ConcentricTokens.InnerCardRadius + 2.dp))
                                .tactilePress(enabled = !isCheckingUpdate && !isDownloading) {
                                    scope.launch {
                                        isCheckingUpdate = true
                                        updateStatusText = "Checking GitHub Releases..."
                                        downloadedApkFile = null
                                        when (val res = AppUpdater.checkForUpdate(settings.updateRepo, BuildConfig.VERSION_NAME)) {
                                            is UpdateCheckResult.UpdateAvailable -> {
                                                availableRelease = res.release
                                                updateStatusText = "Update available: ${res.release.tagName}"
                                            }
                                            is UpdateCheckResult.UpToDate -> {
                                                availableRelease = null
                                                updateStatusText = "Up to date (v${res.currentVersion}) ✓"
                                            }
                                            is UpdateCheckResult.Error -> {
                                                availableRelease = null
                                                updateStatusText = res.message
                                            }
                                        }
                                        isCheckingUpdate = false
                                    }
                                }
                                .padding(vertical = 11.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (isCheckingUpdate) "Checking..." else "Check Updates",
                                style = ZenType.MicroLabel.copy(color = ZenColors.TextPrimary)
                            )
                        }

                        if (isDownloading) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(ConcentricTokens.InnerCardRadius + 2.dp))
                                    .background(ZenColors.AccentCoralContainer)
                                    .border(1.dp, ZenColors.AccentCoral, RoundedCornerShape(ConcentricTokens.InnerCardRadius + 2.dp))
                                    .tactilePress {
                                        downloadJob?.cancel()
                                        downloadJob = null
                                        downloadProgress = null
                                        updateStatusText = "Download cancelled"
                                    }
                                    .padding(vertical = 11.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("Cancel", style = ZenType.MicroLabel.copy(color = ZenColors.AccentCoral))
                            }
                        } else if (downloadedApkFile != null) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(ConcentricTokens.InnerCardRadius + 2.dp))
                                    .background(ZenColors.AccentMint)
                                    .tactilePress(confirmHaptic = true) {
                                        val ok = AppUpdater.installApk(context, downloadedApkFile!!)
                                        if (!ok) {
                                            Toast.makeText(
                                                context,
                                                "Allow 'Install unknown apps' for ZenRoute, then tap Install again.",
                                                Toast.LENGTH_LONG
                                            ).show()
                                        }
                                    }
                                    .padding(vertical = 11.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("Install Now", style = ZenType.MicroLabel.copy(color = ZenColors.VoidBlack))
                            }
                        } else if (availableRelease != null) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(ConcentricTokens.InnerCardRadius + 2.dp))
                                    .background(ZenColors.AccentMint)
                                    .tactilePress(confirmHaptic = true) {
                                        val rel = availableRelease ?: return@tactilePress
                                        downloadJob = scope.launch {
                                            updateStatusText = "Downloading ${rel.tagName}..."
                                            val result = AppUpdater.downloadApk(context, rel) { prog ->
                                                scope.launch(Dispatchers.Main.immediate) {
                                                    downloadProgress = prog
                                                }
                                            }
                                            downloadProgress = null
                                            result.fold(
                                                onSuccess = { apkFile ->
                                                    downloadedApkFile = apkFile
                                                    updateStatusText = "Ready to install ${rel.tagName}"
                                                    val ok = AppUpdater.installApk(context, apkFile)
                                                    if (!ok) {
                                                        Toast.makeText(
                                                            context,
                                                            "Enable 'Install unknown apps' for ZenRoute, then tap Install Now.",
                                                            Toast.LENGTH_LONG
                                                        ).show()
                                                    }
                                                },
                                                onFailure = { err ->
                                                    if (err !is CancellationException) {
                                                        updateStatusText = err.message ?: "Download failed"
                                                    }
                                                }
                                            )
                                        }
                                    }
                                    .padding(vertical = 11.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("Download & Install", style = ZenType.MicroLabel.copy(color = ZenColors.VoidBlack))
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

    if (showRepoEdit) {
        var repoInput by remember { mutableStateOf(settings.updateRepo) }
        AlertDialog(
            onDismissRequest = { showRepoEdit = false },
            containerColor = ZenColors.SurfaceSheet,
            title = { Text("GitHub Update Repository", style = ZenType.SectionTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Enter your GitHub repository in owner/repo format so ZenRoute fetches signed APKs from Releases.",
                        style = ZenType.Body
                    )
                    OutlinedTextField(
                        value = repoInput,
                        onValueChange = { repoInput = it },
                        label = { Text("owner/repo") },
                        placeholder = { Text("rudra94225/ZenRoute") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ZenColors.AccentMint,
                            unfocusedBorderColor = ZenColors.HairlineMid,
                            focusedTextColor = ZenColors.TextPrimary,
                            unfocusedTextColor = ZenColors.TextPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    app.appPrefs.setUpdateRepo(repoInput)
                    showRepoEdit = false
                }) {
                    Text("Save", color = ZenColors.AccentMint)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRepoEdit = false }) {
                    Text("Cancel", color = ZenColors.TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun BentoMetricCard(
    label: String,
    value: String,
    sub: String,
    dotColor: Color,
    modifier: Modifier = Modifier
) {
    ExpressiveSurface(
        modifier = modifier,
        cornerRadius = 24.dp,
        contentPadding = 14.dp
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
                Text(text = label, style = ZenType.MicroLabel)
            }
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
