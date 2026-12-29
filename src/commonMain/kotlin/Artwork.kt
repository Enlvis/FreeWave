import androidx.compose.foundation.background
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.ui.draw.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import kotlin.math.*

internal val accents=listOf(Color(0xFFFF594B),Color(0xFF6689FF),Color(0xFFEC4D91),Color(0xFF47CDC4),Color(0xFFFFA74F),Color(0xFFA988FF))
internal fun seed(text:String)=text.hashCode().mod(60)
@Composable
internal fun Artwork(index:Int,modifier:Modifier) = Spacer(modifier.drawWithCache {
    val side=max(size.width,size.height)
    val image=drawn(index,if(side<=440f) 440 else 1080)
    // Obraz jest kwadratowy, więc na innym kształcie przycina się go jak zdjęcie.
    val part=min(size.width,size.height)/side
    val w=if(size.width>=size.height) image.width else (image.width*part).toInt()
    val h=if(size.height>=size.width) image.height else (image.height*part).toInt()
    onDrawBehind { if(size.minDimension>=1f) drawImage(image,IntOffset((image.width-w)/2,(image.height-h)/2),IntSize(w,h),IntOffset.Zero,IntSize(ceil(size.width).toInt(),ceil(size.height).toInt()),filterQuality=FilterQuality.Medium) }
})

/** Gotowe grafiki. Każda to dziesiątki krzywych i gradientów, a rysowane od nowa co klatkę zacinały przewijanie. */
private val drawings=LinkedHashMap<Int,ImageBitmap>()
private fun drawn(index:Int,side:Int):ImageBitmap {
    val key=index*2+if(side>440) 1 else 0
    drawings.remove(key)?.let { drawings[key]=it; return it }
    if(drawings.size>=48) drawings.remove(drawings.keys.first())
    if(side>440) drawings.keys.filter { it%2==1 }.dropLast(3).forEach(drawings::remove)
    val image=ImageBitmap(side,side)
    CanvasDrawScope().draw(Density(1f),LayoutDirection.Ltr,Canvas(image),Size(side.toFloat(),side.toFloat())) { paintArtwork(index) }
    drawings[key]=image
    return image
}

private fun DrawScope.paintArtwork(index:Int) {
    run {
        val w=size.width
        val h=size.height
        val c=accents[index%6]
        val night=Color(0xFF100D24)
        drawRect(Brush.linearGradient(listOf(c,lerp(c,night,.76f))))
        if(index>=60) {
            when(index) {
                60,61,62 -> Unit
                63 -> {
                    drawRect(Color(0xFFCA583D))
                    repeat(9) { i ->
                        drawCircle(if(i%2==0) night else Color(0xFFFFBD59),w*(.59f-.064f*i),Offset(.8f*w,.2f*h))
                    }
                }
                64 -> {
                    drawRect(Color(0xFFB2D054))
                    repeat(16) { i ->
                        val height=h*(.12f+.65f*abs(sin(i*3.47f)))
                        drawRect(night,Offset(w*i/16,h-height),Size(w*.049f,height))
                    }
                }
                65 -> {
                    drawRect(Color(0xFF920922))
                    rotate(-32f) {
                        repeat(12) { i ->
                            drawRect(if(i%3==0) night else Color(0xFFFF5252),Offset((i*.13f-.2f)*w,-h),Size(w*.07f,3*h))
                        }
                    }
                }
                66 -> {
                    drawRect(Color(0xFF205545))
                    repeat(13) { i ->
                        rotate(i*360f/13,Offset(w*.68f,h*.48f)) {
                            drawOval(Color(0xFFFFD988),Offset(.62f*w,-.05f*h),Size(.12f*w,.54f*h))
                        }
                    }
                    drawCircle(Color(0xFFCE5122),.12f*w,Offset(.68f*w,.48f*h))
                }
                else -> {
                    drawRect(Brush.radialGradient(listOf(Color(0xFFFFD1F6),Color(0xFFB393FF),Color(0xFF394693)),Offset(.69f*w,.26f*h),w*.78f))
                    repeat(30) { i ->
                        drawCircle(Color.White.copy(.4f),w*(.14f+i*.014f),Offset(w*.8f,h*.83f),style=Stroke(.8f))
                    }
                }
            }
            if(index>=63) return
        }
        when(if(index>=60) index-60 else (index/6)%4) {
            0 -> {
                drawRect(Brush.verticalGradient(listOf(lerp(night,c,.54f),c,Color(0xFFFFDB93),night)))
                drawCircle(Color(0xFFFFF1C0),w*.22f,Offset(w*.61f,h*.43f))
                repeat(7) { i ->
                    val p=Path()
                    p.moveTo(0f,h)
                    for(j in 0..160) {
                        val x=j/160f
                        val y=.49f+.078f*i+.065f*sin(6*x+i+index)+.03f*cos(17*x+i)+.009f*sin(73*x+i)+.004f*cos(177*x)
                        p.lineTo(x*w,y*h)
                    }
                    p.lineTo(w,h); p.close()
                    drawPath(p,lerp(c,night,.28f+i*.12f))
                }
            }
            1 -> {
                drawRect(Brush.radialGradient(listOf(c,night),Offset(.3f*w,.2f*h),w))
                repeat(62) { i ->
                    rotate(i*2.7f+index*11f) {
                        drawOval(lerp(Color.White,c,i/62f).copy(alpha=.78f),Offset(.08f*w,.18f*h),Size(.84f*w,.36f*h),style=Stroke(w*.003f))
                    }
                }
            }
            3 -> {
                drawRect(Brush.linearGradient(listOf(lerp(c,night,.55f),night)))
                repeat(15) { i ->
                    val wave=Path()
                    for(j in 0..80) {
                        val x=j/80f
                        val y=.14f+.052f*i+.075f*sin(5.2f*x+i*.34f+index)*(1f-.03f*i)
                        if(j==0) wave.moveTo(0f,y*h) else wave.lineTo(x*w,y*h)
                    }
                    drawPath(wave,lerp(Color.White,c,i/15f).copy(alpha=.92f-.05f*i),style=Stroke(w*.017f,cap=StrokeCap.Round))
                }
            }
            else -> {
                drawRect(Brush.linearGradient(listOf(night,c,Color(0xFFFFB64A))))
                repeat(9) { i ->
                    val x=(.25f+.065f*i)*w
                    drawCircle(Brush.radialGradient(listOf(Color.White,c,night),Offset(x,.36f*h),w*.45f),w*.29f,Offset(x,(.42f+.18f*sin(i*.6f+index))*h))
                }
            }
        }
    }
}

