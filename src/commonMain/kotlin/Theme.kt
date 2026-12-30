import kotlinx.coroutines.launch
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.animation.core.*
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.*

/** Kolory FreeWave. Baza pochodzi z logo: magenta na prawie czarnym tle. */
internal object Tone {
    val accent=Color(0xFFFD037A)
    val accentSoft=Color(0xFFFF4D9E)
    val base=Color(0xFF0D0C13)
    val raised=Color(0xFF1A1822)
    val sheet=Color(0xFF211F2B)
    val line=Color(0x1FFFFFFF)
    val text=Color(0xFFF6F4FA)
    val muted=Color(0xFFA5A1B2)
    val glass=Color(0x52100E1A)
    /** Jaśniejsze szkło na kolorowe tła. */
    val clear=Color(0x1F000000)
    /** Mleczne szkło w odtwarzaczu. */
    val frost=Color(0x14FFFFFF)
    val glassFlat=Color(0xF0211E2C)
}

@Composable
internal fun FreeWaveTheme(content:@Composable ()->Unit) {
    val scheme=darkColorScheme(
        primary=Tone.accent,onPrimary=Color.White,background=Tone.base,onBackground=Tone.text,
        surface=Tone.base,onSurface=Tone.text,onSurfaceVariant=Tone.muted,outline=Tone.line)
    MaterialTheme(colorScheme=scheme) {
        CompositionLocalProvider(LocalContentColor provides Tone.text,
            LocalTextStyle provides TextStyle(color=Tone.text,fontSize=16.sp,letterSpacing=(-.1).sp),content=content)
    }
}

/** Ikony rysowane na siatce 24x24. */
internal object Glyph {
    internal fun make(name:String,line:String="",fill:String="",width:Float=1.9f)=
        ImageVector.Builder(name,24.dp,24.dp,24f,24f).apply {
            if(fill.isNotEmpty()) addPath(addPathNodes(fill),fill=SolidColor(Color.White))
            if(line.isNotEmpty()) addPath(addPathNodes(line),stroke=SolidColor(Color.White),strokeLineWidth=width,
                strokeLineCap=StrokeCap.Round,strokeLineJoin=StrokeJoin.Round)
        }.build()

