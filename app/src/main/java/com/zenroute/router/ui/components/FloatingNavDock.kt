package com.zenroute.router.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenroute.router.ui.theme.ConcentricTokens
import com.zenroute.router.ui.theme.ZenColors
import com.zenroute.router.ui.theme.ZenIcons
import com.zenroute.router.ui.theme.ZenMotion
import com.zenroute.router.ui.theme.ZenType
import com.zenroute.router.ui.theme.tactilePress
import kotlin.math.abs

enum class ZenTab(val label: String, val icon: ImageVector) {
    HOME("Router", ZenIcons.Pulse),
    PROVIDERS("Keys", ZenIcons.Key),
    CHAT("Chat", ZenIcons.Chat),
    CONNECT("Link", ZenIcons.Link)
}

@Composable
fun FloatingNavDock(
    selectedTab: ZenTab,
    onSelectTab: (ZenTab) -> Unit,
    modifier: Modifier = Modifier,
    isRouterLive: Boolean = false,
    onTabBoundsChanged: (ZenTab, Rect) -> Unit = { _, _ -> }
) {
    val tabs = ZenTab.entries
    val selectedIdx = tabs.indexOf(selectedTab).coerceAtLeast(0)
    val density = LocalDensity.current
    val dockShape = remember { RoundedCornerShape(ConcentricTokens.NavDockRadius) }
    val pillShape = remember { RoundedCornerShape(ConcentricTokens.NavPillRadius) }

    val scrimBrush = remember {
        Brush.verticalGradient(
            0f to Color.Transparent,
            0.42f to ZenColors.VoidBlack.copy(alpha = 0.78f),
            1f to ZenColors.VoidBlack
        )
    }
    val dockBorderBrush = remember {
        Brush.verticalGradient(
            listOf(ZenColors.HairlineTop, ZenColors.HairlineMid, ZenColors.HairlineBottom)
        )
    }
    val pillFillBrush = remember {
        Brush.verticalGradient(
            listOf(
                ZenColors.AccentMint.copy(alpha = 0.22f),
                ZenColors.AccentMint.copy(alpha = 0.09f)
            )
        )
    }
    val pillBorderBrush = remember {
        Brush.verticalGradient(
            listOf(
                ZenColors.AccentMint.copy(alpha = 0.45f),
                ZenColors.AccentMint.copy(alpha = 0.14f)
            )
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(scrimBrush)
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
                .height(66.dp)
                .clip(dockShape)
                .background(ZenColors.SurfaceFloating)
                .border(width = 1.dp, brush = dockBorderBrush, shape = dockShape)
                .padding(ConcentricTokens.NavDockPad)
        ) {
            val slotWidth = maxWidth / tabs.size
            val slotWidthPx = with(density) { slotWidth.toPx() }
            val indicatorOffsetPx by animateFloatAsState(
                targetValue = slotWidthPx * selectedIdx,
                animationSpec = ZenMotion.expressiveSpring(),
                label = "dockIndicatorOffsetPx"
            )

            // GPU render-phase translation (zero layout passes during spring glide)
            Box(
                modifier = Modifier
                    .graphicsLayer { translationX = indicatorOffsetPx }
                    .width(slotWidth)
                    .fillMaxHeight()
                    .clip(pillShape)
                    .background(pillFillBrush)
                    .border(width = 1.dp, brush = pillBorderBrush, shape = pillShape)
            )

            Row(modifier = Modifier.fillMaxSize()) {
                tabs.forEach { tab ->
                    val isSelected = tab == selectedTab
                    var lastReportedBounds by remember(tab) { mutableStateOf<Rect?>(null) }

                    val tint by animateColorAsState(
                        targetValue = if (isSelected) ZenColors.AccentMint else ZenColors.TextSecondary,
                        animationSpec = ZenMotion.settleSpring(),
                        label = "tabTint_${tab.name}"
                    )
                    val iconScale by animateFloatAsState(
                        targetValue = if (isSelected) 1.08f else 0.96f,
                        animationSpec = ZenMotion.snappySpring(),
                        label = "tabScale_${tab.name}"
                    )
                    val iconLiftPx by animateFloatAsState(
                        targetValue = if (isSelected) with(density) { (-1.5).dp.toPx() } else 0f,
                        animationSpec = ZenMotion.snappySpring(),
                        label = "tabLiftPx_${tab.name}"
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .onGloballyPositioned { coords ->
                                val rect = coords.boundsInRoot()
                                val prev = lastReportedBounds
                                val changed = prev == null ||
                                    abs(prev.left - rect.left) > 0.5f ||
                                    abs(prev.top - rect.top) > 0.5f ||
                                    abs(prev.right - rect.right) > 0.5f ||
                                    abs(prev.bottom - rect.bottom) > 0.5f
                                if (changed) {
                                    lastReportedBounds = rect
                                    onTabBoundsChanged(tab, rect)
                                }
                            }
                            .tactilePress(pressedScale = 0.93f) { onSelectTab(tab) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(contentAlignment = Alignment.TopEnd) {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = tab.label,
                                tint = tint,
                                modifier = Modifier
                                    .graphicsLayer {
                                        translationY = iconLiftPx
                                        scaleX = iconScale
                                        scaleY = iconScale
                                    }
                                    .size(20.dp)
                            )
                            if (tab == ZenTab.HOME && isRouterLive) {
                                Box(
                                    modifier = Modifier
                                        .offset(x = 5.dp, y = (-2).dp)
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(ZenColors.AccentMint)
                                )
                            }
                        }
                        Text(
                            text = tab.label,
                            style = ZenType.MicroLabel.copy(
                                color = tint,
                                fontSize = 10.5.sp,
                                letterSpacing = 0.4.sp
                            ),
                            modifier = Modifier.padding(top = 3.dp)
                        )
                    }
                }
            }
        }
    }
}
