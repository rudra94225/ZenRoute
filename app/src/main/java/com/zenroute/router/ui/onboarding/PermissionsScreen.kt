package com.zenroute.router.ui.onboarding

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.zenroute.router.ui.components.ExpressiveSurface
import com.zenroute.router.ui.theme.ConcentricTokens
import com.zenroute.router.ui.theme.ZenColors
import com.zenroute.router.ui.theme.ZenExtendedIcons
import com.zenroute.router.ui.theme.ZenHaptics
import com.zenroute.router.ui.theme.ZenIcons
import com.zenroute.router.ui.theme.ZenMotion
import com.zenroute.router.ui.theme.ZenType
import com.zenroute.router.ui.theme.staggeredEntrance
import com.zenroute.router.ui.theme.tactilePress

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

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

private fun canInstallPackages(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        context.packageManager.canRequestPackageInstalls()
    } else {
        true
    }
}

private enum class PermState {
    PENDING,
    GRANTED,
    DECLINED
}

@Composable
fun PermissionsScreen(
    onContinue: () -> Unit,
    onBack: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current

    if (onBack != null) {
        BackHandler(onBack = onBack)
    }

    val needsNotifCard = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    val needsInstallCard = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O

    var notifState by remember {
        mutableStateOf(if (hasNotificationPermission(context)) PermState.GRANTED else PermState.PENDING)
    }
    var notifPermanentlyDenied by remember { mutableStateOf(false) }

    var batteryState by remember {
        mutableStateOf(if (isIgnoringBatteryOpt(context)) PermState.GRANTED else PermState.PENDING)
    }
    var batteryRequestedOnce by remember { mutableStateOf(false) }

    var installState by remember {
        mutableStateOf(if (canInstallPackages(context)) PermState.GRANTED else PermState.PENDING)
    }
    var installRequestedOnce by remember { mutableStateOf(false) }

    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted || hasNotificationPermission(context)) {
            notifState = PermState.GRANTED
            notifPermanentlyDenied = false
            ZenHaptics.confirm(view)
        } else {
            notifState = PermState.DECLINED
            val activity = context.findActivity()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && activity != null) {
                notifPermanentlyDenied = !ActivityCompat.shouldShowRequestPermissionRationale(
                    activity,
                    Manifest.permission.POST_NOTIFICATIONS
                )
            }
            ZenHaptics.reject(view)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                if (hasNotificationPermission(context)) {
                    if (notifState != PermState.GRANTED) ZenHaptics.confirm(view)
                    notifState = PermState.GRANTED
                    notifPermanentlyDenied = false
                }
                if (isIgnoringBatteryOpt(context)) {
                    if (batteryState != PermState.GRANTED) ZenHaptics.confirm(view)
                    batteryState = PermState.GRANTED
                } else if (batteryRequestedOnce && batteryState != PermState.GRANTED) {
                    batteryState = PermState.DECLINED
                }
                if (canInstallPackages(context)) {
                    if (installState != PermState.GRANTED) ZenHaptics.confirm(view)
                    installState = PermState.GRANTED
                } else if (installRequestedOnce && installState != PermState.GRANTED) {
                    installState = PermState.DECLINED
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val coreRequiredTotal = (if (needsNotifCard) 1 else 0) + 1
    val coreGrantedCount = (if (needsNotifCard && notifState == PermState.GRANTED) 1 else 0) +
        (if (batteryState == PermState.GRANTED) 1 else 0)
    val allCoreReady = coreGrantedCount == coreRequiredTotal

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ZenColors.VoidBlack)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (onBack != null) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(ZenColors.SurfaceCard)
                                .border(1.dp, ZenColors.HairlineMid, CircleShape)
                                .tactilePress(onClick = onBack),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = ZenExtendedIcons.ArrowBack,
                                contentDescription = "Back",
                                tint = ZenColors.TextPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Text(
                        text = "$coreGrantedCount OF $coreRequiredTotal CORE READY",
                        style = ZenType.MicroLabel.copy(color = ZenColors.AccentMint)
                    )
                }
                Text(
                    text = "STEP 2 OF 3",
                    style = ZenType.MicroLabel.copy(color = ZenColors.TextSecondary)
                )
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.staggeredEntrance(1)
            ) {
                Text(text = "Smooth Local Routing", style = ZenType.DisplayHero)
                Text(
                    text = "Here is exactly what ZenRoute asks Android for—nothing hidden, and you can skip anything you prefer.",
                    style = ZenType.Body
                )
            }

            if (needsNotifCard) {
                PermissionRowCard(
                    index = 2,
                    icon = ZenIcons.Bell,
                    title = "Live Router Status",
                    oneLiner = "Shows which AI is active and gives you a one-tap Stop button in your shade.",
                    optionalBadge = null,
                    state = notifState,
                    declinedHint = if (notifPermanentlyDenied)
                        "Blocked in Android settings — tap Settings to turn it on anytime."
                    else
                        "No worries — the router still works, you just won't see the status pill.",
                    actionLabel = if (notifPermanentlyDenied) "Settings" else "Allow",
                    onAction = {
                        if (notifPermanentlyDenied) {
                            val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                            }
                            runCatching { context.startActivity(intent) }
                        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                )
            }

            PermissionRowCard(
                index = 3,
                icon = ZenIcons.BatteryBolt,
                title = "Unrestricted Background Server",
                oneLiner = "Stops Android from pausing your local proxy while your laptop or apps connect.",
                optionalBadge = null,
                state = batteryState,
                declinedHint = "Without this, Android may sleep the proxy when your screen turns off.",
                actionLabel = if (batteryState == PermState.DECLINED) "Retry" else "Allow",
                onAction = {
                    batteryRequestedOnce = true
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

            if (needsInstallCard) {
                PermissionRowCard(
                    index = 4,
                    icon = ZenIcons.InstallPackage,
                    title = "One-Tap In-App Updates",
                    oneLiner = "Lets ZenRoute install new GitHub releases directly inside the app.",
                    optionalBadge = "OPTIONAL",
                    state = installState,
                    declinedHint = "Totally optional — ZenRoute will ask again only if you download an update.",
                    actionLabel = if (installState == PermState.DECLINED) "Retry" else "Enable",
                    onAction = {
                        installRequestedOnce = true
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            val intent = Intent(
                                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                Uri.parse("package:${context.packageName}")
                            )
                            runCatching { context.startActivity(intent) }
                        }
                    }
                )
            }
        }

        // Pinned thumb-zone footer CTA
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(ZenColors.VoidBlack)
                .padding(horizontal = ConcentricTokens.ScreenHorizontalPad, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .clip(RoundedCornerShape(ConcentricTokens.HeroInnerRadius + 4.dp))
                    .background(if (allCoreReady) ZenColors.AccentMint else ZenColors.SurfaceCardHigh)
                    .border(
                        width = 1.dp,
                        color = if (allCoreReady) ZenColors.AccentMint else ZenColors.HairlineTop,
                        shape = RoundedCornerShape(ConcentricTokens.HeroInnerRadius + 4.dp)
                    )
                    .tactilePress(confirmHaptic = true, onClick = onContinue),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (allCoreReady) "Start Quick Tour" else "Continue to Quick Tour",
                    style = ZenType.ButtonLabel.copy(
                        color = if (allCoreReady) ZenColors.VoidBlack else ZenColors.TextPrimary
                    )
                )
            }

            if (!allCoreReady) {
                Text(
                    text = "You can adjust any skipped permission later in Android Settings.",
                    style = ZenType.MicroLabel.copy(color = ZenColors.TextTertiary),
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }
        }
    }
}

