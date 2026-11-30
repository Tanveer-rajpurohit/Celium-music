package app.celium.music.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalDensity
import app.celium.music.ui.theme.LocalVisualPrefs

/**
 * Mesh-gradient shader (AGSL on Android 13+, SkSL on desktop; same source): three soft blobs in
 * the [Glow] colours drift slowly over the deep tone, with fine film grain.
 */
internal const val GLOW_SHADER = """
uniform float2 iResolution;
uniform float iTime;
uniform float4 cLight;
uniform float4 cMid;
uniform float4 cDeep;

float hash(float2 p) { return fract(sin(dot(p, float2(12.9898, 78.233))) * 43758.5453); }

half4 main(float2 fc) {
    float2 uv = fc / iResolution;
    float t = iTime * 0.12;
    float2 a = float2(iResolution.x / iResolution.y, 1.0);
    float2 p1 = float2(0.22 + 0.16 * sin(t * 1.3), 0.18 + 0.12 * cos(t * 1.1));
    float2 p2 = float2(0.82 + 0.12 * cos(t * 0.9), 0.86 + 0.10 * sin(t * 1.4));
    float2 p3 = float2(0.58 + 0.22 * sin(t * 0.7 + 1.0), 0.45 + 0.20 * cos(t * 0.8 + 2.0));
    float d1 = length((uv - p1) * a);
    float d2 = length((uv - p2) * a);
    float d3 = length((uv - p3) * a);
    float3 col = cDeep.rgb;
    col = mix(col, cMid.rgb, smoothstep(0.95, 0.0, d2));
    col = mix(col, cLight.rgb, smoothstep(0.8, 0.0, d1) * 0.95);
    col = mix(col, mix(cMid.rgb, cLight.rgb, 0.45), smoothstep(0.65, 0.0, d3) * 0.6);
    col += (hash(fc + fract(iTime)) - 0.5) * 0.035;
    return half4(half3(col), 1.0);
}
"""

/** A brush drawing [GLOW_SHADER] at this size and time, or null where runtime shaders aren't available. */
expect fun glowShaderBrush(width: Float, height: Float, timeSec: Float, glow: Glow): Brush?

/**
 * Living background for the player: the shader animated at the display rate. Falls back to the
 * static [meshGlow] below Android 13, or when Reduce motion is on.
 */
@Composable
fun AnimatedGlow(glow: Glow, modifier: Modifier = Modifier) {
    val still = LocalVisualPrefs.current.reduceMotion
    if (still || glowShaderBrush(1f, 1f, 0f, glow) == null) { Box(modifier.meshGlow(glow)); return }
    val time by produceState(0f) {
        val start = androidx.compose.runtime.withFrameNanos { it }
        while (true) androidx.compose.runtime.withFrameNanos { value = (it - start) / 1_000_000_000f }
    }
    Box(modifier.drawBehind {
        val b = glowShaderBrush(size.width, size.height, time, glow)
        if (b != null) drawRect(b)
    })
}
