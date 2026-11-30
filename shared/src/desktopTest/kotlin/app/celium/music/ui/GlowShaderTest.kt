package app.celium.music.ui

import app.celium.music.ui.components.GLOW_SHADER
import app.celium.music.ui.components.Glow
import app.celium.music.ui.components.glowShaderBrush
import org.jetbrains.skia.RuntimeEffect
import kotlin.test.Test
import kotlin.test.assertNotNull

class GlowShaderTest {
    @Test fun shaderSourceCompiles() { assertNotNull(RuntimeEffect.makeForShader(GLOW_SHADER)) }
    @Test fun brushIsAvailableOnDesktop() { assertNotNull(glowShaderBrush(400f, 800f, 1.5f, Glow.Ocean)) }
}
