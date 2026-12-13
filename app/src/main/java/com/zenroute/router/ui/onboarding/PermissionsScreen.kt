package com.zenroute.router.ui.onboarding

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.zenroute.router.ui.components.ExpressiveSurface
import com.zenroute.router.ui.theme.ConcentricTokens
import com.zenroute.router.ui.theme.ZenColors
import com.zenroute.router.ui.theme.ZenIcons
import com.zenroute.router.ui.theme.ZenMotion
import com.zenroute.router.ui.theme.ZenType
import com.zenroute.router.ui.theme.staggeredEntrance
import com.zenroute.router.ui.theme.tactilePress

private fun hasNotificationPermission(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    } else {
        true
    }
}

private fun isIgnoringBatteryOpt(context: Context): Boolean {
    val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
    return pm.isIgnoringBatteryOptimizations(context.packageName)
}

@Composable
fun PermissionsScreen(
    onContinue: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var notifGranted by remember { mutableStateOf(hasNotificationPermission(context)) }
    var batteryGranted by remember { mutableStateOf(isIgnoringBatteryOpt(context)) }

    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        notifGranted = granted || hasNotificationPermission(context)
    }

    // Auto-refresh live badges the moment user returns from Android Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notifGranted = hasNotificationPermission(context)
                batteryGranted = isIgnoringBatteryOpt(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val needsNotifCard = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    val totalCount = if (needsNotifCard) 2 else 1
    val readyCount = (if (needsNotifCard && notifGranted) 1 else 0) + (if (batteryGranted) 1 else 0)
    val allReady = readyCount == totalCount

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ZenColors.VoidBlack)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = ConcentricTokens.ScreenHorizontalPad, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .staggeredEntrance(0),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "QUICK SETUP • $readyCount OF $totalCount READY",
                style = ZenType.MicroLabel.copy(color = ZenColors.AccentMint)
            )
            Text(
                text = "STEP 2 OF 3",
                style = ZenType.MicroLabel
            )
        }

        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.staggeredEntrance(1)
        ) {
            Text(text = "Keep ZenRoute Smooth", style = ZenType.DisplayHero)
            Text(
                text = "ZenRoute only asks for what the local server genuinely needs. Everything stays strictly on your phone.",
                style = ZenType.Body
            )
        }

        if (needsNotifCard) {
            PermissionCard(
                index = 2,
                icon = ZenIcons.Bell,
                title = "Live Router Controls",
                description = "Shows the active AI provider, request count, and a one-tap Stop button in your shade.",
                privacyNote = "Local status only • zero marketing alerts",
                granted = notifGranted,
                onEnable = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            )
        }

        PermissionCard(
            index = 3,
            icon = ZenIcons.BatteryBolt,
            title = "Unrestricted Background Server",
            description = "Stops Android from sleeping your local API server while your laptop or coding agent connects.",
            privacyNote = "Only runs when you switch ZenRoute ON",
            granted = batteryGranted,
            onEnable = {
                val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                    data = Uri.parse("package:${context.packageName}")
                }
                runCatching { context.startActivity(intent) }.onFailure {
                    runCatching {
                        context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                    }
                }
            }
        )

        Spacer(modifier = Modifier.weight(1f, fill = true))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .clip(RoundedCornerShape(ConcentricTokens.InnerCardRadius + 4.dp))
                .background(if (allReady) ZenColors.AccentMint else ZenColors.SurfaceCardHigh)
                .border(
                    width = 1.dp,
                    color = if (allReady) ZenColors.AccentMint else ZenColors.HairlineTop,
                    shape = RoundedCornerShape(ConcentricTokens.InnerCardRadius + 4.dp)
                )
                .tactilePress(confirmHaptic = true, onClick = onContinue),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (allReady) "Continue" else "Continue Anyway",
                style = ZenType.CardTitle.copy(
                    color = if (allReady) ZenColors.VoidBlack else ZenColors.TextPrimary
                )
            )
        }
    }
}

@Composable
private fun PermissionCard(
    index: Int,
    icon: ImageVector,
    title: String,
    description: String,
    privacyNote: String,
    granted: Boolean,
    onEnable: () -> Unit
) {
    val badgeBg by animateColorAsState(
        targetValue = if (granted) ZenColors.AccentMintContainer else ZenColors.SurfaceCardHigh,
        animationSpec = ZenMotion.expressiveSpring(),
        label = "permBg"
    )
    val badgePop by animateFloatAsState(
        targetValue = if (granted) 1.0f else 0.98f,
        animationSpec = ZenMotion.snappySpring(),
        label = "permPop"
    )

    ExpressiveSurface(
        modifier = Modifier
            .fillMaxWidth()
            .staggeredEntrance(index),
        accentGlow = if (granted) ZenColors.AccentMint else null
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(ConcentricTokens.InnerCardRadius))
                    .background(if (granted) ZenColors.AccentMintContainer else ZenColors.SurfaceCardHigh),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = if (granted) ZenColors.AccentMint else ZenColors.TextPrimary,
                    modifier = Modifier.size(21.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(text = title, style = ZenType.CardTitle)
                Text(text = description, style = ZenType.Body)
                Text(
                    text = privacyNote,
                    style = ZenType.MicroLabel.copy(color = ZenColors.TextTertiary)
                )
            }

            Box(
                modifier = Modifier
                    .graphicsLayer {
                        scaleX = badgePop
                        scaleY = badgePop
                    }
                    .clip(RoundedCornerShape(ConcentricTokens.ChipRadius))
                    .background(badgeBg)
                    .border(
                        width = 1.dp,
                        color = if (granted) ZenColors.AccentMint.copy(alpha = 0.45f) else ZenColors.HairlineTop,
                        shape = RoundedCornerShape(ConcentricTokens.ChipRadius)
                    )
                    .tactilePress(enabled = !granted, confirmHaptic = true, onClick = onEnable)
                    .padding(horizontal = 14.dp, vertical = 9.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (granted) "Granted ✓" else "Enable",
                    style = ZenType.MicroLabel.copy(
                        color = if (granted) ZenColors.AccentMint else ZenColors.TextPrimary
                    )
                )
            }
        }
    }
}
