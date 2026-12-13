package com.zenroute.router.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenroute.router.ui.theme.ConcentricTokens
import com.zenroute.router.ui.theme.ZenColors
import com.zenroute.router.ui.theme.ZenIcons
import com.zenroute.router.ui.theme.ZenMotion
import com.zenroute.router.ui.theme.ZenType
import com.zenroute.router.ui.theme.tactilePress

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
    modifier: Modifier = Modifier
) {
    val tabs = ZenTab.entries
    val selectedIdx = tabs.indexOf(selectedTab).coerceAtLeast(0)
    val dockShape = RoundedCornerShape(ConcentricTokens.NavDockRadius)
    val pillShape = RoundedCornerShape(ConcentricTokens.NavPillRadius)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(66.dp)
                .clip(dockShape)
                .background(ZenColors.SurfaceFloating)
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        listOf(ZenColors.HairlineTop, ZenColors.HairlineMid, ZenColors.HairlineBottom)
                    ),
                    shape = dockShape
                )
                .padding(ConcentricTokens.NavDockPad)
        ) {
            val slotWidth = maxWidth / tabs.size
            val indicatorOffset by animateDpAsState(
                targetValue = slotWidth * selectedIdx,
                animationSpec = ZenMotion.expressiveSpring(),
                label = "dockIndicatorOffset"
            )

            Box(
                modifier = Modifier
                    .offset(x = indicatorOffset)
                    .width(slotWidth)
                    .fillMaxHeight()
                    .clip(pillShape)
                    .background(ZenColors.AccentMintContainer)
                    .border(
                        width = 1.dp,
                        color = ZenColors.AccentMint.copy(alpha = 0.28f),
                        shape = pillShape
                    )
            )

            Row(modifier = Modifier.fillMaxSize()) {
                tabs.forEach { tab ->
                    val isSelected = tab == selectedTab
                    val tint by animateColorAsState(
                        targetValue = if (isSelected) ZenColors.AccentMint else ZenColors.TextSecondary,
                        animationSpec = ZenMotion.settleSpring(),
                        label = "tabTint_${tab.name}"
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .tactilePress(pressedScale = 0.94f) { onSelectTab(tab) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = tab.label,
                            tint = tint,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = tab.label,
                            style = ZenType.MicroLabel.copy(
                                color = tint,
                                fontSize = 10.sp,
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
