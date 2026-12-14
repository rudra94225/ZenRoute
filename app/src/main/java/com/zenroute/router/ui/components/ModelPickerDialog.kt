package com.zenroute.router.ui.components

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import com.zenroute.router.ui.theme.ZenIcons
import com.zenroute.router.ui.theme.ZenType
import com.zenroute.router.ui.theme.tactilePress
import kotlinx.coroutines.launch

@Composable
fun ModelPickerDialog(
    app: ZenRouteApp,
    provider: ProviderSpec,
    selectedModelId: String,
    onSelectModel: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by app.appPrefs.settings.collectAsState()
    val syncingIds by app.providerRegistry.syncingIds.collectAsState()

    val isSyncing = provider.id in syncingIds
    val accent = Color(provider.accentHex)
    val allModels = remember(settings.cachedModels[provider.id], provider) {
        app.providerRegistry.getModelsFor(provider.id)
    }
    var search by remember { mutableStateOf("") }
    var syncStatus by remember { mutableStateOf("") }

    val filtered = remember(allModels, search, settings.blockedModels) {
        val q = search.trim().lowercase()
        val base = if (q.isEmpty()) allModels else allModels.filter { it.lowercase().contains(q) }
        // Show allowed models first, blocked models at bottom
        base.sortedBy { if (app.appPrefs.isModelBlocked(provider.id, it)) 1 else 0 }
    }
    val favCount = settings.favorites.count { it.providerId == provider.id }
    val blockedCount = app.appPrefs.blockedCountForProvider(provider.id)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ZenColors.SurfaceCardHigh,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(provider.name, style = ZenType.SectionTitle)
                    Text(
                        text = "${allModels.size} models • ★ $favCount/${AppPrefs.MAX_FAVORITES_PER_PROVIDER} • $blockedCount blocked",
                        style = ZenType.MicroLabel.copy(color = accent)
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(ConcentricTokens.ChipRadius))
                        .background(ZenColors.SurfaceLowest)
                        .border(1.dp, ZenColors.HairlineTop, RoundedCornerShape(ConcentricTokens.ChipRadius))
                        .tactilePress(enabled = !isSyncing) {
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
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = ZenIcons.Refresh,
                            contentDescription = "Sync Live Models",
                            tint = ZenColors.AccentMint,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = if (isSyncing) "Syncing..." else "Sync",
                            style = ZenType.MicroLabel.copy(color = ZenColors.AccentMint)
                        )
                    }
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Tap ★ to favorite (max 2/provider). Tap ⊘ to permanently block a model from manual use & failover.",
                    style = ZenType.MicroLabel.copy(color = ZenColors.TextTertiary)
                )

                if (syncStatus.isNotBlank()) {
                    Text(syncStatus, style = ZenType.MonoBadge.copy(color = ZenColors.AccentMint))
                }

                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Search models (e.g. llama, deepseek, allam)", style = ZenType.Body) },
                    singleLine = true,
                    shape = RoundedCornerShape(ConcentricTokens.InnerCardRadius),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ZenColors.AccentMint,
                        unfocusedBorderColor = ZenColors.HairlineMid,
                        focusedTextColor = ZenColors.TextPrimary,
                        unfocusedTextColor = ZenColors.TextPrimary,
                        focusedContainerColor = ZenColors.SurfaceLowest,
                        unfocusedContainerColor = ZenColors.SurfaceLowest
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                if (filtered.isEmpty()) {
                    Text(
                        text = "No matching models. Tap Sync above to fetch models available on your API key.",
                        style = ZenType.Body
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(filtered, key = { it }) { modelId ->
                            val isBlocked = app.appPrefs.isModelBlocked(provider.id, modelId)
                            val isSelected = modelId == selectedModelId && !isBlocked
                            val isFav = !isBlocked && settings.favorites.any {
                                it.providerId == provider.id && it.modelId == modelId
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(ConcentricTokens.InnerCardRadius))
                                    .background(
                                        when {
                                            isBlocked -> ZenColors.AccentCoral.copy(alpha = 0.08f)
                                            isSelected -> ZenColors.AccentMintContainer
                                            else -> ZenColors.SurfaceLowest
                                        }
                                    )
                                    .border(
                                        width = 1.dp,
                                        color = when {
                                            isBlocked -> ZenColors.AccentCoral.copy(alpha = 0.35f)
                                            isSelected -> ZenColors.AccentMint.copy(alpha = 0.5f)
                                            else -> ZenColors.HairlineMid
                                        },
                                        shape = RoundedCornerShape(ConcentricTokens.InnerCardRadius)
                                    )
                                    .tactilePress(enabled = !isBlocked) {
                                        onSelectModel(modelId)
                                        onDismiss()
                                    }
                                    .padding(horizontal = 11.dp, vertical = 9.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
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
                                            text = "BLOCKED — never used in failover",
                                            style = ZenType.MicroLabel.copy(color = ZenColors.AccentCoral)
                                        )
                                    }
                                }

                                // Star Favorite button (disabled while blocked)
                                if (!isBlocked) {
                                    Box(
                                        modifier = Modifier
                                            .size(30.dp)
                                            .clip(RoundedCornerShape(9.dp))
                                            .background(
                                                if (isFav) ZenColors.AccentAmber.copy(alpha = 0.16f)
                                                else Color.Transparent
                                            )
                                            .tactilePress {
                                                when (app.appPrefs.toggleFavorite(provider.id, modelId)) {
                                                    FavoriteToggleResult.ADDED -> {
                                                        Toast.makeText(context, "Added to Favorites", Toast.LENGTH_SHORT).show()
                                                    }
                                                    FavoriteToggleResult.REMOVED -> {
                                                        Toast.makeText(context, "Removed from Favorites", Toast.LENGTH_SHORT).show()
                                                    }
                                                    FavoriteToggleResult.LIMIT_REACHED -> {
                                                        Toast.makeText(
                                                            context,
                                                            "Max ${AppPrefs.MAX_FAVORITES_PER_PROVIDER} favorites per provider. Unstar one on ${provider.name} first.",
                                                            Toast.LENGTH_SHORT
                                                        ).show()
                                                    }
                                                }
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (isFav) ZenIcons.StarFilled else ZenIcons.StarOutline,
                                            contentDescription = "Favorite Model",
                                            tint = if (isFav) ZenColors.AccentAmber else ZenColors.TextTertiary,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                }

                                // Block / Unblock button
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(
                                            if (isBlocked) ZenColors.AccentCoral.copy(alpha = 0.22f)
                                            else Color.Transparent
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
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done", color = ZenColors.AccentMint)
            }
        }
    )
}
