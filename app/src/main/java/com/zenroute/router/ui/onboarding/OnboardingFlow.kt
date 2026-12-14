package com.zenroute.router.ui.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.zenroute.router.core.AppPrefs
import com.zenroute.router.ui.theme.ZenMotion

/**
 * Enforces exact Phase 3 sequence:
 * 1. Email & Username Setup
 * 2. Calm Permissions Briefing & Live Grant Flow
 * 3. Seamless transition straight into the real MainScaffold with the Interactive Spotlight Tour active.
 */
@Composable
fun OnboardingFlow(
    appPrefs: AppPrefs,
    onCompleted: () -> Unit
) {
    val settings by appPrefs.settings.collectAsState()
    var step by remember { mutableIntStateOf(0) }

    AnimatedContent(
        targetState = step,
        transitionSpec = {
            (slideInHorizontally(ZenMotion.expressiveSpring()) { it / 3 } + fadeIn()) togetherWith
                (slideOutHorizontally(ZenMotion.expressiveSpring()) { -it / 3 } + fadeOut())
        },
        label = "onboardingStep"
    ) { current ->
        when (current) {
            0 -> ProfileSetupScreen(
                initialUsername = settings.profile.username,
                initialEmail = settings.profile.email,
                onContinue = { username, email ->
                    appPrefs.updateProfile(username, email)
                    step = 1
                }
            )
            else -> PermissionsScreen(
                onContinue = {
                    appPrefs.completePreTourOnboarding()
                    onCompleted()
                }
            )
        }
    }
}
