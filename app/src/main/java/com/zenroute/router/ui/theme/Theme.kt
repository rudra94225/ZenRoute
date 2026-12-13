package com.zenroute.router.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import com.zenroute.router.core.GraphicsTier

val LocalGraphicsTier = staticCompositionLocalOf { GraphicsTier.BALANCED }

private val ZenDarkScheme = darkColorScheme(
    primary = ZenColors.AccentMint,
    onPrimary = ZenColors.VoidBlack,
    secondary = ZenColors.AccentBlue,
    onSecondary = ZenColors.VoidBlack,
    background = ZenColors.VoidBlack,
    onBackground = ZenColors.TextPrimary,
    surface = ZenColors.SurfaceCard,
    onSurface = ZenColors.TextPrimary,
    surfaceVariant = ZenColors.SurfaceCardHigh,
    onSurfaceVariant = ZenColors.TextSecondary,
    error = ZenColors.AccentCoral
)

@Composable
fun ZenTheme(
    graphicsTier: GraphicsTier,
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(LocalGraphicsTier provides graphicsTier) {
        MaterialTheme(
            colorScheme = ZenDarkScheme,
            typography = ZenMaterialTypography,
            content = content
        )
    }
}