@Composable
private fun PermissionRowCard(
    index: Int,
    icon: ImageVector,
    title: String,
    oneLiner: String,
    optionalBadge: String?,
    state: PermState,
    declinedHint: String,
    actionLabel: String,
    onAction: () -> Unit
) {
    val isGranted = state == PermState.GRANTED
    val isDeclined = state == PermState.DECLINED

    val badgeBg by animateColorAsState(
        targetValue = when (state) {
            PermState.GRANTED -> ZenColors.AccentMintContainer
            PermState.DECLINED -> ZenColors.AccentAmberContainer
            PermState.PENDING -> ZenColors.SurfaceElevated
        },
        animationSpec = ZenMotion.expressiveSpring(),
        label = "permBg_$index"
    )
    val badgeBorder by animateColorAsState(
        targetValue = when (state) {
            PermState.GRANTED -> ZenColors.AccentMint.copy(alpha = 0.55f)
            PermState.DECLINED -> ZenColors.AccentAmber.copy(alpha = 0.5f)
            PermState.PENDING -> ZenColors.HairlineTop
        },
        animationSpec = ZenMotion.settleSpring(),
        label = "permBorder_$index"
    )
    val popScale by animateFloatAsState(
        targetValue = if (isGranted) 1.03f else 1f,
        animationSpec = ZenMotion.spatialBounce(),
        label = "permPop_$index"
    )

    ExpressiveSurface(
        modifier = Modifier
            .fillMaxWidth()
            .staggeredEntrance(index),
        accentGlow = when (state) {
            PermState.GRANTED -> ZenColors.AccentMint
            PermState.DECLINED -> ZenColors.AccentAmber
            PermState.PENDING -> null
        }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(ConcentricTokens.InnerCardRadius + 2.dp))
                        .background(
                            when (state) {
                                PermState.GRANTED -> ZenColors.AccentMintContainer
                                PermState.DECLINED -> ZenColors.AccentAmberContainer
                                PermState.PENDING -> ZenColors.SurfaceCardHigh
                            }
                        )
                        .border(
                            1.dp,
                            if (isGranted) ZenColors.AccentMint.copy(alpha = 0.4f) else ZenColors.HairlineMid,
                            RoundedCornerShape(ConcentricTokens.InnerCardRadius + 2.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    AnimatedContent(
                        targetState = isGranted,
                        transitionSpec = {
                            (scaleIn(ZenMotion.spatialBounce()) + fadeIn()) togetherWith
                                (scaleOut() + fadeOut())
                        },
                        label = "permIcon_$index"
                    ) { grantedNow ->
                        Icon(
                            imageVector = if (grantedNow) ZenIcons.Check else icon,
                            contentDescription = title,
                            tint = when {
                                grantedNow -> ZenColors.AccentMint
                                isDeclined -> ZenColors.AccentAmber
                                else -> ZenColors.TextPrimary
                            },
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(text = title, style = ZenType.CardTitle)
                        if (optionalBadge != null) {
                            Text(
                                text = optionalBadge,
                                style = ZenType.MicroLabel.copy(color = ZenColors.TextSecondary),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(ZenColors.SurfaceElevated)
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(text = oneLiner, style = ZenType.Body)
                }

                Box(
                    modifier = Modifier
                        .heightIn(min = 42.dp)
                        .graphicsLayer {
                            scaleX = popScale
                            scaleY = popScale
                        }
                        .clip(RoundedCornerShape(ConcentricTokens.ChipRadius))
                        .background(badgeBg)
                        .border(1.dp, badgeBorder, RoundedCornerShape(ConcentricTokens.ChipRadius))
                        .tactilePress(enabled = !isGranted, confirmHaptic = true, onClick = onAction)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (isGranted) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(ZenColors.AccentMint)
                            )
                        }
                        Text(
                            text = if (isGranted) "Granted" else actionLabel,
                            style = ZenType.MicroLabel.copy(
                                color = when (state) {
                                    PermState.GRANTED -> ZenColors.AccentMint
                                    PermState.DECLINED -> ZenColors.AccentAmber
                                    PermState.PENDING -> ZenColors.TextPrimary
                                }
                            )
                        )
                    }
                }
            }

            AnimatedVisibility(visible = isDeclined) {
                Text(
                    text = declinedHint,
                    style = ZenType.MicroLabel.copy(color = ZenColors.AccentAmber)
                )
            }
        }
    }
}
