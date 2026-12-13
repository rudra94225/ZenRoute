package com.zenroute.router

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.zenroute.router.ui.onboarding.OnboardingFlow
import com.zenroute.router.ui.screens.MainScaffold
import com.zenroute.router.ui.theme.ZenTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        val app = application as ZenRouteApp
        setContent {
            ZenTheme(graphicsTier = app.graphicsTier) {
                val settings by app.appPrefs.settings.collectAsState()
                if (!settings.onboardingDone) {
                    OnboardingFlow(
                        appPrefs = app.appPrefs,
                        onCompleted = { }
                    )
                } else {
                    MainScaffold(app = app)
                }
            }
        }
    }
}