    private const val heartPath="M12 20.2C7.2 16.6 3.4 13.4 3.4 9.2C3.4 6.4 5.5 4.4 8 4.4C9.7 4.4 11.1 5.3 12 6.8C12.9 5.3 14.3 4.4 16 4.4C18.5 4.4 20.6 6.4 20.6 9.2C20.6 13.4 16.8 16.6 12 20.2Z"
    val home=make("home",fill="M10.7 3.3a2 2 0 0 1 2.6 0l6.9 5.9a2.2 2.2 0 0 1 .8 1.7V18.5A2.5 2.5 0 0 1 18.5 21H15.4V15.8a1.6 1.6 0 0 0 -1.6 -1.6H10.2a1.6 1.6 0 0 0 -1.6 1.6V21H5.5A2.5 2.5 0 0 1 3 18.5V10.9a2.2 2.2 0 0 1 .8 -1.7Z")
    val library=make("library",line="M7 3.6H17M5 7H19",fill="M6 10H18A3 3 0 0 1 21 13V18.5A3 3 0 0 1 18 21.5H6A3 3 0 0 1 3 18.5V13A3 3 0 0 1 6 10Z")
    val browse=make("browse",fill="M5.6 3.5H8.6A2.1 2.1 0 0 1 10.7 5.6V8.6A2.1 2.1 0 0 1 8.6 10.7H5.6A2.1 2.1 0 0 1 3.5 8.6V5.6A2.1 2.1 0 0 1 5.6 3.5M15.4 3.5H18.4A2.1 2.1 0 0 1 20.5 5.6V8.6A2.1 2.1 0 0 1 18.4 10.7H15.4A2.1 2.1 0 0 1 13.3 8.6V5.6A2.1 2.1 0 0 1 15.4 3.5M5.6 13.3H8.6A2.1 2.1 0 0 1 10.7 15.4V18.4A2.1 2.1 0 0 1 8.6 20.5H5.6A2.1 2.1 0 0 1 3.5 18.4V15.4A2.1 2.1 0 0 1 5.6 13.3M15.4 13.3H18.4A2.1 2.1 0 0 1 20.5 15.4V18.4A2.1 2.1 0 0 1 18.4 20.5H15.4A2.1 2.1 0 0 1 13.3 18.4V15.4A2.1 2.1 0 0 1 15.4 13.3")
    val search=make("search",line="M10.8 4a6.8 6.8 0 1 0 0 13.6a6.8 6.8 0 1 0 0 -13.6M15.8 15.8L20.4 20.4",width=2.2f)
    val heart=make("heart",line=heartPath)
    val heartFull=make("heartFull",line=heartPath,fill=heartPath)
    val plus=make("plus",line="M12 5V19M5 12H19",width=2.2f)
    val user=make("user",line="M12 4.2a3.9 3.9 0 1 0 0 7.8a3.9 3.9 0 1 0 0 -7.8M4.8 20.2C5.3 16.9 8.2 15 12 15C15.8 15 18.7 16.9 19.2 20.2")
    val back=make("back",line="M14.8 5L7.8 12L14.8 19",width=2.4f)
    val next=make("chevron",line="M9.5 6L15.5 12L9.5 18",width=2.2f)
    val down=make("down",line="M5 9L12 16L19 9",width=2.4f)
    val close=make("close",line="M6.5 6.5L17.5 17.5M17.5 6.5L6.5 17.5",width=2.2f)
    val check=make("check",line="M5 12.5L10 17.5L19 7",width=2.2f)
    val more=make("more",fill="M5.5 10.3a1.7 1.7 0 1 0 0 3.4a1.7 1.7 0 1 0 0 -3.4M12 10.3a1.7 1.7 0 1 0 0 3.4a1.7 1.7 0 1 0 0 -3.4M18.5 10.3a1.7 1.7 0 1 0 0 3.4a1.7 1.7 0 1 0 0 -3.4")
    val play=make("play",line="M7.5 5.2V18.8L19 12Z",fill="M7.5 5.2V18.8L19 12Z",width=2.2f)
    val pause=make("pause",line="M8 5.5V18.5M16 5.5V18.5",width=4.4f)
    val forward=make("forward",line="M3.6 6.8V17.2L11 12ZM12.8 6.8V17.2L20.4 12Z",fill="M3.6 6.8V17.2L11 12ZM12.8 6.8V17.2L20.4 12Z")
    val rewind=make("rewind",line="M20.4 6.8V17.2L13 12ZM11.2 6.8V17.2L3.6 12Z",fill="M20.4 6.8V17.2L13 12ZM11.2 6.8V17.2L3.6 12Z")
    val shuffle=make("shuffle",line="M3 7H6.2C8.2 7 9.4 8 10.6 9.7L13.4 14.3C14.6 16 15.8 17 17.8 17H21M3 17H6.2C7.6 17 8.7 16.5 9.6 15.5M14.4 8.5C15.3 7.5 16.4 7 17.8 7H21M18.6 4.4L21.2 7L18.6 9.6M18.6 14.4L21.2 17L18.6 19.6")
    val repeat=make("repeat",line="M4 11V10A3.5 3.5 0 0 1 7.5 6.5H20M17.2 3.6L20.1 6.5L17.2 9.4M20 13V14A3.5 3.5 0 0 1 16.5 17.5H4M6.8 14.6L3.9 17.5L6.8 20.4")
    val repeatOne=make("repeatOne",line="M4 11V10A3.5 3.5 0 0 1 7.5 6.5H20M17.2 3.6L20.1 6.5L17.2 9.4M20 13V14A3.5 3.5 0 0 1 16.5 17.5H4M6.8 14.6L3.9 17.5L6.8 20.4M11 10.8L12.4 9.8V14.2")
    val lyrics=make("lyrics",line="M6.5 4.5H17.5A3.2 3.2 0 0 1 20.7 7.7V13.3A3.2 3.2 0 0 1 17.5 16.5H12L7.8 20V16.5H6.5A3.2 3.2 0 0 1 3.3 13.3V7.7A3.2 3.2 0 0 1 6.5 4.5M8 9H16M8 12.2H13")
    val endless=make("endless",line="M12 12C10.2 9.4 8.8 8 6.8 8C4.6 8 3 9.8 3 12C3 14.2 4.6 16 6.8 16C8.8 16 10.2 14.6 12 12C13.8 9.4 15.2 8 17.2 8C19.4 8 21 9.8 21 12C21 14.2 19.4 16 17.2 16C15.2 16 13.8 14.6 12 12")
    val folder=make("folder",fill="M5.5 4.5H9.2C9.9 4.5 10.5 4.8 11 5.3L12.2 6.5H18.5A3 3 0 0 1 21.5 9.5V16.5A3 3 0 0 1 18.5 19.5H5.5A3 3 0 0 1 2.5 16.5V7.5A3 3 0 0 1 5.5 4.5Z")
    val people=make("people",line="M9 11.2a3.6 3.6 0 1 0 0 -7.2a3.6 3.6 0 1 0 0 7.2M2.6 19.6C2.6 16.3 5.4 14.2 9 14.2C12.6 14.2 15.4 16.3 15.4 19.6M15.6 4.4A3.5 3.5 0 0 1 15.6 10.9M17.6 14.6C19.9 15.2 21.4 17 21.4 19.6")
    val copy=make("copy",line="M10.5 8.5H18A2 2 0 0 1 20 10.5V18.5A2 2 0 0 1 18 20.5H10.5A2 2 0 0 1 8.5 18.5V10.5A2 2 0 0 1 10.5 8.5M15.5 5.2A2 2 0 0 0 13.6 3.8H6A2 2 0 0 0 4 5.8V13.6A2 2 0 0 0 5.4 15.5")
    val fire=make("fire",fill="M12.4 2.5C13 6 17.8 8.2 17.8 13.8C17.8 18 15.2 21.5 12 21.5C8.6 21.5 6.2 18.6 6.2 14.8C6.2 12.4 7.3 10.6 8.7 9.2C8.9 10.8 9.6 11.7 10.6 12C10.2 8.4 10.8 5 12.4 2.5Z")
    val star=make("star",fill="M12 2.8L14.8 8.7L21.3 9.6L16.6 14.1L17.7 20.5L12 17.4L6.3 20.5L7.4 14.1L2.7 9.6L9.2 8.7Z")
    val bolt=make("bolt",fill="M13.5 2.5L4.5 13.5H11L10 21.5L19.5 10H13Z")
    val queue=make("queue",line="M9 6H20.5M9 12H20.5M9 18H20.5M4.3 6H4.4M4.3 12H4.4M4.3 18H4.4",width=2.1f)
    val quiet=make("quiet",line="M5 9.8H8L12.5 6V18L8 14.2H5Z",fill="M5 9.8H8L12.5 6V18L8 14.2H5Z")
    val loud=make("loud",line="M3 9.8H6L10.5 6V18L6 14.2H3ZM14 9.2C15.5 10.8 15.5 13.2 14 14.8M16.8 6.6C19.8 9.6 19.8 14.4 16.8 17.4",fill="M3 9.8H6L10.5 6V18L6 14.2H3Z")
    val note=make("note",line="M9 17.5V6L19 4V15.5M6.5 15a2.5 2.5 0 1 0 0 5a2.5 2.5 0 1 0 0 -5M16.5 13a2.5 2.5 0 1 0 0 5a2.5 2.5 0 1 0 0 -5")
    val album=make("album",line="M12 3.5a8.5 8.5 0 1 0 0 17a8.5 8.5 0 1 0 0 -17M12 9.8a2.2 2.2 0 1 0 0 4.4a2.2 2.2 0 1 0 0 -4.4")
    val artist=make("artist",line="M15.2 3.8a4.6 4.6 0 1 0 0 9.2a4.6 4.6 0 1 0 0 -9.2M11 9.6L4 17.6A1.7 1.7 0 0 0 6.4 20L14.4 13")
    val playlist=make("playlist",line="M3.8 6H15M3.8 11H12M3.8 16H9.5M16 18V8.5L20.5 7.2M13.8 16a2.1 2.1 0 1 0 0 4.2a2.1 2.1 0 1 0 0 -4.2")
    val playNext=make("playNext",line="M4 16.5H20M4 20.3H14M10.5 4.2V11.8L16.5 8Z",fill="M10.5 4.2V11.8L16.5 8Z")
    val trash=make("trash",line="M4.5 7H19.5M9.5 7V4.5H14.5V7M6.5 7L7.4 19.5H16.6L17.5 7M10.4 10.8V15.8M13.6 10.8V15.8")
    val link=make("link",line="M14 4.5H19.5V10M19.2 4.8L11 13M10 6H7A2.5 2.5 0 0 0 4.5 8.5V17A2.5 2.5 0 0 0 7 19.5H15.5A2.5 2.5 0 0 0 18 17V14")
    val image=make("image",line="M6.5 4H17.5A2.5 2.5 0 0 1 20 6.5V17.5A2.5 2.5 0 0 1 17.5 20H6.5A2.5 2.5 0 0 1 4 17.5V6.5A2.5 2.5 0 0 1 6.5 4M4.3 16.6L8.8 12L16.5 19.8M13.4 16.6L16 14L19.8 17.6M15.3 8.4H15.4")
    val tv=make("tv",line="M5.5 5H18.5A2.2 2.2 0 0 1 20.7 7.2V14.8A2.2 2.2 0 0 1 18.5 17H5.5A2.2 2.2 0 0 1 3.3 14.8V7.2A2.2 2.2 0 0 1 5.5 5M8.5 20.2H15.5")
    val phone=make("phone",line="M9 3.2H15A2.2 2.2 0 0 1 17.2 5.4V18.6A2.2 2.2 0 0 1 15 20.8H9A2.2 2.2 0 0 1 6.8 18.6V5.4A2.2 2.2 0 0 1 9 3.2M11 17.8H13")
    val gear=make("gear",line="M10.13 5.25L10.39 2.64L13.61 2.64L13.87 5.25L15.45 5.91L17.48 4.24L19.76 6.52L18.09 8.55L18.75 10.13L21.36 10.39L21.36 13.61L18.75 13.87L18.09 15.45L19.76 17.48L17.48 19.76L15.45 18.09L13.87 18.75L13.61 21.36L10.39 21.36L10.13 18.75L8.55 18.09L6.52 19.76L4.24 17.48L5.91 15.45L5.25 13.87L2.64 13.61L2.64 10.39L5.25 10.13L5.91 8.55L4.24 6.52L6.52 4.24L8.55 5.91ZM12 8.9a3.1 3.1 0 1 0 0 6.2a3.1 3.1 0 1 0 0 -6.2")
    val globe=make("globe",line="M12 3.2a8.8 8.8 0 1 0 0 17.6a8.8 8.8 0 1 0 0 -17.6M3.4 12H20.6M12 3.2C14.6 5.8 15.8 8.8 15.8 12C15.8 15.2 14.6 18.2 12 20.8C9.4 18.2 8.2 15.2 8.2 12C8.2 8.8 9.4 5.8 12 3.2")
    val refresh=make("refresh",line="M20 12a8 8 0 1 1 -2.6 -5.9M20.2 3.4V7.4H16.2")
    val document=make("document",line="M7 3.8H13.5L18.5 8.8V18A2.2 2.2 0 0 1 16.3 20.2H7.7A2.2 2.2 0 0 1 5.5 18V6A2.2 2.2 0 0 1 7.7 3.8M13.3 4V9H18.3M9 13H15M9 16.4H13")
    val moon=make("moon",fill="M10.2 3.2A9 9 0 1 0 20.8 14.4A7.4 7.4 0 0 1 10.2 3.2Z")
    val sliders=make("sliders",line="M6 4V10M6 15.4V20M12 4V6.2M12 11.6V20M18 4V12M18 17.4V20M6 10a2.7 2.7 0 1 0 0 5.4a2.7 2.7 0 1 0 0 -5.4M12 6.2a2.7 2.7 0 1 0 0 5.4a2.7 2.7 0 1 0 0 -5.4M18 12a2.7 2.7 0 1 0 0 5.4a2.7 2.7 0 1 0 0 -5.4")
    val space=make("space",line="M12 9.4a2.6 2.6 0 1 0 0 5.2a2.6 2.6 0 1 0 0 -5.2M7.4 7.4A6.5 6.5 0 0 0 7.4 16.6M16.6 7.4A6.5 6.5 0 0 1 16.6 16.6M4.4 4.4A10.7 10.7 0 0 0 4.4 19.6M19.6 4.4A10.7 10.7 0 0 1 19.6 19.6")
    val box=make("box",line="M4.8 8.6V17.4A2.4 2.4 0 0 0 7.2 19.8H16.8A2.4 2.4 0 0 0 19.2 17.4V8.6M4.2 4.2H19.8A.8 .8 0 0 1 20.6 5V7.8A.8 .8 0 0 1 19.8 8.6H4.2A.8 .8 0 0 1 3.4 7.8V5A.8 .8 0 0 1 4.2 4.2M9.8 12.4H14.2")
    val bring=make("bring",line="M12 4V14.4M7.8 10.4L12 14.6L16.2 10.4M4.5 16V17.6A2.4 2.4 0 0 0 6.9 20H17.1A2.4 2.4 0 0 0 19.5 17.6V16")
    val logo=ImageVector.Builder("logo",24.dp,24.dp,1254f,1254f).apply {
        addPath(addPathNodes(LogoPath),fill=SolidColor(Tone.accent))
    }.build()
}
internal const val LogoPath="M234 822L341.7 517.7C382.7 393.1 490.1 303 628 303H947.5C1022.8 303 1085 285 1141 253L1097 354C1043.8 481.2 969.5 520 856.3 520H580C439.8 520 309.7 640 234 822Z"+
    "M151 1056L206.3 899.8C294.9 721.5 403.7 635 553.7 635H772.3C834.8 635 896.1 618 941 588L897 688C855.5 800 777.4 847 666.1 847H490C364.6 847 256.4 930 151 1056Z"

