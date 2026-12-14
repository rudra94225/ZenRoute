package com.zenroute.router.ui.components

import android.widget.Toast
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zenroute.router.ZenRouteApp
import com.zenroute.router.core.AppPrefs
import com.zenroute.router.core.FavoriteToggleResult
import com.zenroute.router.core.ProviderSpec
import com.zenroute.router.ui.theme.ConcentricTokens
import com.zenroute.router.ui.theme.ZenColors
import com.zenroute.router.ui.theme.ZenExtendedColors
import com.zenroute.router.ui.theme.ZenIcons
import com.zenroute.router.ui.theme.ZenType
import com.zenroute.router.ui.theme.tactilePress
import kotlinx.coroutines.launch

private enum class ModelFilter(val label: String) {
    ALL("All"),
    STARRED("Starred"),
    BLOCKED("Blocked")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelPickerDialog(
    app: ZenRouteApp,
    provider: ProviderSpec,
    selectedModelId: String,
    onSelectModel: (String) -> Unit,
    onDismiss: () -> Unit,
    busyModelKeys: Set<String> = emptySet()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by app.appPrefs.settings.collectAsState()
    val syncingIds by app.providerRegistry.syncingIds.collectAsState()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val screenHeightDp = LocalConfiguration.current.screenHeightDp
    val listMaxHeight = remember(screenHeightDp) {
        (screenHeightDp * 0.46f).dp.coerceIn(240.dp, 460.dp)
    }

    val isSyncing = provider.id in syncingIds
    val accent = Color(provider.accentHex)
    val allModels = remember(settings.cachedModels[provider.id], provider) {
        app.providerRegistry.getModelsFor(provider.id)
    }
    var search by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(ModelFilter.ALL) }
    var syncStatus by remember { mutableStateOf("") }

    val favCount = settings.favorites.count { it.providerId == provider.id }
    val blockedCount = app.appPrefs.blockedCountForProvider(provider.id)

