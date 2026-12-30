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
import androidx.compose.ui.graphics.vector.PathParser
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
/** Ikonka na siatce 100x100. [edge] to grubość obrysu, który zaokrągla rogi, a [ink] to linie na jej wierzchu. */
private class PresetArt(shape:String,val edge:Float,val main:Color,val light:Color,val deep:Color,ink:String="") {
    val shape=PathParser().parsePathString(shape).toPath()
    val ink=PathParser().parsePathString(ink).toPath()
}
private val presetArts by lazy { listOf(
    PresetArt("M36 31L74 22V63H66V39.5L44 44.7V71H36ZM21 71a11.5 9.5 0 1 1 23 0a11.5 9.5 0 1 1 -23 0M51 63a11.5 9.5 0 1 1 23 0a11.5 9.5 0 1 1 -23 0",4f,Color(0xFFFF2E93),Color(0xFFFF9AC8),Color(0xFF7A1BD6)),
    PresetArt("M53 19A32 32 0 1 0 81 62A27 27 0 0 1 53 19ZM74 20C75.6 28 78 30.4 86 32C78 33.6 75.6 36 74 44C72.4 36 70 33.6 62 32C70 30.4 72.4 28 74 20Z",3f,Color(0xFF7B5CFF),Color(0xFFC9B8FF),Color(0xFF1E5BFF)),
    PresetArt("M53 15C56 30 76 38 76 60C76 76 64 85 50 85C36 85 24 76 24 60C24 49 30 41 37 35C38 42 40 45 44 46C42 34 45 23 53 15ZM52 53C49 60 40 62 40 70C40 76 44.5 79 50 79C56 79 60.5 75.5 60.5 69.5C60.5 62.5 54 60 52 53Z",3f,Color(0xFFFF6A2B),Color(0xFFFFD08A),Color(0xFFF0146E)),
    PresetArt("M19 50a31 31 0 1 1 62 0a31 31 0 1 1 -62 0M55 50a5 5 0 1 0 -10 0a5 5 0 1 0 10 0",2f,Color(0xFF12C9A6),Color(0xFFA6FFE6),Color(0xFF1277D6),"M29 50A21 21 0 0 1 50 29M71 50A21 21 0 0 1 50 71M36.5 50A13.5 13.5 0 0 1 50 36.5M63.5 50A13.5 13.5 0 0 1 50 63.5"),
    PresetArt("M50.0 21.0L59.7 38.7L79.5 42.4L65.7 57.1L68.2 77.1L50.0 68.5L31.8 77.1L34.3 57.1L20.5 42.4L40.3 38.7Z",8f,Color(0xFFFFB52E),Color(0xFFFFE9A3),Color(0xFFF0443A)),
    PresetArt("M59 15L27 54H46L40 85L73 44H54Z",6f,Color(0xFF2E8BFF),Color(0xFFB5DBFF),Color(0xFF6B35F0)),
    PresetArt("M50 82C30 68 19 56 19 41C19 29 28 21 38 21C43.5 21 47.5 23.5 50 28C52.5 23.5 56.5 21 62 21C72 21 81 29 81 41C81 56 70 68 50 82Z",3f,Color(0xFFFF5FA8),Color(0xFFFFC2DE),Color(0xFF7A35F0)),
    PresetArt("M22.8 61.1L29.9 41C32.6 32.8 39.7 26.8 48.8 26.8H69.9C74.9 26.8 79 25.6 82.7 23.5L79.8 30.2C76.3 38.6 71.4 41.2 63.9 41.2H45.6C36.4 41.2 27.8 49.1 22.8 61.1ZM17.3 76.5L21 66.2C26.8 54.5 34 48.7 43.9 48.7H58.3C62.5 48.7 66.5 47.6 69.5 45.6L66.6 52.2C63.8 59.6 58.7 62.7 51.3 62.7H39.7C31.4 62.7 24.3 68.2 17.3 76.5Z",2f,Color(0xFFFD037A),Color(0xFFFFB3D6),Color(0xFF8A0A78)),
    PresetArt("M21 58V49A29 29 0 0 1 79 49V58H69V49A19 19 0 0 0 31 49V58ZM24 52H30A6 6 0 0 1 36 58V75A6 6 0 0 1 30 81H24A8 8 0 0 1 16 73V60A8 8 0 0 1 24 52ZM70 52H76A8 8 0 0 1 84 60V73A8 8 0 0 1 76 81H70A6 6 0 0 1 64 75V58A6 6 0 0 1 70 52Z",2f,Color(0xFF5A5470),Color(0xFFDCD6EE),Color(0xFFFD037A))
) }

/** Gotowe okładki playlist: biała ikonka na żywym kolorze. */
@Composable
internal fun Preset(index:Int,modifier:Modifier) {
    val art=presetArts[index.mod(PresetCount)]
    Canvas(modifier.clipToBounds()) {
        val all=Size(100f,100f)
        fun glow(color:Color,x:Float,y:Float,r:Float,a:Float)=drawRect(Brush.radialGradient(0f to color.copy(alpha=a),.5f to color.copy(alpha=a*.45f),1f to color.copy(alpha=0f),center=Offset(x,y),radius=r),Offset.Zero,all)
        scale(size.width/100f,size.height/100f,Offset.Zero) {
            drawRect(Brush.linearGradient(listOf(art.main,art.deep),Offset.Zero,Offset(100f,100f)),Offset.Zero,all)
            glow(art.light,12f,4f,68f,.9f)
            glow(Color(0xFF0B0912),0f,112f,72f,.7f)
            rotate(-9f,Offset(50f,50f)) {
                drawPath(art.shape,Color.White)
                drawPath(art.shape,Color.White,style=Stroke(art.edge,cap=StrokeCap.Round,join=StrokeJoin.Round))
                drawPath(art.ink,lerp(art.main,art.deep,.35f),style=Stroke(3f,cap=StrokeCap.Round))
            }
        }
    }
}

/** Obraz z sieci spoza biblioteki, na przykład okładka albumu w wynikach. */
@Composable
internal fun Picture(player:Player,url:String,name:String,modifier:Modifier) = Cover(player,Track(name,url,art=url),modifier)
