package com.zenroute.router.ui.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import com.zenroute.router.ui.theme.ZenMotion
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.zenroute.router.ui.components.ExpressiveSurface
import com.zenroute.router.ui.theme.ConcentricTokens
import com.zenroute.router.ui.theme.ZenColors
import com.zenroute.router.ui.theme.ZenIcons
import com.zenroute.router.ui.theme.ZenType
import com.zenroute.router.ui.theme.tactilePress

private data class TutorialCardData(
    val tag: String,
    val title: String,
    val body: String,
    val icon: ImageVector
)

@Composable
fun TutorialScreen(
    onFinish: () -> Unit
) {
    val slides = remember {
        listOf(
            TutorialCardData(
                tag = "PLUG & ROUTE",
                title = "Add 2–5 Free API Keys",
                body = "Paste free keys from Groq, Cerebras, Gemini, Mistral, or OpenRouter—encrypted locally via Android Keystore. Add any custom OpenAI URL too.",
                icon = ZenIcons.Key
            ),
            TutorialCardData(
                tag = "ZERO-DOWNTIME FAILOVER",
                title = "Automatic 429 Switching",
                body = "When one provider hits a free-tier limit, ZenRoute reads its Retry-After cooldown header and silently switches your request to the next healthy provider.",
                icon = ZenIcons.Pulse
            ),
            TutorialCardData(
                tag = "ANDROID SUPERPOWERS",
                title = "Pocket LAN, Highlight AI & Tile",
                body = "Toggle ZenRoute from Quick Settings, connect your laptop via Hotspot QR code, or highlight text in any app and tap Ask ZenRoute AI.",
                icon = ZenIcons.Spark
            )
        )
    }

    var page by remember { mutableIntStateOf(0) }
    val isLast = page == slides.lastIndex

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ZenColors.VoidBlack)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = ConcentricTokens.ScreenHorizontalPad, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "STEP 3 OF 3 • QUICK TOUR",
                style = ZenType.MicroLabel.copy(color = ZenColors.AccentMint)
            )
            Text(
                text = "Skip",
                style = ZenType.Body.copy(color = ZenColors.TextSecondary),
                modifier = Modifier
                    .tactilePress(onClick = onFinish)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }

        Spacer(modifier = Modifier.weight(0.5f))

        AnimatedContent(
            targetState = page,
            transitionSpec = {
                (slideInHorizontally { it / 3 } + fadeIn()) togetherWith
                    (slideOutHorizontally { -it / 3 } + fadeOut())
            },
            label = "tutorialSlide"
        ) { idx ->
            val item = slides[idx]
            ExpressiveSurface(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = ConcentricTokens.HeroCardRadius,
                contentPadding = 24.dp,
                accentGlow = ZenColors.AccentMint
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(RoundedCornerShape(ConcentricTokens.HeroInnerRadius))
                            .background(ZenColors.AccentMintContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = item.title,
                            tint = ZenColors.AccentMint,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Text(
                        text = item.tag,
                        style = ZenType.MicroLabel.copy(color = ZenColors.AccentMint)
                    )
                    Text(text = item.title, style = ZenType.DisplayHero)
                    Text(text = item.body, style = ZenType.Body)
                }
            }
        }

        // Progress dots
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            slides.indices.forEach { i ->
                val dotW by animateDpAsState(
                    targetValue = if (i == page) 26.dp else 6.dp,
                    animationSpec = ZenMotion.expressiveSpring(),
                    label = "dotW_$i"
                )
                Box(
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .width(dotW)
                        .height(6.dp)
                        .clip(RoundedCornerShape(ConcentricTokens.ChipRadius))
                        .background(if (i == page) ZenColors.AccentMint else ZenColors.SurfaceCardHigh)
                )
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .clip(RoundedCornerShape(ConcentricTokens.InnerCardRadius + 4.dp))
                .background(ZenColors.AccentMint)
                .tactilePress(confirmHaptic = true) {
                    if (isLast) onFinish() else page++
                },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (isLast) "Launch ZenRoute" else "Next",
                style = ZenType.CardTitle.copy(color = ZenColors.VoidBlack)
            )
        }
    }
}
