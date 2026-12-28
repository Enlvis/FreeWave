package freewave.app

import GlassShader
import Lens
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import androidx.compose.ui.graphics.asComposeRenderEffect

/** Liquid Glass na Androidzie 13 i nowszym. */
@android.annotation.TargetApi(33)
class LiquidGlass {
    private val shader=RuntimeShader(GlassShader)
    fun effect(lens:Lens):androidx.compose.ui.graphics.RenderEffect {
        shader.setFloatUniform("size",lens.width,lens.height)
        shader.setFloatUniform("radius",lens.radius)
        shader.setFloatUniform("px",lens.density)
        return RenderEffect.createChainEffect(
            RenderEffect.createRuntimeShaderEffect(shader,"content"),
            RenderEffect.createBlurEffect(lens.blur,lens.blur,Shader.TileMode.CLAMP)).asComposeRenderEffect()
    }
}