/** Android przed wersją 12 nie umie rozmywać, więc panele są tam prawie nieprzezroczyste. */
internal val LocalBlur=staticCompositionLocalOf { true }

/** Wymiary szkła w pikselach. */
class Lens(val width:Float,val height:Float,val radius:Float,val density:Float,val blur:Float)
/** Tworzy efekt z [GlassShader]. Brak efektu oznacza zwykłe rozmycie. */
internal val LocalGlass=staticCompositionLocalOf<((Lens)->RenderEffect)?> { null }

/**
 * Liquid Glass: brzeg działa jak wypukła soczewka. Zagina obraz spod spodu, lekko rozszczepia
 * kolory i łapie odblask. Ten sam kod rozumie AGSL (Android 13+) i SkSL (iOS, komputer).
 */
const val GlassShader="""
uniform shader content;
uniform float2 size;
uniform float radius;
uniform float px;

float edge(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + r;
    return min(max(q.x, q.y), 0.0) + length(max(q, float2(0.0))) - r;
}
half4 main(float2 at) {
    float2 mid = size * 0.5;
    float2 p = at - mid;
    float small = min(mid.x, mid.y);
    float r = min(radius, small);
    float depth = max(-edge(p, mid, r), 0.0);
    float2 q = abs(p) - mid + r;
    float2 n = (q.x > 0.0 && q.y > 0.0) ? normalize(q) : (q.x > q.y ? float2(1.0, 0.0) : float2(0.0, 1.0));
    n = n * float2(p.x < 0.0 ? -1.0 : 1.0, p.y < 0.0 ? -1.0 : 1.0);

    // Brzeg ma przekrój wypukłego squircle, a promień światła ugina się w nim według prawa Snella (n = 1.5).
    float band = min(r, clamp(small * 0.62, 9.0 * px, 30.0 * px));
    float t = clamp(depth / band, 0.0, 1.0);
    float u = 1.0 - t;
    float u4 = u * u * u * u;
    float high = pow(max(1.0 - u4, 0.0), 0.25);
    float slope = u * u * u / pow(max(1.0 - u4, 0.002), 0.75);
    float sinA = slope / sqrt(1.0 + slope * slope);
    float cosA = 1.0 / sqrt(1.0 + slope * slope);
    float sinB = sinA / 1.5;
    float cosB = sqrt(1.0 - sinB * sinB);
    float bend = (sinA * cosB - cosA * sinB) / (cosA * cosB + sinA * sinB) * (high + 1.0) * band * 0.95;
    float2 shift = n * bend;
    half3 c = half3(content.eval(at - shift * 0.90).r, content.eval(at - shift).g, content.eval(at - shift * 1.10).b);

    // Kolory spod szkła są żywsze, a jasne miejsca przygaszone, żeby biały napis był zawsze czytelny.
    float grey = dot(float3(c), float3(0.299, 0.587, 0.114));
    c = half3(clamp(mix(float3(grey), float3(c), 1.45), 0.0, 1.0) * mix(1.05, 0.66, smoothstep(0.22, 0.95, grey)));

    // Światło pada z lewej góry, a z przeciwnego rogu wraca odbite.
    float facing = dot(n, float2(-0.55, -0.835));
    float line = smoothstep(0.0, 0.6 * px, depth) * (1.0 - smoothstep(0.7 * px, 1.9 * px, depth));
    float shine = pow(max(facing, 0.0), 1.6) * 0.72 + pow(max(-facing, 0.0), 2.4) * 0.46 + 0.10;
    float glow = u * u * u * (max(facing, 0.0) * 0.16 + max(-facing, 0.0) * 0.07);
    float3 light = float3(line * shine + glow) * mix(float3(1.0), float3(c) + 0.45, 0.35);
    return half4(half3(clamp(float3(c) + light, 0.0, 1.0)), 1.0);
}
"""

