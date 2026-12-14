package com.zenroute.router.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenroute.router.ui.theme.ZenColors
import com.zenroute.router.ui.theme.ZenMotion
import com.zenroute.router.ui.theme.ZenType

@Composable
fun ProviderHealthRing(
    hasKey: Boolean,
    cooldownProgress: Float,
    cooldownSec: Int,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val animatedSweep by animateFloatAsState(
        targetValue = when {
            !hasKey -> 0f
            cooldownSec > 0 -> (1f - cooldownProgress).coerceIn(0.06f, 1f)
            else -> 1f
        },
        animationSpec = ZenMotion.settleSpring(),
        label = "healthSweep"
    )

    val ringColor = when {
        !hasKey -> ZenColors.TextTertiary.copy(alpha = 0.25f)
        cooldownSec > 0 -> ZenColors.AccentAmber
        else -> accentColor
    }

    Box(
        modifier = modifier
            .size(44.dp)
            .drawWithCache {
                val strokePx = 3.dp.toPx()
                val pad = strokePx / 2f
                val arcSize = Size(size.width - strokePx, size.height - strokePx)
                val topLeft = Offset(pad, pad)
                val innerRadius = (size.minDimension - strokePx * 2f) / 2f
                val trackStroke = Stroke(width = strokePx)
                val activeStroke = Stroke(width = strokePx, cap = StrokeCap.Round)

                onDrawBehind {
                    if (hasKey) {
                        drawCircle(
                            color = ringColor.copy(alpha = 0.09f),
                            radius = innerRadius
                        )
                    }
                    drawArc(
                        color = Color.White.copy(alpha = 0.08f),
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = trackStroke
                    )
                    if (animatedSweep > 0f) {
                        drawArc(
                            color = ringColor,
                            startAngle = -90f,
                            sweepAngle = 360f * animatedSweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = activeStroke
                        )
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = when {
                !hasKey -> "—"
                cooldownSec > 0 -> "${cooldownSec}s"
                else -> "OK"
            },
            style = ZenType.MonoBadge.copy(
                fontSize = 10.5.sp,
                color = when {
                    !hasKey -> ZenColors.TextTertiary
                    cooldownSec > 0 -> ZenColors.AccentAmber
                    else -> ZenColors.TextPrimary
                }
            )
        )
    }
}
