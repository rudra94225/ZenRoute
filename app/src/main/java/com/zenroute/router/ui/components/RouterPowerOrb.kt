package com.zenroute.router.ui.components

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenroute.router.core.GraphicsTier
import com.zenroute.router.ui.theme.LocalGraphicsTier
import com.zenroute.router.ui.theme.ZenColors
import com.zenroute.router.ui.theme.ZenIcons
import com.zenroute.router.ui.theme.ZenMotion
import com.zenroute.router.ui.theme.ZenShaders
import com.zenroute.router.ui.theme.ZenType
import com.zenroute.router.ui.theme.tactilePress

/**
 * Kinetic AMOLED power orb with zero idle frame redraws:
 * Infinite orbit, pulse, and AGSL shader loops only mount while the router is running
 * or actively transitioning, saving battery and GPU cycles in standby.
 */
@Composable
fun RouterPowerOrb(
    isRunning: Boolean,
    port: Int,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeFrac by animateFloatAsState(
        targetValue = if (isRunning) 1f else 0f,
        animationSpec = ZenMotion.expressiveSpring(),
        label = "orbActive"
    )
    val accent by animateColorAsState(
        targetValue = if (isRunning) ZenColors.AccentMint else ZenColors.AccentBlue,
        animationSpec = ZenMotion.settleSpring(),
        label = "orbAccent"
    )

    val shouldAnimateLoops = isRunning || activeFrac > 0.01f

    Box(
        modifier = modifier
            .size(172.dp)
            .semantics {
                role = Role.Button
                contentDescription = if (isRunning) "Stop ZenRoute proxy on port $port" else "Start ZenRoute proxy on port $port"
            }
            .tactilePress(pressedScale = 0.93f, confirmHaptic = true, onClick = onToggle),
        contentAlignment = Alignment.Center
    ) {
        if (shouldAnimateLoops) {
            ActiveOrbBackdrop(
                isRunning = isRunning,
                activeFrac = activeFrac,
                accent = accent
            )
        } else {
            StaticIdleOrbBackdrop(accent = accent)
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = ZenIcons.Power,
                contentDescription = null,
                tint = if (isRunning) ZenColors.AccentMint else ZenColors.TextPrimary,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = if (isRunning) "ONLINE" else "START",
                style = ZenType.MicroLabel.copy(
                    color = if (isRunning) ZenColors.AccentMint else ZenColors.TextPrimary,
                    fontSize = 11.5.sp,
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

@Composable
private fun StaticIdleOrbBackdrop(accent: Color) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawWithCache {
                val center = Offset(size.width / 2f, size.height / 2f)
                val baseRadius = size.minDimension * 0.34f
                val ringRadius = baseRadius + 9.5.dp.toPx()
                val arcTopLeft = Offset(center.x - ringRadius, center.y - ringRadius)
                val arcSize = Size(ringRadius * 2f, ringRadius * 2f)

                val glowBrush = Brush.radialGradient(
                    colors = listOf(accent.copy(alpha = 0.10f), Color.Transparent),
                    center = center,
                    radius = size.minDimension * 0.5f
                )
                val domeBrush = Brush.verticalGradient(
                    colors = listOf(ZenColors.SurfaceElevated, ZenColors.SurfaceCard),
                    startY = center.y - baseRadius,
                    endY = center.y + baseRadius
                )
                val rimBrush = Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.28f), Color.White.copy(alpha = 0.05f))
                )
                val sweepBrush = Brush.sweepGradient(
                    colors = listOf(Color.Transparent, accent.copy(alpha = 0.45f), accent),
                    center = center
                )
                val rimStroke = Stroke(width = 1.25.dp.toPx())
                val trackStroke = Stroke(width = 3.5.dp.toPx())
                val arcStroke = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round)

                onDrawBehind {
                    drawCircle(brush = glowBrush, radius = size.minDimension * 0.5f, center = center)
                    drawCircle(brush = domeBrush, radius = baseRadius, center = center)
                    drawCircle(brush = rimBrush, radius = baseRadius, center = center, style = rimStroke)
                    drawArc(
                        color = Color.White.copy(alpha = 0.07f),
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = arcTopLeft,
                        size = arcSize,
                        style = trackStroke
                    )
                    drawArc(
                        brush = sweepBrush,
                        startAngle = -90f,
                        sweepAngle = 76f,
                        useCenter = false,
                        topLeft = arcTopLeft,
                        size = arcSize,
                        style = arcStroke
                    )
                }
            }
    )
}

