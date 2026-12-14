package com.zenroute.router.ui.theme

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import kotlinx.coroutines.delay

object ZenMotion {
    fun <T> expressiveSpring() = spring<T>(
        dampingRatio = 0.74f,
        stiffness = 390f
    )

    fun <T> snappySpring() = spring<T>(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = 560f
    )

    fun <T> settleSpring() = spring<T>(
        dampingRatio = 0.88f,
        stiffness = 320f
    )

    fun <T> spatialBounce() = spring<T>(
        dampingRatio = 0.66f,
        stiffness = 340f
    )
}

object ZenHaptics {
    fun tick(view: View) {
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            HapticFeedbackConstants.SEGMENT_TICK
        } else {
            HapticFeedbackConstants.CLOCK_TICK
        }
        view.performHapticFeedback(code)
    }

    fun confirm(view: View) {
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
        } else {
            HapticFeedbackConstants.KEYBOARD_TAP
        }
        view.performHapticFeedback(code)
    }

    fun reject(view: View) {
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.REJECT
        } else {
            HapticFeedbackConstants.LONG_PRESS
        }
        view.performHapticFeedback(code)
    }
}

/**
 * Hardware-accelerated press scale-down with interruptible spring rebound + synced micro-haptics.
 */
fun Modifier.tactilePress(
    enabled: Boolean = true,
    pressedScale: Float = 0.96f,
    confirmHaptic: Boolean = false,
    onClick: () -> Unit
): Modifier = composed {
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) pressedScale else 1f,
        animationSpec = ZenMotion.snappySpring(),
        label = "tactileScale"
    )
    val pressAlpha by animateFloatAsState(
        targetValue = if (isPressed && enabled) 0.88f else 1f,
        animationSpec = ZenMotion.settleSpring(),
        label = "tactileAlpha"
    )

    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
            alpha = if (enabled) pressAlpha else 0.52f
        }
        .clickable(
            enabled = enabled,
            interactionSource = interactionSource,
            indication = null
        ) {
            if (confirmHaptic) ZenHaptics.confirm(view) else ZenHaptics.tick(view)
            onClick()
        }
}

/**
 * Staggered entrance animating strictly GPU-accelerated properties (translationY + scale + alpha).
 */
fun Modifier.staggeredEntrance(index: Int): Modifier = composed {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay((index * 36L).coerceAtMost(200L))
        visible = true
    }
    val progress by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = ZenMotion.expressiveSpring(),
        label = "stagger_$index"
    )
    this.graphicsLayer {
        val p = progress.coerceIn(0f, 1f)
        alpha = p
        translationY = (1f - p) * 20f
        val s = 0.975f + 0.025f * p
        scaleX = s
        scaleY = s
    }
}
