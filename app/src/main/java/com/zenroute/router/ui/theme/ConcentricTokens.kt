package com.zenroute.router.ui.theme

import androidx.compose.ui.unit.dp

/**
 * Optical concentric geometry (outerRadius = innerRadius + containerPadding)
 * anchored to a strict 4dp / 8dp rhythm.
 */
object ConcentricTokens {
    val Space4 = 4.dp
    val Space8 = 8.dp
    val Space12 = 12.dp
    val Space16 = 16.dp
    val Space20 = 20.dp
    val Space24 = 24.dp

    val ScreenHorizontalPad = 16.dp
    val MinTouchTarget = 48.dp

    val OuterCardRadius = 28.dp
    val OuterCardPad = 16.dp
    val InnerCardRadius = 12.dp // 28 - 16 = 12

    val HeroCardRadius = 32.dp
    val HeroCardPad = 16.dp
    val HeroInnerRadius = 16.dp // 32 - 16 = 16

    val SheetRadius = 32.dp

    val NavDockRadius = 32.dp
    val NavDockPad = 6.dp
    val NavPillRadius = 26.dp // 32 - 6 = 26

    val ChipRadius = 999.dp
}
