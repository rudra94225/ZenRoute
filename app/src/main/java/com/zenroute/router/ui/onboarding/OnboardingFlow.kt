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

/**
 * Enforces exact sequence:
 * 1. Email & Username Setup -> 2. Permissions Setup -> 3. Interactive App Tutorial -> Main App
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
            (slideInHorizontally { it / 4 } + fadeIn()) togetherWith
                (slideOutHorizontally { -it / 4 } + fadeOut())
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
            1 -> PermissionsScreen(
                onContinue = { step = 2 }
            )
            else -> TutorialScreen(
                onFinish = {
                    appPrefs.setOnboardingDone(true)
                    onCompleted()
                }
            )
        }
    }
}
