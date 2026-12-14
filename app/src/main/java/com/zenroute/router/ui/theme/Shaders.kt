package com.zenroute.router.ui.theme

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush

/**
 * Restrained GPU AGSL Shaders for Android 13+ (ULTRA tier).
 * Renders crisp Liquid Glass specular top-edge refraction and a silky orbital aura
 * with negligible GPU cost and zero heavy blur passes.
 */
object ZenShaders {

    private const val AMBIENT_AURA_AGSL = """
        uniform float2 iResolution;
        uniform float iTime;
        uniform float iActive;
        uniform float4 iAccent;

        half4 main(float2 fragCoord) {
            float2 uv = fragCoord / max(iResolution, float2(1.0));
            float2 center = float2(0.5, 0.48);
            float2 d = (uv - center) * float2(iResolution.x / max(iResolution.y, 1.0), 1.0);
            float dist = length(d);
            float angle = atan(d.y, d.x);

            float wave = 0.5 + 0.5 * sin(iTime * 1.8 - dist * 5.2 + cos(angle * 2.0) * 0.4);
            float core = exp(-dist * (3.6 - 0.55 * iActive));
            float rim = exp(-abs(dist - 0.37) * 15.0) * (0.28 + 0.24 * wave) * iActive;

            float intensity = (core * (0.11 + 0.17 * iActive) + rim) * 0.88;
            half3 col = half3(iAccent.rgb) * half(intensity);
            return half4(col, half(clamp(intensity, 0.0, 0.48)));
        }
    """

    private const val SPECULAR_SURFACE_AGSL = """
        uniform float2 iResolution;
        uniform float iPhase;

        half4 main(float2 fragCoord) {
            float2 uv = fragCoord / max(iResolution, float2(1.0));
            float topEdge = exp(-uv.y * 15.0) * 0.13;
            float leftEdge = exp(-uv.x * 16.0) * exp(-uv.y * 4.5) * 0.05;
            float sweepX = fract(iPhase) * 1.6 - 0.3;
            float sheen = exp(-pow((uv.x - sweepX) * 4.0, 2.0)) * exp(-uv.y * 5.2) * 0.065;
            float alpha = clamp(topEdge + leftEdge + sheen, 0.0, 0.22);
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