@Composable
private fun ActiveOrbBackdrop(
    isRunning: Boolean,
    activeFrac: Float,
    accent: Color
) {
    val tier = LocalGraphicsTier.current
    val infinite = rememberInfiniteTransition(label = "orbLoop")
    val orbitDeg by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4400, easing = LinearEasing),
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
        modifier = Modifier
            .fillMaxSize()
            .drawWithCache {
                val center = Offset(size.width / 2f, size.height / 2f)
                val baseRadius = size.minDimension * 0.34f
                val ringRadius = baseRadius + 9.5.dp.toPx()
                val arcTopLeft = Offset(center.x - ringRadius, center.y - ringRadius)
                val arcSize = Size(ringRadius * 2f, ringRadius * 2f)
                val outerRing = ringRadius + 6.dp.toPx()
                val outerTopLeft = Offset(center.x - outerRing, center.y - outerRing)
                val outerSize = Size(outerRing * 2f, outerRing * 2f)

                val domeBrush = Brush.verticalGradient(
                    colors = listOf(ZenColors.SurfaceElevated, ZenColors.SurfaceCard),
                    startY = center.y - baseRadius,
                    endY = center.y + baseRadius
                )
                val rimBrush = Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.30f), Color.White.copy(alpha = 0.05f))
                )
                val sweepBrush = Brush.sweepGradient(
                    colors = listOf(Color.Transparent, accent.copy(alpha = 0.45f), accent),
                    center = center
                )
                val innerMintBrush = Brush.radialGradient(
                    colors = listOf(ZenColors.AccentMint.copy(alpha = 0.15f), Color.Transparent),
                    center = Offset(center.x, center.y - baseRadius * 0.3f),
                    radius = baseRadius * 1.1f
                )
                val fallbackGlowBrush = Brush.radialGradient(
                    colors = listOf(accent.copy(alpha = 0.24f), Color.Transparent),
                    center = center,
                    radius = size.minDimension * 0.5f
                )
                val rippleStroke = Stroke(width = 1.5.dp.toPx())
                val rimStroke = Stroke(width = 1.25.dp.toPx())
                val trackStroke = Stroke(width = 3.5.dp.toPx())
                val arcStroke = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round)
                val trailStroke = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round)

                onDrawBehind {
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
                            brush = fallbackGlowBrush,
                            radius = size.minDimension * 0.5f,
                            center = center,
                            alpha = (0.35f + 0.65f * activeFrac).coerceIn(0f, 1f)
                        )
                    }

                    if (activeFrac > 0.05f) {
                        val rippleRadius = baseRadius + (size.minDimension * 0.16f * pulseFrac)
                        drawCircle(
                            color = ZenColors.AccentMint.copy(alpha = (1f - pulseFrac) * 0.36f * activeFrac),
                            radius = rippleRadius,
                            center = center,
                            style = rippleStroke
                        )
                    }

                    drawCircle(brush = domeBrush, radius = baseRadius, center = center)

                    if (activeFrac > 0.01f) {
                        drawCircle(
                            brush = innerMintBrush,
                            radius = baseRadius,
                            center = center,
                            alpha = activeFrac.coerceIn(0f, 1f)
                        )
                    }

                    drawCircle(brush = rimBrush, radius = baseRadius, center = center, style = rimStroke)

                    drawArc(
                        color = Color.White.copy(alpha = 0.07f),
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = arcTopLeft,
                        size = arcSize,
                        style = trackStroke
                    )

                    drawArc(
                        brush = sweepBrush,
                        startAngle = if (isRunning) orbitDeg else -90f,
                        sweepAngle = 76f + 168f * activeFrac,
                        useCenter = false,
                        topLeft = arcTopLeft,
                        size = arcSize,
                        style = arcStroke
                    )

                    if (activeFrac > 0.05f) {
                        drawArc(
                            color = ZenColors.AccentMint.copy(alpha = 0.24f * activeFrac),
                            startAngle = -orbitDeg * 0.7f,
                            sweepAngle = 64f,
                            useCenter = false,
                            topLeft = outerTopLeft,
                            size = outerSize,
                            style = trailStroke
                        )
                    }
                }
            }
    )
}
