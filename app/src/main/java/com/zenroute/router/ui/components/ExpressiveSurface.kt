package com.zenroute.router.ui.components

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.zenroute.router.core.GraphicsTier
import com.zenroute.router.ui.theme.ConcentricTokens
import com.zenroute.router.ui.theme.LocalGraphicsTier
import com.zenroute.router.ui.theme.ZenColors
import com.zenroute.router.ui.theme.ZenShaders

@Composable
fun ExpressiveSurface(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = ConcentricTokens.OuterCardRadius,
    contentPadding: Dp = ConcentricTokens.OuterCardPad,
    containerColor: Color = ZenColors.SurfaceCard,
    accentGlow: Color? = null,
    elevatedGlassEdge: Boolean = true,
    content: @Composable BoxScope.() -> Unit
) {
    val tier = LocalGraphicsTier.current
    val shape = RoundedCornerShape(cornerRadius)

    val borderBrush = remember(accentGlow, elevatedGlassEdge) {
        if (accentGlow != null) {
            Brush.verticalGradient(
                listOf(
                    accentGlow.copy(alpha = 0.48f),
                    accentGlow.copy(alpha = 0.14f),
                    ZenColors.HairlineBottom
                )
            )
        } else if (elevatedGlassEdge) {
            Brush.verticalGradient(
                listOf(
                    ZenColors.HairlineTop,
                    ZenColors.HairlineMid,
                    ZenColors.HairlineBottom
                )
            )
        } else {
            Brush.verticalGradient(listOf(ZenColors.HairlineMid, ZenColors.HairlineBottom))
        }
    }

    val specularShader = remember(tier) {
        if (tier == GraphicsTier.ULTRA && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ZenShaders.createSpecularShader()
        } else {
            null
        }
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(containerColor)
            .drawBehind {
                if (elevatedGlassEdge) {
                    if (specularShader != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        val brush = ZenShaders.specularBrush(
                            shader = specularShader,
                            width = size.width,
                            height = size.height,
                            phase = 0.25f
                        )
                        drawRect(brush = brush)
                    } else {
                        drawRect(
                            brush = Brush.verticalGradient(
                                colorStops = arrayOf(
                                    0f to Color.White.copy(alpha = 0.055f),
                                    0.22f to Color.Transparent
                                )
                            )
                        )
                    }
                }
            }
            .border(width = 1.dp, brush = borderBrush, shape = shape)
            .padding(contentPadding),
        content = content
    )
}
