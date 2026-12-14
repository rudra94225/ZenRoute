package com.zenroute.router.ui.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import com.zenroute.router.ui.components.ExpressiveSurface
import com.zenroute.router.ui.components.ZenTab
import com.zenroute.router.ui.theme.ConcentricTokens
import com.zenroute.router.ui.theme.ZenColors
import com.zenroute.router.ui.theme.ZenHaptics
import com.zenroute.router.ui.theme.ZenIcons
import com.zenroute.router.ui.theme.ZenMotion
import com.zenroute.router.ui.theme.ZenType
import com.zenroute.router.ui.theme.tactilePress
import kotlinx.coroutines.delay

object TourAnchors {
    const val POWER_ORB = "power_orb"
    const val PROVIDERS_HEADER = "providers_header"
    const val CHAT_TOP_BAR = "chat_top_bar"
    const val CONNECT_LAN_CARD = "connect_lan_card"
}

private data class TourStep(
    val tab: ZenTab,
    val anchorKey: String?,
    val badge: String,
    val headline: String,
    val body: String,
    val icon: ImageVector,
    val showSystemPreview: Boolean = false
)

@Composable
fun InteractiveTutorialOverlay(
    anchors: Map<String, Rect>,
    tabBounds: Map<ZenTab, Rect>,
    onSelectTab: (ZenTab) -> Unit,
    onFinish: () -> Unit
) {
    val view = LocalView.current
    val density = LocalDensity.current

    val steps = remember {
        listOf(
            TourStep(
                tab = ZenTab.HOME,
                anchorKey = TourAnchors.POWER_ORB,
                badge = "ROUTER TAB",
                headline = "One Tap to Go Live",
                body = "Tap the Power Orb to start your local proxy, watch latency, and switch active models.",
                icon = ZenIcons.Pulse
            ),
            TourStep(
                tab = ZenTab.PROVIDERS,
                anchorKey = TourAnchors.PROVIDERS_HEADER,
                badge = "KEYS TAB",
                headline = "Stack Free API Keys",
                body = "Add keys from Groq, Gemini, or OpenRouter. If one hits a 429 limit, ZenRoute fails over automatically.",
                icon = ZenIcons.Key
            ),
            TourStep(
                tab = ZenTab.CHAT,
                anchorKey = TourAnchors.CHAT_TOP_BAR,
                badge = "CHAT TAB",
                headline = "Stream, Attach & Save",
                body = "Switch models on the fly, attach code or images, and save AI outputs directly as files or .ZIPs.",
                icon = ZenIcons.Chat
            ),
            TourStep(
                tab = ZenTab.CONNECT,
                anchorKey = TourAnchors.CONNECT_LAN_CARD,
                badge = "LINK TAB",
                headline = "Share Over Pocket LAN",
                body = "Toggle Hotspot Mode and scan the QR to power VS Code, Cline, or terminal tools from your phone.",
                icon = ZenIcons.Link
            ),
            TourStep(
                tab = ZenTab.HOME,
                anchorKey = null,
                badge = "ANDROID SUPERPOWERS",
                headline = "AI Anywhere on Android",
                body = "Toggle ZenRoute from Quick Settings, or highlight text in any app and tap Ask ZenRoute AI.",
                icon = ZenIcons.Spark,
                showSystemPreview = true
            )
        )
    }

    var stepIndex by remember { mutableIntStateOf(0) }
    var celebrating by remember { mutableStateOf(false) }

    val current = steps[stepIndex]
    val isLast = stepIndex == steps.lastIndex

    LaunchedEffect(stepIndex) {
        onSelectTab(steps[stepIndex].tab)
    }

    LaunchedEffect(celebrating) {
        if (celebrating) {
            ZenHaptics.confirm(view)
            delay(650L)
            onSelectTab(ZenTab.HOME)
            onFinish()
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { }
            )
    ) {
        val screenH = with(density) { maxHeight.toPx() }
        val screenW = with(density) { maxWidth.toPx() }
        val padPx = with(density) { 10.dp.toPx() }
        val cornerPx = with(density) { 26.dp.toPx() }

        val rawTarget: Rect? = current.anchorKey?.let { anchors[it] } ?: tabBounds[current.tab]
        val hasSpotlight = !current.showSystemPreview && rawTarget != null && rawTarget.width > 10f

        val targetLeft = if (hasSpotlight) (rawTarget!!.left - padPx).coerceAtLeast(8f) else screenW * 0.5f
        val targetTop = if (hasSpotlight) (rawTarget!!.top - padPx).coerceAtLeast(8f) else screenH * 0.5f
        val targetRight = if (hasSpotlight) (rawTarget!!.right + padPx).coerceAtMost(screenW - 8f) else screenW * 0.5f
        val targetBottom = if (hasSpotlight) (rawTarget!!.bottom + padPx).coerceAtMost(screenH - 8f) else screenH * 0.5f

        val animLeft by animateFloatAsState(targetLeft, ZenMotion.expressiveSpring(), label = "spotL")
        val animTop by animateFloatAsState(targetTop, ZenMotion.expressiveSpring(), label = "spotT")
        val animRight by animateFloatAsState(targetRight, ZenMotion.expressiveSpring(), label = "spotR")
        val animBottom by animateFloatAsState(targetBottom, ZenMotion.expressiveSpring(), label = "spotB")
        val spotAlpha by animateFloatAsState(if (hasSpotlight) 1f else 0f, ZenMotion.settleSpring(), label = "spotA")

        val dockRect = tabBounds[current.tab]
        val cutoutPath = remember { Path().apply { fillType = PathFillType.EvenOdd } }

        // Single-pass EvenOdd cutout path: zero full-screen Offscreen layer allocation (60fps even on LITE tier)
        Canvas(modifier = Modifier.fillMaxSize()) {
            cutoutPath.reset()
            cutoutPath.addRect(Rect(0f, 0f, size.width, size.height))

            if (dockRect != null && dockRect.width > 8f) {
                val dPad = 4.dp.toPx()
                val dCorner = 24.dp.toPx()
                cutoutPath.addRoundRect(
                    RoundRect(
                        left = dockRect.left - dPad,
                        top = dockRect.top - dPad,
                        right = dockRect.right + dPad,
                        bottom = dockRect.bottom + dPad,
                        cornerRadius = CornerRadius(dCorner, dCorner)
                    )
                )
            }

            if (spotAlpha > 0.02f && animRight > animLeft + 4f && animBottom > animTop + 4f) {
                cutoutPath.addRoundRect(
                    RoundRect(
                        left = animLeft,
                        top = animTop,
                        right = animRight,
                        bottom = animBottom,
                        cornerRadius = CornerRadius(cornerPx, cornerPx)
                    )
                )
            }

            drawPath(path = cutoutPath, color = ZenColors.ScrimDark)

            if (dockRect != null && dockRect.width > 8f) {
                val dPad = 4.dp.toPx()
                drawRoundRect(
                    color = ZenColors.AccentMint.copy(alpha = 0.65f),
                    topLeft = Offset(dockRect.left - dPad, dockRect.top - dPad),
                    size = Size(dockRect.width + dPad * 2f, dockRect.height + dPad * 2f),
                    cornerRadius = CornerRadius(24.dp.toPx(), 24.dp.toPx()),
                    style = Stroke(width = 1.5.dp.toPx())
                )
            }

            if (spotAlpha > 0.02f && animRight > animLeft + 4f && animBottom > animTop + 4f) {
                val topLeft = Offset(animLeft, animTop)
                val spotSize = Size(animRight - animLeft, animBottom - animTop)
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        listOf(
                            ZenColors.AccentMint.copy(alpha = 0.85f * spotAlpha),
                            ZenColors.AccentBlue.copy(alpha = 0.45f * spotAlpha)
                        )
                    ),
                    topLeft = topLeft,
                    size = spotSize,
                    cornerRadius = CornerRadius(cornerPx, cornerPx),
                    style = Stroke(width = 2.dp.toPx())
                )
            }
        }

        val spotCenterY = (animTop + animBottom) * 0.5f
        val placeAtBottom = current.showSystemPreview || spotCenterY < screenH * 0.52f

        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = ConcentricTokens.ScreenHorizontalPad)
                .padding(top = 14.dp, bottom = 92.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .heightIn(min = 36.dp)
                        .clip(RoundedCornerShape(ConcentricTokens.ChipRadius))
                        .background(ZenColors.SurfaceFloating)
                        .border(1.dp, ZenColors.HairlineTop, RoundedCornerShape(ConcentricTokens.ChipRadius))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "STEP 3 OF 3 • ${stepIndex + 1} / ${steps.size}",
                        style = ZenType.MicroLabel.copy(color = ZenColors.AccentMint)
                    )
                }

                Box(
                    modifier = Modifier
                        .heightIn(min = 42.dp)
                        .clip(RoundedCornerShape(ConcentricTokens.ChipRadius))
                        .background(ZenColors.SurfaceFloating)
                        .border(1.dp, ZenColors.HairlineTop, RoundedCornerShape(ConcentricTokens.ChipRadius))
                        .tactilePress {
                            onSelectTab(ZenTab.HOME)
                            onFinish()
                        }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Skip",
                        style = ZenType.MicroLabel.copy(color = ZenColors.TextPrimary)
                    )
                }
            }

            AnimatedVisibility(
                visible = !celebrating,
                enter = fadeIn() + slideInVertically(ZenMotion.expressiveSpring()) { it / 4 },
                exit = fadeOut() + slideOutVertically { it / 4 },
                modifier = Modifier
                    .align(if (placeAtBottom) Alignment.BottomCenter else Alignment.TopCenter)
                    .padding(top = if (placeAtBottom) 0.dp else 54.dp)
            ) {
                ExpressiveSurface(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = ConcentricTokens.HeroCardRadius,
                    contentPadding = 20.dp,
                    containerColor = ZenColors.SurfaceFloating,
                    accentGlow = ZenColors.AccentMint
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        AnimatedContent(
                            targetState = current,
                            transitionSpec = {
                                (fadeIn(ZenMotion.settleSpring()) + scaleIn(
                                    initialScale = 0.97f,
                                    animationSpec = ZenMotion.expressiveSpring()
                                )) togetherWith fadeOut()
                            },
                            label = "tourCardContent"
                        ) { step ->
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(ZenColors.AccentMintContainer)
                                            .border(1.dp, ZenColors.AccentMint.copy(alpha = 0.45f), RoundedCornerShape(12.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = step.icon,
                                            contentDescription = null,
                                            tint = ZenColors.AccentMint,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                    Column {
                                        Text(
                                            text = step.badge,
                                            style = ZenType.MicroLabel.copy(color = ZenColors.AccentMint)
                                        )
                                        Text(
                                            text = step.headline,
                                            style = ZenType.SectionTitle
                                        )
                                    }
                                }

                                Text(text = step.body, style = ZenType.Body)

                                if (step.showSystemPreview) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        MiniFeaturePill(
                                            icon = ZenIcons.Power,
                                            label = "Quick Tile",
                                            accent = ZenColors.AccentMint,
                                            modifier = Modifier.weight(1f)
                                        )
                                        MiniFeaturePill(
                                            icon = ZenIcons.Spark,
                                            label = "Highlight AI",
                                            accent = ZenColors.AccentBlue,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                steps.indices.forEach { i ->
                                    val w by animateDpAsState(
                                        targetValue = if (i == stepIndex) 22.dp else 6.dp,
                                        animationSpec = ZenMotion.expressiveSpring(),
                                        label = "tourDot_$i"
                                    )
                                    Box(
                                        modifier = Modifier
                                            .width(w)
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(ConcentricTokens.ChipRadius))
                                            .background(
                                                if (i <= stepIndex) ZenColors.AccentMint
                                                else ZenColors.SurfaceElevated
                                            )
                                    )
                                }
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (stepIndex > 0) {
                                    Box(
                                        modifier = Modifier
                                            .heightIn(min = 42.dp)
                                            .clip(RoundedCornerShape(ConcentricTokens.ChipRadius))
                                            .background(ZenColors.SurfaceCardHigh)
                                            .border(1.dp, ZenColors.HairlineMid, RoundedCornerShape(ConcentricTokens.ChipRadius))
                                            .tactilePress { stepIndex-- }
                                            .padding(horizontal = 16.dp, vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "Back",
                                            style = ZenType.MicroLabel.copy(color = ZenColors.TextSecondary)
                                        )
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .heightIn(min = 42.dp)
                                        .clip(RoundedCornerShape(ConcentricTokens.ChipRadius))
                                        .background(ZenColors.AccentMint)
                                        .tactilePress(confirmHaptic = isLast) {
                                            if (isLast) {
                                                celebrating = true
                                            } else {
                                                stepIndex++
                                            }
                                        }
                                        .padding(horizontal = 18.dp, vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (isLast) "Start Routing" else "Next",
                                        style = ZenType.MicroLabel.copy(color = ZenColors.VoidBlack)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = celebrating,
                enter = scaleIn(ZenMotion.spatialBounce()) + fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.Center)
            ) {
                ExpressiveSurface(
                    cornerRadius = ConcentricTokens.HeroCardRadius,
                    contentPadding = 24.dp,
                    accentGlow = ZenColors.AccentMint
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(CircleShape)
                                .background(ZenColors.AccentMintContainer)
                                .border(1.5.dp, ZenColors.AccentMint, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = ZenIcons.Check,
                                contentDescription = null,
                                tint = ZenColors.AccentMint,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Text("You're All Set", style = ZenType.SectionTitle)
                        Spacer(modifier = Modifier.height(2.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniFeaturePill(
    icon: ImageVector,
    label: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(ConcentricTokens.InnerCardRadius))
            .background(ZenColors.SurfaceLowest)
            .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(ConcentricTokens.InnerCardRadius))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = label,
            style = ZenType.MicroLabel.copy(color = ZenColors.TextPrimary)
        )
    }
}