internal suspend fun loadCover(player:Player,web:Web,song:Track) {
    if(song.url in player.covers) return
    val image=withContext(Dispatchers.Default) {
        try { if(song.art.isEmpty()) player.audio.cover(song.url) else player.audio.decode(web.bytes(song.art)) }
        catch(e:CancellationException) { throw e } catch(_:Exception) { null }
    }
    if(player.covers.size>=80) player.covers.keys.toList().take(20).forEach { player.covers.remove(it) }
    player.covers[song.url]=image
}

/** Okładka z pliku, a gdy jej nie ma, grafika wygenerowana z nazwy albumu lub utworu. */
@Composable
internal fun Cover(player:Player,song:Track,modifier:Modifier) {
    val web=LocalWeb.current
    LaunchedEffect(song.url) { loadCover(player,web,song) }
    val image=player.covers[song.url]
    if(image!=null) Image(image,null,modifier,contentScale=ContentScale.Crop)
    else Artwork(seed(song.album.ifEmpty { song.name }),modifier)
}

private fun shrink(source:ImageBitmap,w:Int,h:Int=w)=ImageBitmap(w,h).also {
    Canvas(it).drawImageRect(source,srcSize=IntSize(source.width,source.height),dstSize=IntSize(w,h),paint=Paint().apply { filterQuality=FilterQuality.Medium })
}
/** Miękka plama kolorów z obrazu. Kolejne powiększenia wygładzają ją bez efektów rozmycia, więc działa na każdym Androidzie. */
private fun haze(source:ImageBitmap):ImageBitmap {
    var image=shrink(shrink(shrink(source,64),18),5)
    for(size in listOf(9,18,36,72)) image=shrink(image,size)
    return image
}
/** [tone] to przygaszony kolor okładki na tło, a [pale] jasny na zaznaczone przyciski. */
internal class Haze(val image:ImageBitmap,val shade:Float,val tone:Color,val pale:Color)

private val hazes=HashMap<Any,Haze>()
@Composable
internal fun rememberHaze(player:Player,song:Track):Haze {
    val cover=player.covers[song.url]
    val index=seed(song.album.ifEmpty { song.name })
    return remember(cover,index) {
        val old=hazes[cover ?: index]
        if(old!=null) return@remember old
        val image=haze(cover ?: ImageBitmap(96,96).also {
            CanvasDrawScope().draw(Density(1f),LayoutDirection.Ltr,Canvas(it),Size(96f,96f)) { paintArtwork(index) }
        })
        // Im jaśniejsza okładka, tym mocniejsze przyciemnienie, żeby biały tekst był czytelny.
        val pixels=image.toPixelMap()
        var light=0f
        var red=0f; var green=0f; var blue=0f
        for(y in 0 until 72 step 8) for(x in 0 until 72 step 8) pixels[x,y].let { light=max(light,.3f*it.red+.59f*it.green+.11f*it.blue); red+=it.red/81f; green+=it.green/81f; blue+=it.blue/81f }
        val mean=Color(red.coerceIn(0f,1f),green.coerceIn(0f,1f),blue.coerceIn(0f,1f))
        val glow=.3f*red+.59f*green+.11f*blue
        Haze(image,(1f-.42f/light.coerceAtLeast(.01f)).coerceIn(.16f,.6f),lerp(mean,Color.Black,(1f-.27f/glow.coerceAtLeast(.01f)).coerceIn(.08f,.75f)),lerp(mean,Color.White,.78f)).also { if(hazes.size>=60) hazes.clear(); hazes[cover ?: index]=it }
    }
}