/** Warstwa z treścią, którą widać przez szkło, razem z jej położeniem. */
internal class Backdrop(val layer:GraphicsLayer) { var place by mutableStateOf<LayoutCoordinates?>(null) }
internal val LocalBackdrop=staticCompositionLocalOf<Backdrop?> { null }

/**
 * Układa [over] nad [under] i pozwala szkłu z [over] załamywać to, co jest w [under].
 * Szkło nie może leżeć w warstwie, którą pokazuje, bo rysowałoby samo siebie bez końca.
 */
@Composable
internal fun Layers(modifier:Modifier=Modifier,under:@Composable BoxScope.()->Unit,over:@Composable BoxScope.()->Unit) {
    val layer=rememberGraphicsLayer()
    val backdrop=remember(layer) { Backdrop(layer) }
    Box(modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().onPlaced { backdrop.place=it }.drawWithContent {
            layer.record { this@drawWithContent.drawContent() }
            drawLayer(layer)
        }) { CompositionLocalProvider(LocalBackdrop provides null) { under() } }
        CompositionLocalProvider(LocalBackdrop provides backdrop) { over() }
    }
}

@Composable
internal fun Modifier.glass(shape:Shape,lift:Dp=14.dp,tint:Color=Tone.glass,base:Color=Tone.base,soft:Dp=Dp.Unspecified,extra:(DrawScope.()->Unit)?=null):Modifier {
    val under=LocalBackdrop.current
    val source=if(LocalBlur.current) under else null
    // Bez warstwy pod spodem wystarczy sam odcień, a bez rozmycia tło musi być prawie pełne.
    val plain=if(under==null) tint else Tone.glassFlat
    val lens=LocalGlass.current
    val pane=rememberGraphicsLayer()
    var self by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val rim=remember { Brush.verticalGradient(listOf(Color.White.copy(.22f),Color.White.copy(.06f))) }
    // Szkło rozświetla się pod palcem.
    val warm=remember { Animatable(0f) }
    var spot by remember { mutableStateOf(Offset.Zero) }
    val scope=rememberCoroutineScope()
    return this.shadow(lift,shape,ambientColor=Color.Black,spotColor=Color.Black)
        .onGloballyPositioned { self=it }
        .clip(shape)
        .pointerInput(Unit) {
            awaitEachGesture {
                spot=awaitFirstDown(false,PointerEventPass.Initial).position
                scope.launch { warm.animateTo(1f,tween(140)) }
                do { val event=awaitPointerEvent(PointerEventPass.Initial); event.changes.firstOrNull()?.let { spot=it.position } } while(event.changes.any { it.pressed })
                scope.launch { warm.animateTo(0f,tween(420)) }
            }
        }
        .drawWithCache {
            val radius=(shape.createOutline(size,layoutDirection,this) as? Outline.Rounded)?.roundRect?.topLeftCornerRadius?.x ?: 0f
            // Małe szkło jest prawie przejrzyste, a duże mleczne, bo leży na nim więcej tekstu.
            val side=size.minDimension.toDp()
            val blur=(if(soft!=Dp.Unspecified) soft else if(lens==null) 20.dp else if(side<=50.dp) 2.5.dp else if(side<=80.dp) 5.dp else (5f+(side.value-80f)*.045f).coerceAtMost(15f).dp).toPx()
            val effect=if(source==null || size.minDimension<1f) null else lens?.invoke(Lens(size.width,size.height,radius,density,blur)) ?: BlurEffect(blur,blur,TileMode.Clamp)
            onDrawBehind {
                val here=self
                val there=source?.place
                if(source==null || effect==null || here?.isAttached!=true || there?.isAttached!=true) drawRect(plain)
                else {
                    val at=there.localPositionOf(here,Offset.Zero)
                    pane.renderEffect=effect
                    pane.record(IntSize(size.width.toInt(),size.height.toInt())) {
                        drawRect(base)
                        translate(-at.x,-at.y) { drawLayer(source.layer) }
                    }
                    drawLayer(pane)
                    drawRect(tint)
                    extra?.invoke(this)
                    if(warm.value>0f) (size.minDimension.coerceIn(60.dp.toPx(),130.dp.toPx())*1.3f).let { reach ->
                        drawRect(Brush.radialGradient(listOf(Color.White.copy(.26f*warm.value),Color.Transparent),spot,reach),blendMode=BlendMode.Plus)
                    }
                }
            }
        }
        .then(if(lens==null || source==null) Modifier.border(.8.dp,rim,shape) else Modifier)
}

