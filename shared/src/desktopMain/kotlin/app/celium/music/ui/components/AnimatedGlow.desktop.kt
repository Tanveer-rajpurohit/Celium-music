package app.celium.music.ui.components

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asComposeShader
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder

private val effect: RuntimeEffect? by lazy { runCatching { RuntimeEffect.makeForShader(GLOW_SHADER) }.getOrNull() }

actual fun glowShaderBrush(width: Float, height: Float, timeSec: Float, glow: Glow): Brush? {
    val e = effect ?: return null
    val b = RuntimeShaderBuilder(e)
    b.uniform("iResolution", width, height)
    b.uniform("iTime", timeSec)
    b.uniform("cLight", glow.light.red, glow.light.green, glow.light.blue, 1f)
    b.uniform("cMid", glow.mid.red, glow.mid.green, glow.mid.blue, 1f)
    b.uniform("cDeep", glow.deep.red, glow.deep.green, glow.deep.blue, 1f)
    return ShaderBrush(b.makeShader().asComposeShader())
}