/** Kolory okładki rozlane po całym tle. */
@Composable
internal fun Mood(player:Player,song:Track,modifier:Modifier) {
    val haze=rememberHaze(player,song)
    Canvas(modifier) {
        drawImage(haze.image,dstOffset=IntOffset((-.15f*size.width).toInt(),(-.1f*size.height).toInt()),
            dstSize=IntSize((size.width*1.3f).toInt(),(size.height*1.2f).toInt()),filterQuality=FilterQuality.Low)
        drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha=haze.shade),Color.Black.copy(alpha=(haze.shade+.22f).coerceAtMost(.78f)))))
    }
}

/** Okładka, która powoli oddycha, dopóki gra muzyka. */
@Composable
internal fun LivingCover(player:Player,song:Track,modifier:Modifier) {
    val breath=remember { Animatable(0f) }
    // Na starszych Androidach obraz stoi, bo ciągły ruch kosztowałby je zbyt wiele.
    val move=player.playing && LocalBlur.current
    var out by remember { mutableStateOf(true) }
    LaunchedEffect(move) { while(move) { breath.animateTo(if(out) 1f else 0f,tween(13000,easing=FastOutSlowInEasing)); out=!out } }
    Box(modifier.clipToBounds()) {
        AnimatedContent(song,Modifier.fillMaxSize(),contentKey={ it.url },transitionSpec={ (fadeIn(tween(600))+scaleIn(tween(900),1.08f)) togetherWith fadeOut(tween(600)) }) { shown ->
            Cover(player,shown,Modifier.fillMaxSize().graphicsLayer { val b=breath.value; scaleX=1.02f+.07f*b; scaleY=1.02f+.07f*b; translationY=-size.height*.012f*b; translationX=size.width*.01f*b })
        }
    }
}

/** Okładka przy lewej krawędzi, szeroka na [wide], która rozlewa się w swój kolor na resztę ekranu. */
@Composable
internal fun Spill(player:Player,song:Track,wide:Dp,modifier:Modifier,sharp:Boolean=true) {
    val haze=rememberHaze(player,song)
    val tone by animateColorAsState(haze.tone,tween(700))
    Box(modifier.background(tone)) {
        // Rozmyta kopia sięga dalej niż ostra, więc kolory wypływają spod okładki.
        Crossfade(haze,Modifier.width(wide*1.42f).fillMaxHeight(),tween(700)) { shown ->
            Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy=CompositingStrategy.Offscreen }) {
                drawImage(shown.image,dstSize=IntSize(size.width.toInt(),size.height.toInt()),filterQuality=FilterQuality.Low)
                drawRect(Brush.horizontalGradient(.5f to Color.Black,.8f to Color.Black.copy(.35f),1f to Color.Transparent),blendMode=BlendMode.DstIn)
            }
        }
        if(sharp) LivingCover(player,song,Modifier.width(wide).fillMaxHeight().graphicsLayer { compositingStrategy=CompositingStrategy.Offscreen }.drawWithContent {
            drawContent()
            drawRect(Brush.verticalGradient(.7f to Color.Transparent,1f to Color.Black.copy(.45f)))
            drawRect(Brush.horizontalGradient(.56f to Color.Black,.78f to Color.Black.copy(.40f),.97f to Color.Transparent),blendMode=BlendMode.DstIn)
        })
        // Cień pod początkiem tekstu, potrzebny przy bardzo jasnych okładkach.
        Box(Modifier.width(wide*1.42f).fillMaxHeight().background(Brush.horizontalGradient(.45f to Color.Transparent,.7f to Color.Black.copy(.32f),1f to Color.Transparent)))
    }
}

@Composable
internal fun PlaylistCover(player:Player,list:Playlist,modifier:Modifier) {
    val own=list.cover.takeIf { it.startsWith("own:") }
    LaunchedEffect(own) {
        if(own!=null && own !in player.covers)
            player.covers[own]=withContext(Dispatchers.Default) { runCatching { player.audio.image(own.removePrefix("own:")) }.getOrNull() }
    }
    val picture=own?.let { player.covers[it] }
    val first=player.resolve(list.urls.take(1)).firstOrNull()
    when {
        picture!=null -> Image(picture,null,modifier,contentScale=ContentScale.Crop)
        list.cover.startsWith("set:") -> Preset(list.cover.removePrefix("set:").toIntOrNull() ?: 0,modifier)
        first!=null -> Cover(player,first,modifier)
        else -> Preset(0,modifier)
    }
}