/** Kliknięcie, przy którym element lekko się kurczy, zamiast błyskać szarym tłem. */
@Composable
internal fun Modifier.press(enabled:Boolean=true,label:String?=null,action:()->Unit):Modifier {
    val touch=remember { MutableInteractionSource() }
    val held by touch.collectIsPressedAsState()
    val over by touch.collectIsHoveredAsState()
    val size by animateFloatAsState(if(held) .95f else 1f)
    val light by animateFloatAsState(if(held) .75f else if(over && enabled) .86f else 1f)
    return this.graphicsLayer { scaleX=size; scaleY=size; alpha=light }.then(if(enabled) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier)
        .clickable(touch,null,enabled,label,Role.Button,onClick=action)
}

@Composable
internal fun IconTap(icon:ImageVector,label:String,modifier:Modifier=Modifier,size:Dp=24.dp,tint:Color=Tone.text,action:()->Unit) {
    Box(modifier.sizeIn(minWidth=44.dp,minHeight=44.dp).press(action=action),contentAlignment=Alignment.Center) {
        Icon(icon,label,Modifier.size(size),tint=tint)
    }
}

@Composable
internal fun GlassTap(icon:ImageVector,label:String,action:()->Unit) {
    Box(Modifier.size(44.dp).press(action=action).glass(CircleShape,6.dp,Tone.clear),contentAlignment=Alignment.Center) {
        Icon(icon,label,Modifier.size(21.dp),tint=Tone.text)
    }
}