    val filtered = remember(allModels, search, filter, settings.blockedModels, settings.favorites) {
        val q = search.trim().lowercase()
        allModels
            .filter { modelId ->
                val matchesSearch = q.isEmpty() || modelId.lowercase().contains(q)
                val isBlocked = app.appPrefs.isModelBlocked(provider.id, modelId)
                val isFav = settings.favorites.any { it.providerId == provider.id && it.modelId == modelId }
                val matchesFilter = when (filter) {
                    ModelFilter.ALL -> true
                    ModelFilter.STARRED -> isFav && !isBlocked
                    ModelFilter.BLOCKED -> isBlocked
                }
                matchesSearch && matchesFilter
            }
            .sortedBy { if (app.appPrefs.isModelBlocked(provider.id, it)) 1 else 0 }
    }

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
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(provider.name, style = ZenType.SectionTitle)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "${allModels.size} models",
                            style = ZenType.MicroLabel.copy(color = accent)
                        )
                        Text("•", style = ZenType.MicroLabel.copy(color = ZenColors.TextTertiary))
                        Icon(
                            imageVector = ZenIcons.StarFilled,
                            contentDescription = null,
                            tint = ZenExtendedColors.FavoriteGold,
                            modifier = Modifier.size(11.dp)
                        )
                        Text(
                            text = "$favCount/${AppPrefs.MAX_FAVORITES_PER_PROVIDER}",
                            style = ZenType.MicroLabel.copy(color = ZenExtendedColors.FavoriteGold)
                        )
                        if (blockedCount > 0) {
                            Text("•", style = ZenType.MicroLabel.copy(color = ZenColors.TextTertiary))
                            Text(
                                text = "$blockedCount blocked",
                                style = ZenType.MicroLabel.copy(color = ZenColors.AccentCoral)
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .heightIn(min = 42.dp)
                        .clip(RoundedCornerShape(ConcentricTokens.ChipRadius))
                        .background(ZenColors.AccentMintContainer)
                        .border(1.dp, ZenColors.AccentMint.copy(alpha = 0.4f), RoundedCornerShape(ConcentricTokens.ChipRadius))
                        .tactilePress(enabled = !isSyncing, confirmHaptic = true) {
                            scope.launch {
                                syncStatus = "Fetching live models..."
                                val res = app.providerRegistry.syncModelsForProvider(provider.id)
                                app.cooldownManager.refresh()
                                syncStatus = res.fold(
                                    onSuccess = { "Synced ${it.size} live models" },
                                    onFailure = { it.message?.take(64) ?: "Sync failed" }
                                )
                            }
                        }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SyncRefreshIcon(isSyncing = isSyncing)
                        Text(
                            text = if (isSyncing) "Syncing..." else "Sync Live",
                            style = ZenType.MicroLabel.copy(color = ZenColors.AccentMint)
                        )
                    }
                }
            }

            if (syncStatus.isNotBlank()) {
                Text(syncStatus, style = ZenType.MonoBadge.copy(color = ZenColors.AccentMint))
            }

            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                leadingIcon = {
                    Icon(
                        imageVector = ZenIcons.Search,
                        contentDescription = null,
                        tint = ZenColors.TextTertiary,
                        modifier = Modifier.size(18.dp)
                    )
                },
                placeholder = { Text("Search models (llama, deepseek, gemini...)", style = ZenType.Body) },
                singleLine = true,
                shape = RoundedCornerShape(ConcentricTokens.HeroInnerRadius),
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

            // Filter Pills (ergonomic 40dp+ height)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ModelFilter.entries.forEach { tab ->
                    val active = filter == tab
                    val countLabel = when (tab) {
                        ModelFilter.ALL -> "${tab.label} (${allModels.size})"
                        ModelFilter.STARRED -> "${tab.label} ($favCount)"
                        ModelFilter.BLOCKED -> "${tab.label} ($blockedCount)"
                    }
                    Box(
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .clip(RoundedCornerShape(ConcentricTokens.ChipRadius))
                            .background(if (active) ZenColors.AccentMintContainer else ZenColors.SurfaceCardHigh)
                            .border(
                                1.dp,
                                if (active) ZenColors.AccentMint.copy(alpha = 0.5f) else ZenColors.HairlineMid,
                                RoundedCornerShape(ConcentricTokens.ChipRadius)
                            )
                            .tactilePress { filter = tab }
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = countLabel,
                            style = ZenType.MicroLabel.copy(
                                color = if (active) ZenColors.AccentMint else ZenColors.TextSecondary
                            )
                        )
                    }
                }
            }

            // Vector-icon legend (no raw unicode glyphs)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = ZenIcons.StarFilled,
                    contentDescription = null,
                    tint = ZenExtendedColors.FavoriteGold,
                    modifier = Modifier.size(12.dp)
                )
                Text(
                    text = "Favorite (max 2)  •",
                    style = ZenType.MicroLabel.copy(color = ZenColors.TextTertiary)
                )
                Icon(
                    imageVector = ZenIcons.Block,
                    contentDescription = null,
                    tint = ZenColors.AccentCoral,
                    modifier = Modifier.size(12.dp)
                )
                Text(
                    text = "Exclude from failover",
                    style = ZenType.MicroLabel.copy(color = ZenColors.TextTertiary)
                )
            }

            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(ConcentricTokens.HeroInnerRadius))
                        .background(ZenColors.SurfaceLowest)
                        .border(1.dp, ZenColors.HairlineMid, RoundedCornerShape(ConcentricTokens.HeroInnerRadius))
                        .padding(20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = when (filter) {
                            ModelFilter.STARRED -> "No starred models yet. Tap the star next to your favorites."
                            ModelFilter.BLOCKED -> "No blocked models on ${provider.name}."
                            ModelFilter.ALL -> "No matching models. Tap Sync Live to refresh."
                        },
                        style = ZenType.Body
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = listMaxHeight),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filtered, key = { it }) { modelId ->
                        val isBlocked = app.appPrefs.isModelBlocked(provider.id, modelId)
                        val isBusy = "${provider.id}::$modelId" in busyModelKeys
                        val isSelected = modelId == selectedModelId && !isBlocked
                        val isFav = !isBlocked && settings.favorites.any {
                            it.providerId == provider.id && it.modelId == modelId
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(ConcentricTokens.HeroInnerRadius))
                                .background(
                                    when {
                                        isBlocked -> ZenColors.AccentCoralContainer
                                        isSelected -> ZenColors.AccentMintContainer
                                        else -> ZenColors.SurfaceLowest
                                    }
                                )
                                .border(
                                    width = 1.dp,
                                    color = when {
                                        isBlocked -> ZenColors.AccentCoral.copy(alpha = 0.35f)
                                        isSelected -> ZenColors.AccentMint.copy(alpha = 0.55f)
                                        isBusy -> ZenColors.AccentAmber.copy(alpha = 0.45f)
                                        else -> ZenColors.HairlineMid
                                    },
                                    shape = RoundedCornerShape(ConcentricTokens.HeroInnerRadius)
                                )
                                .tactilePress(enabled = !isBlocked, confirmHaptic = true) {
                                    onSelectModel(modelId)
                                    onDismiss()
                                }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = modelId,
                                    style = ZenType.MonoBadge.copy(
                                        color = when {
                                            isBlocked -> ZenColors.TextTertiary
                                            isSelected -> ZenColors.AccentMint
                                            else -> ZenColors.TextPrimary
                                        },
                                        textDecoration = if (isBlocked) TextDecoration.LineThrough else TextDecoration.None
                                    ),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (isBlocked) {
                                    Text(
                                        text = "BLOCKED — skipped in failover",
                                        style = ZenType.MicroLabel.copy(color = ZenColors.AccentCoral)
                                    )
                                } else if (isSelected) {
                                    Text(
                                        text = if (isBusy) "ACTIVE • ALSO STREAMING IN ANOTHER CHAT" else "ACTIVE MODEL",
                                        style = ZenType.MicroLabel.copy(color = ZenColors.AccentMint)
                                    )
                                } else if (isBusy) {
                                    Text(
                                        text = "ACTIVE IN ANOTHER CHAT",
                                        style = ZenType.MicroLabel.copy(color = ZenColors.AccentAmber)
                                    )
                                }
                            }

                            if (!isBlocked) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(
                                            if (isFav) ZenExtendedColors.FavoriteGoldContainer else ZenColors.SurfaceCardHigh
                                        )
                                        .tactilePress {
                                            when (app.appPrefs.toggleFavorite(provider.id, modelId)) {
                                                FavoriteToggleResult.ADDED -> Toast.makeText(context, "Added to Favorites", Toast.LENGTH_SHORT).show()
                                                FavoriteToggleResult.REMOVED -> Toast.makeText(context, "Removed from Favorites", Toast.LENGTH_SHORT).show()
                                                FavoriteToggleResult.LIMIT_REACHED -> Toast.makeText(
                                                    context,
                                                    "Max ${AppPrefs.MAX_FAVORITES_PER_PROVIDER} favorites per provider. Unstar one first.",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (isFav) ZenIcons.StarFilled else ZenIcons.StarOutline,
                                        contentDescription = "Favorite Model",
                                        tint = if (isFav) ZenExtendedColors.FavoriteGold else ZenColors.TextTertiary,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (isBlocked) ZenColors.AccentCoral.copy(alpha = 0.25f) else ZenColors.SurfaceCardHigh
                                    )
                                    .tactilePress {
                                        val nowBlocked = app.appPrefs.toggleBlockedModel(provider.id, modelId)
                                        Toast.makeText(
                                            context,
                                            if (nowBlocked) "Blocked $modelId" else "Unblocked $modelId",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = ZenIcons.Block,
                                    contentDescription = if (isBlocked) "Unblock Model" else "Block Model",
                                    tint = if (isBlocked) ZenColors.AccentCoral else ZenColors.TextTertiary,
                                    modifier = Modifier.size(18.dp)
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

@Composable
private fun SyncRefreshIcon(isSyncing: Boolean) {
    if (isSyncing) {
        val infinite = rememberInfiniteTransition(label = "modelSyncSpin")
        val angle by infinite.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 900, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "syncAngle"
        )
        Icon(
            imageVector = ZenIcons.Refresh,
            contentDescription = "Syncing Models",
            tint = ZenColors.AccentMint,
            modifier = Modifier
                .size(15.dp)
                .graphicsLayer { rotationZ = angle }
        )
    } else {
        Icon(
            imageVector = ZenIcons.Refresh,
            contentDescription = "Sync Live Models",
            tint = ZenColors.AccentMint,
            modifier = Modifier.size(15.dp)
        )
    }
}
