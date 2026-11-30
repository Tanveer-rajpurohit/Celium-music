package app.celium.music.ui.components

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ShaderBrush

private val shader: RuntimeShader? by lazy { if (Build.VERSION.SDK_INT >= 33) RuntimeShader(GLOW_SHADER) else null }

actual fun glowShaderBrush(width: Float, height: Float, timeSec: Float, glow: Glow): Brush? {
    if (Build.VERSION.SDK_INT < 33) return null
    val s = shader ?: return null
    s.setFloatUniform("iResolution", width, height)
    s.setFloatUniform("iTime", timeSec)
    s.setFloatUniform("cLight", glow.light.red, glow.light.green, glow.light.blue, 1f)
    s.setFloatUniform("cMid", glow.mid.red, glow.mid.green, glow.mid.blue, 1f)
    s.setFloatUniform("cDeep", glow.deep.red, glow.deep.green, glow.deep.blue, 1f)
    return ShaderBrush(s)
}
