package com.zenroute.router.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.zenroute.router.ZenRouteApp
import com.zenroute.router.ui.components.FloatingNavDock
import com.zenroute.router.ui.components.ZenTab
import com.zenroute.router.ui.theme.ZenColors
import com.zenroute.router.ui.theme.ZenMotion

@Composable
fun MainScaffold(app: ZenRouteApp) {
    var selectedTab by remember { mutableStateOf(ZenTab.HOME) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ZenColors.VoidBlack)
    ) {
        AnimatedContent(
            targetState = selectedTab,
            transitionSpec = {
                val forward = targetState.ordinal >= initialState.ordinal
                val shift = if (forward) 48 else -48
                (slideInHorizontally(animationSpec = ZenMotion.expressiveSpring()) { shift } + fadeIn()) togetherWith
                    (slideOutHorizontally(animationSpec = ZenMotion.expressiveSpring()) { -shift } + fadeOut())
            },
            label = "mainTabContent"
        ) { tab ->
            when (tab) {
                ZenTab.HOME -> DashboardScreen(
                    app = app,
                    onGoToProviders = { selectedTab = ZenTab.PROVIDERS }
                )
                ZenTab.PROVIDERS -> ProvidersScreen(app = app)
                ZenTab.CHAT -> ChatScreen(app = app)
                ZenTab.CONNECT -> ConnectScreen(app = app)
            }
        }

        FloatingNavDock(
            selectedTab = selectedTab,
            onSelectTab = { selectedTab = it },
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}
