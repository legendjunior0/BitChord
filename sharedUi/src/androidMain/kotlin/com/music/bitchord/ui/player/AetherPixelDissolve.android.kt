package com.music.bitchord.ui.player

import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer

/**
 * One hardware shader pass reveals the fullscreen layer as randomized coarse pixels.
 * The cells settle to the original image near the end of the transition.
 */
private object AetherPixelDissolve {
    private const val SOURCE = """
        uniform shader content;
        uniform float progress;
        uniform float cellSize;

        float hashCell(float2 p) {
            p = fract(p * float2(123.34, 456.21));
            p += dot(p, p + 45.32);
            return fract(p.x * p.y);
        }

        half4 main(float2 p) {
            float2 cell = floor(p / cellSize);
            float2 centre = (cell + 0.5) * cellSize;
            float visible = step(hashCell(cell), progress);
            half4 pixel = content.eval(centre);
            half4 detail = content.eval(p);
            half4 colour = mix(pixel, detail, smoothstep(0.66, 1.0, progress));
            colour.a *= visible;
            return colour;
        }
    """

    val shader: RuntimeShader by lazy(LazyThreadSafetyMode.NONE) { RuntimeShader(SOURCE) }
    val effect by lazy(LazyThreadSafetyMode.NONE) {
        AndroidRenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()
    }
}

internal actual fun Modifier.aetherPixelDissolve(progress: () -> Float): Modifier =
    if (Build.VERSION.SDK_INT >= 33) {
        graphicsLayer {
            AetherPixelDissolve.shader.setFloatUniform("progress", progress().coerceIn(0f, 1f))
            AetherPixelDissolve.shader.setFloatUniform("cellSize", 5f * density)
            renderEffect = AetherPixelDissolve.effect
        }
    } else {
        graphicsLayer { alpha = progress().coerceIn(0f, 1f) }
    }