internal const val PresetCount=9
private val presetShade=listOf(
    Color(0xFFFD037A) to Color(0xFF3A0636),Color(0xFF7B4DFF) to Color(0xFF150B3B),Color(0xFFFF7A3D) to Color(0xFF4A0D3F),
    Color(0xFF16C7A7) to Color(0xFF062B3A),Color(0xFFFFC23D) to Color(0xFFB02A1E),Color(0xFF2E8BFF) to Color(0xFF0A1547),
    Color(0xFFFF5FA8) to Color(0xFF5B2BE0),Color(0xFFFD037A) to Color(0xFFFD037A),Color(0xFFE9E4F5) to Color(0xFF8E84B5))

/** Gotowe okładki playlist, każda z innym motywem. */
@Composable
internal fun Preset(index:Int,modifier:Modifier) {
    val logo=remember { androidx.compose.ui.graphics.vector.PathParser().parsePathString(LogoPath).toPath() }
    Canvas(modifier) {
        val w=size.width
        val h=size.height
        val pick=index.mod(PresetCount)
        val (light,dark)=presetShade[pick]
        drawRect(Brush.linearGradient(listOf(light,dark),Offset.Zero,Offset(w,h)))
        when(pick) {
            0 -> repeat(7) { i -> // fale
                val p=Path().apply { moveTo(0f,h) }
                for(j in 0..60) { val x=j/60f; p.lineTo(x*w,(.34f+.1f*i+.07f*sin(6.3f*x+i*.7f))*h) }
                p.lineTo(w,h); p.close()
                drawPath(p,lerp(light,dark,.15f+i*.13f).copy(alpha=.75f))
            }
            1 -> repeat(9) { i -> drawCircle(Color.White.copy(alpha=.85f-.085f*i),w*(.08f+.095f*i),Offset(w*.5f,h*.5f),style=Stroke(w*.016f)) }
            2 -> { // zachód słońca z pasami
                drawCircle(Brush.verticalGradient(listOf(Color(0xFFFFE27A),Color(0xFFFF4D8D)),h*.2f,h*.8f),w*.31f,Offset(w*.5f,h*.5f))
                repeat(6) { i -> drawRect(lerp(light,dark,.62f+.05f*i),Offset(w*.15f,h*(.53f+.052f*i)),Size(w*.7f,h*(.008f+.004f*i))) }
            }
            3 -> repeat(5) { i -> // zorza
                rotate(-24f+i*7f) { drawOval(Brush.verticalGradient(listOf(Color.Transparent,Color(0xFFB6FFE4).copy(alpha=.38f),Color.Transparent)),Offset(w*(-.1f+.24f*i),-h*.2f),Size(w*.24f,h*1.4f)) }
            }
            4 -> repeat(10) { x -> repeat(10) { y -> // raster
                val far=hypot(x-7.2f,y-2.2f)/9f
                drawCircle(Color(0xFF5E0E14).copy(alpha=.9f),w*.046f*(1f-far).coerceAtLeast(.06f)*1.25f,Offset(w*(.05f+.1f*x),h*(.05f+.1f*y)))
            } }
            5 -> repeat(9) { i -> // korektor
                val tall=h*(.16f+.5f*abs(sin(i*1.27f+.6f)))
                drawRoundRect(Color.White.copy(alpha=.92f-.05f*i),Offset(w*(.115f+.088f*i),h*.5f-tall/2),Size(w*.05f,tall),CornerRadius(w*.025f))
            }
            6 -> rotate(-35f) { repeat(6) { i -> drawRect(Color.White.copy(alpha=.10f+.1f*i),Offset(-w*.4f,h*(-.02f+.19f*i)),Size(w*1.8f,h*.095f)) } }
            7 -> withTransform({ scale(w/1254f*1.02f,h/1254f*1.02f,Offset.Zero) }) { drawPath(logo,Color.White) }
            else -> { // kasety z miękkich kół
                drawCircle(Color(0xFFFD037A),w*.24f,Offset(w*.36f,h*.42f))
                drawCircle(Color(0xFF2B2350),w*.24f,Offset(w*.64f,h*.58f),blendMode=BlendMode.Multiply)
            }
        }
    }
}

/** Obraz z sieci spoza biblioteki, na przykład okładka albumu w wynikach. */
@Composable
internal fun Picture(player:Player,url:String,name:String,modifier:Modifier) = Cover(player,Track(name,url,art=url),modifier)
