package com.zenroute.router.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import com.zenroute.router.ZenRouteApp
import com.zenroute.router.ui.components.FloatingNavDock
import com.zenroute.router.ui.components.ZenTab
import com.zenroute.router.ui.onboarding.InteractiveTutorialOverlay
import com.zenroute.router.ui.theme.ZenColors
import com.zenroute.router.ui.theme.ZenMotion

@Composable
fun MainScaffold(app: ZenRouteApp) {
    val settings by app.appPrefs.settings.collectAsState()
    val snap by app.routerEngine.snapshot.collectAsState()
    var selectedTab by remember { mutableStateOf(ZenTab.HOME) }

    val anchors = remember { mutableStateMapOf<String, Rect>() }
    val tabBounds = remember { mutableStateMapOf<ZenTab, Rect>() }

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
                    onGoToProviders = { selectedTab = ZenTab.PROVIDERS },
                    onReplayTour = { app.appPrefs.setTutorialDone(false) },
                    onRegisterAnchor = { key, rect -> anchors[key] = rect }
                )
                ZenTab.PROVIDERS -> ProvidersScreen(
                    app = app,
                    onRegisterAnchor = { key, rect -> anchors[key] = rect }
                )
                ZenTab.CHAT -> ChatScreen(
                    app = app,
                    onRegisterAnchor = { key, rect -> anchors[key] = rect }
                )
                ZenTab.CONNECT -> ConnectScreen(
                    app = app,
                    onRegisterAnchor = { key, rect -> anchors[key] = rect }
                )
            }
        }

        FloatingNavDock(
            selectedTab = selectedTab,
            onSelectTab = { selectedTab = it },
            isRouterLive = snap.isRunning,
            onTabBoundsChanged = { tab, rect -> tabBounds[tab] = rect },
            modifier = Modifier.align(Alignment.BottomCenter)
        )

        AnimatedVisibility(
            visible = !settings.tutorialDone,
            enter = fadeIn(ZenMotion.settleSpring()),
            exit = fadeOut(ZenMotion.settleSpring())
        ) {
            InteractiveTutorialOverlay(
                anchors = anchors,
                tabBounds = tabBounds,
                onSelectTab = { selectedTab = it },
                onFinish = { app.appPrefs.setTutorialDone(true) }
            )
        }
    }
}
