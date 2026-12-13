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

    val filtered = remember(allModels, search) {
        val q = search.trim().lowercase()
        if (q.isEmpty()) allModels else allModels.filter { it.lowercase().contains(q) }
    }
    val favCount = settings.favorites.count { it.providerId == provider.id }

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
                        text = "${allModels.size} models • ★ $favCount/${AppPrefs.MAX_FAVORITES_PER_PROVIDER} favs",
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
                if (syncStatus.isNotBlank()) {
                    Text(syncStatus, style = ZenType.MonoBadge.copy(color = ZenColors.AccentMint))
                }

                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Search models (e.g. llama, deepseek, qwen)", style = ZenType.Body) },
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
                            val isSelected = modelId == selectedModelId
                            val isFav = settings.favorites.any {
                                it.providerId == provider.id && it.modelId == modelId
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(ConcentricTokens.InnerCardRadius))
                                    .background(
                                        if (isSelected) ZenColors.AccentMintContainer
                                        else ZenColors.SurfaceLowest
                                    )
                                    .border(
                                        width = 1.dp,
                                        color = if (isSelected) ZenColors.AccentMint.copy(alpha = 0.5f)
                                        else ZenColors.HairlineMid,
                                        shape = RoundedCornerShape(ConcentricTokens.InnerCardRadius)
                                    )
                                    .tactilePress {
                                        onSelectModel(modelId)
                                        onDismiss()
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = modelId,
                                        style = ZenType.MonoBadge.copy(
                                            color = if (isSelected) ZenColors.AccentMint else ZenColors.TextPrimary
                                        ),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(RoundedCornerShape(10.dp))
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
                                        modifier = Modifier.size(18.dp)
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
