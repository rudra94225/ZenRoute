package com.zenroute.router.ui.theme

import androidx.compose.ui.unit.dp

/**
 * Optical concentric geometry: outerRadius = innerRadius + containerPadding.
 * Guarantees nested cards, buttons, and pills align with mathematical precision.
 */
object ConcentricTokens {
    val ScreenHorizontalPad = 18.dp

    val OuterCardRadius = 28.dp
    val OuterCardPad = 14.dp
    val InnerCardRadius = 14.dp // 28 - 14 = 14

    val HeroCardRadius = 32.dp
    val HeroCardPad = 16.dp
    val HeroInnerRadius = 16.dp // 32 - 16 = 16

    val NavDockRadius = 32.dp
    val NavDockPad = 6.dp
    val NavPillRadius = 26.dp   // 32 - 6 = 26

    val ChipRadius = 999.dp
}
