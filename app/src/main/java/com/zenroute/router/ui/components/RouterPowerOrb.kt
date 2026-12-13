package com.zenroute.router.ui.components

import android.os.Build
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenroute.router.core.GraphicsTier
import com.zenroute.router.ui.theme.LocalGraphicsTier
import com.zenroute.router.ui.theme.ZenColors
import com.zenroute.router.ui.theme.ZenMotion
import com.zenroute.router.ui.theme.ZenShaders
import com.zenroute.router.ui.theme.ZenType
import com.zenroute.router.ui.theme.tactilePress

@Composable
fun RouterPowerOrb(
    isRunning: Boolean,
    port: Int,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tier = LocalGraphicsTier.current
    val activeFrac by animateFloatAsState(
        targetValue = if (isRunning) 1f else 0f,
        animationSpec = ZenMotion.expressiveSpring(),
        label = "orbActive"
    )

    val infinite = rememberInfiniteTransition(label = "orbLoop")
    val orbitDeg by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orbitDeg"
    )
    val pulseFrac by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulseFrac"
    )
    val shaderTime by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 62.83f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 20_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shaderTime"
    )

    val auraShader = remember(tier) {
        if (tier == GraphicsTier.ULTRA && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ZenShaders.createAuraShader()
        } else null
    }

    Box(
        modifier = modifier
            .size(168.dp)
            .tactilePress(pressedScale = 0.94f, confirmHaptic = true, onClick = onToggle),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val baseRadius = size.minDimension * 0.34f
            val accent = if (isRunning) ZenColors.AccentMint else ZenColors.AccentBlue

            if (auraShader != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val brush = ZenShaders.auraBrush(
                    shader = auraShader,
                    width = size.width,
                    height = size.height,
                    timeSec = shaderTime,
                    activeFraction = activeFrac,
                    accent = accent
                )
                drawCircle(brush = brush, radius = size.minDimension * 0.5f, center = center)
            } else {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            accent.copy(alpha = 0.08f + 0.16f * activeFrac),
                            Color.Transparent
                        ),
                        center = center,
                        radius = size.minDimension * 0.5f
                    ),
                    radius = size.minDimension * 0.5f,
                    center = center
                )
            }

            if (activeFrac > 0.05f) {
                val rippleRadius = baseRadius + (size.minDimension * 0.16f * pulseFrac)
                drawCircle(
                    color = ZenColors.AccentMint.copy(alpha = (1f - pulseFrac) * 0.35f * activeFrac),
                    radius = rippleRadius,
                    center = center,
                    style = Stroke(width = 1.5.dp.toPx())
                )
            }

            drawCircle(
                color = ZenColors.SurfaceCardHigh,
                radius = baseRadius,
                center = center
            )

            drawCircle(
                brush = Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = 0.24f),
                        Color.White.copy(alpha = 0.04f)
                    )
                ),
                radius = baseRadius,
                center = center,
                style = Stroke(width = 1.2.dp.toPx())
            )

            val ringRadius = baseRadius + 9.dp.toPx()
            val arcTopLeft = Offset(center.x - ringRadius, center.y - ringRadius)
            val arcSize = Size(ringRadius * 2f, ringRadius * 2f)

            drawArc(
                color = Color.White.copy(alpha = 0.08f),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = 3.5.dp.toPx())
            )

            drawArc(
                brush = Brush.sweepGradient(
                    colors = listOf(
                        Color.Transparent,
                        accent.copy(alpha = 0.45f),
                        accent
                    ),
                    center = center
                ),
                startAngle = if (isRunning) orbitDeg else -90f,
                sweepAngle = 72f + 165f * activeFrac,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round)
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = if (isRunning) "ONLINE" else "START",
                style = ZenType.MicroLabel.copy(
                    color = if (isRunning) ZenColors.AccentMint else ZenColors.TextPrimary,
                    fontSize = 12.sp,
                    letterSpacing = 1.6.sp
                )
            )
            Text(
                text = ":$port",
                style = ZenType.MonoBadge.copy(
                    color = if (isRunning) ZenColors.TextPrimary else ZenColors.TextTertiary
                )
            )
        }
    }
}
