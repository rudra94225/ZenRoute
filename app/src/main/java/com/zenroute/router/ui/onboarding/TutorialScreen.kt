package com.zenroute.router.ui.onboarding

import androidx.compose.runtime.Composable
import com.zenroute.router.ui.components.ZenTab

/**
 * Compatibility entry point delegating to the live-UI InteractiveTutorialOverlay.
 * The primary tour runs directly anchored over MainScaffold immediately after Permissions.
 */
@Composable
fun TutorialScreen(
    onFinish: () -> Unit
) {
    InteractiveTutorialOverlay(
        anchors = emptyMap(),
        tabBounds = emptyMap(),
        onSelectTab = { _: ZenTab -> },
        onFinish = onFinish
    )
}
