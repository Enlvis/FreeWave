import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import org.jetbrains.skia.*

private val program by lazy { RuntimeEffect.makeForShader(GlassShader) }

/** Liquid Glass na iOS i komputerze. Ten sam shader na Androidzie uruchamia MainActivity. */
fun skiaGlass(lens:Lens):RenderEffect {
    val shader=RuntimeShaderBuilder(program).apply {
        uniform("size",lens.width,lens.height)
        uniform("radius",lens.radius)
        uniform("px",lens.density)
    }
    val sigma=lens.blur*.57735f+.5f
    return ImageFilter.makeRuntimeShader(shader,"content",ImageFilter.makeBlur(sigma,sigma,FilterTileMode.CLAMP)).asComposeRenderEffect()
}

fun skiaImage(data:ByteArray):ImageBitmap=Image.makeFromEncoded(data).toComposeImageBitmap()
