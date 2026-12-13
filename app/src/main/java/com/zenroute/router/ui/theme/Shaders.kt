package com.zenroute.router.ui.theme

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush

/**
 * Restrained GPU AGSL Shaders for Android 13+ (ULTRA tier).
 * Avoids heavy full-screen blur passes; renders crisp micro-specular edge light and
 * subtle breathing status aura with negligible GPU cost.
 */
object ZenShaders {

    private const val AMBIENT_AURA_AGSL = """
        uniform float2 iResolution;
        uniform float iTime;
        uniform float iActive;
        uniform float4 iAccent;

        half4 main(float2 fragCoord) {
            float2 uv = fragCoord / max(iResolution, float2(1.0));
            float2 center = float2(0.5, 0.44);
            float2 d = (uv - center) * float2(iResolution.x / max(iResolution.y, 1.0), 1.0);
            float dist = length(d);

            float wave = 0.5 + 0.5 * sin(iTime * 1.9 - dist * 5.0);
            float core = exp(-dist * (3.8 - 0.6 * iActive));
            float rim = exp(-abs(dist - 0.36) * 14.0) * (0.28 + 0.22 * wave) * iActive;

            float intensity = (core * (0.12 + 0.16 * iActive) + rim) * 0.85;
            half3 col = half3(iAccent.rgb) * half(intensity);
            return half4(col, half(clamp(intensity, 0.0, 0.45)));
        }
    """

    private const val SPECULAR_SURFACE_AGSL = """
        uniform float2 iResolution;
        uniform float iPhase;

        half4 main(float2 fragCoord) {
            float2 uv = fragCoord / max(iResolution, float2(1.0));
            float topEdge = exp(-uv.y * 14.0) * 0.14;
            float sweepX = fract(iPhase) * 1.6 - 0.3;
            float sheen = exp(-pow((uv.x - sweepX) * 4.2, 2.0)) * exp(-uv.y * 5.5) * 0.07;
            float alpha = clamp(topEdge + sheen, 0.0, 0.22);
            return half4(half3(1.0), half(alpha));
        }
    """

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun createAuraShader(): RuntimeShader = RuntimeShader(AMBIENT_AURA_AGSL)

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun createSpecularShader(): RuntimeShader = RuntimeShader(SPECULAR_SURFACE_AGSL)

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun auraBrush(
        shader: RuntimeShader,
        width: Float,
        height: Float,
        timeSec: Float,
        activeFraction: Float,
        accent: Color
    ): Brush {
        shader.setFloatUniform("iResolution", width.coerceAtLeast(1f), height.coerceAtLeast(1f))
        shader.setFloatUniform("iTime", timeSec)
        shader.setFloatUniform("iActive", activeFraction)
        shader.setFloatUniform("iAccent", accent.red, accent.green, accent.blue, accent.alpha)
        return ShaderBrush(shader)
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun specularBrush(
        shader: RuntimeShader,
        width: Float,
        height: Float,
        phase: Float
    ): Brush {
        shader.setFloatUniform("iResolution", width.coerceAtLeast(1f), height.coerceAtLeast(1f))
        shader.setFloatUniform("iPhase", phase)
        return ShaderBrush(shader)
    }
}
