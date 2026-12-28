import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.ui.layout.positionInRoot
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
    val glass=Color(0xB8211E2C)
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
    private fun make(name:String,line:String="",fill:String="",width:Float=1.9f)=
        ImageVector.Builder(name,24.dp,24.dp,24f,24f).apply {
            if(fill.isNotEmpty()) addPath(addPathNodes(fill),fill=SolidColor(Color.White))
            if(line.isNotEmpty()) addPath(addPathNodes(line),stroke=SolidColor(Color.White),strokeLineWidth=width,
                strokeLineCap=StrokeCap.Round,strokeLineJoin=StrokeJoin.Round)
        }.build()

    private const val heartPath="M12 20.2C7.2 16.6 3.4 13.4 3.4 9.2C3.4 6.4 5.5 4.4 8 4.4C9.7 4.4 11.1 5.3 12 6.8C12.9 5.3 14.3 4.4 16 4.4C18.5 4.4 20.6 6.4 20.6 9.2C20.6 13.4 16.8 16.6 12 20.2Z"
    val home=make("home",fill="M10.7 3.3a2 2 0 0 1 2.6 0l6.9 5.9a2.2 2.2 0 0 1 .8 1.7V18.5A2.5 2.5 0 0 1 18.5 21H15.4V15.8a1.6 1.6 0 0 0 -1.6 -1.6H10.2a1.6 1.6 0 0 0 -1.6 1.6V21H5.5A2.5 2.5 0 0 1 3 18.5V10.9a2.2 2.2 0 0 1 .8 -1.7Z")
    val library=make("library",line="M7 3.6H17M5 7H19",fill="M6 10H18A3 3 0 0 1 21 13V18.5A3 3 0 0 1 18 21.5H6A3 3 0 0 1 3 18.5V13A3 3 0 0 1 6 10Z")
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
    val document=make("document",line="M7 3.8H13.5L18.5 8.8V18A2.2 2.2 0 0 1 16.3 20.2H7.7A2.2 2.2 0 0 1 5.5 18V6A2.2 2.2 0 0 1 7.7 3.8M13.3 4V9H18.3M9 13H15M9 16.4H13")
    val logo=ImageVector.Builder("logo",24.dp,24.dp,1254f,1254f).apply {
        addPath(addPathNodes(LogoPath),fill=SolidColor(Tone.accent))
    }.build()
}
internal const val LogoPath="M234 822L341.7 517.7C382.7 393.1 490.1 303 628 303H947.5C1022.8 303 1085 285 1141 253L1097 354C1043.8 481.2 969.5 520 856.3 520H580C439.8 520 309.7 640 234 822Z"+
    "M151 1056L206.3 899.8C294.9 721.5 403.7 635 553.7 635H772.3C834.8 635 896.1 618 941 588L897 688C855.5 800 777.4 847 666.1 847H490C364.6 847 256.4 930 151 1056Z"

/** Warstwa z treścią ekranu, którą rozmywają pływające panele. */
internal val LocalBackdrop=staticCompositionLocalOf<GraphicsLayer?> { null }

@Composable
internal fun Modifier.glass(shape:Shape,lift:Dp=14.dp):Modifier {
    val source=LocalBackdrop.current
    val blur=rememberGraphicsLayer()
    var at by remember { mutableStateOf(Offset.Zero) }
    val rim=remember { Brush.verticalGradient(listOf(Color.White.copy(.20f),Color.White.copy(.05f))) }
    return this.shadow(lift,shape,ambientColor=Color.Black,spotColor=Color.Black)
        .onGloballyPositioned { at=it.positionInRoot() }
        .clip(shape)
        .drawBehind {
            drawRect(Tone.base)
            if(source!=null) {
                val radius=22.dp.toPx()
                blur.renderEffect=BlurEffect(radius,radius,TileMode.Clamp)
                blur.record(IntSize(size.width.toInt().coerceAtLeast(1),size.height.toInt().coerceAtLeast(1))) {
                    translate(-at.x,-at.y) { drawLayer(source) }
                }
                drawLayer(blur)
            }
            drawRect(Tone.glass)
        }
        .border(.8.dp,rim,shape)
}

/** Kliknięcie, przy którym element lekko się kurczy, zamiast błyskać szarym tłem. */
@Composable
internal fun Modifier.press(enabled:Boolean=true,label:String?=null,action:()->Unit):Modifier {
    val touch=remember { MutableInteractionSource() }
    val held by touch.collectIsPressedAsState()
    val size by animateFloatAsState(if(held) .95f else 1f)
    return this.graphicsLayer { scaleX=size; scaleY=size; alpha=if(held) .75f else 1f }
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
    Box(Modifier.size(44.dp).press(action=action).glass(CircleShape,6.dp),contentAlignment=Alignment.Center) {
        Icon(icon,label,Modifier.size(21.dp),tint=Tone.text)
    }
}
