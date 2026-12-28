import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

internal data class Verse(val seconds:Double?,val words:String)
internal fun verses(source:String):List<Verse> {
    val pattern=Regex("""\[(\d+):(\d{2}(?:\.\d+)?)\]""")
    return source.lineSequence().filter { it.isNotBlank() }.map { line ->
        val stamp=pattern.find(line)
        Verse(stamp?.let { it.groupValues[1].toDouble()*60+it.groupValues[2].toDouble() },
            line.substring(stamp?.range?.last?.plus(1) ?: 0).trim())
    }.filter { it.words.isNotBlank() }.toList()
}
private val soft=Color.White.copy(.70f)

/** Wysuwa odtwarzacz od dołu i pozwala go zamknąć przeciągnięciem w dół. */
@Composable
internal fun PlayerSheet(player:Player,nav:Nav) {
    val song=player.current
    LaunchedEffect(song==null) { if(song==null) nav.player=false }
    val y=remember { Animatable(if(nav.player) 0f else 1f) }
    val scope=rememberCoroutineScope()
    LaunchedEffect(nav.player) { y.animateTo(if(nav.player) 0f else 1f,spring(.92f,if(nav.player) 330f else 420f)) }
    val visible by remember { derivedStateOf { y.value<.999f } }
    if(song==null || (!visible && !nav.player)) return
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val height=constraints.maxHeight.toFloat()
        val drag=rememberDraggableState { delta -> scope.launch { y.snapTo((y.value+delta/height).coerceIn(0f,1f)) } }
        Box(Modifier.fillMaxSize().graphicsLayer { alpha=(1f-y.value).coerceIn(0f,1f)*.6f }.background(Color.Black))
        Box(Modifier.fillMaxSize().graphicsLayer {
            translationY=y.value*height
            val round=(y.value*6f).coerceIn(0f,1f)*38.dp.toPx()
            shape=RoundedCornerShape(topStart=round,topEnd=round); clip=round>0f
        }.pointerInput(Unit) { detectTapGestures { } }.draggable(drag,Orientation.Vertical,onDragStopped={ speed ->
            if(speed>1400f || y.value>.22f) nav.player=false else y.animateTo(0f,spring(.85f,400f))
        })) {
            NowPlaying(player,nav,song)
        }
    }
}

@Composable
private fun NowPlaying(player:Player,nav:Nav,song:Track) = BoxWithConstraints(Modifier.fillMaxSize()) {
    if(maxWidth>=840.dp && maxHeight>=560.dp && maxWidth>maxHeight) SideBySide(player,nav,song) else Stacked(player,nav,song)
}

/** Tablet w poziomie: okładka i sterowanie po lewej, tekst albo kolejka po prawej. */
@Composable
private fun SideBySide(player:Player,nav:Nav,song:Track) {
    Layers(under={
        Mood(player,song,Modifier.fillMaxSize())
        Row(Modifier.fillMaxSize().windowInsetsPadding(safeArea.only(WindowInsetsSides.Horizontal+WindowInsetsSides.Top)).padding(top=52.dp)) {
            Spacer(Modifier.weight(.46f))
            AnimatedContent(nav.view==View.Queue,Modifier.weight(.54f).fillMaxHeight(),transitionSpec={ fadeIn(tween(260)) togetherWith fadeOut(tween(160)) }) { queue ->
                Column(Modifier.fillMaxSize().padding(start=26.dp,end=44.dp)) { if(queue) Queue(player) else Lyrics(player,song) }
            }
        }
    }) {
        Box(Modifier.align(Alignment.TopCenter).windowInsetsPadding(safeArea.only(WindowInsetsSides.Top)).size(120.dp,44.dp).press { nav.player=false }.semantics { contentDescription=t("Zamknij odtwarzacz") },contentAlignment=Alignment.Center) {
            Box(Modifier.size(40.dp,5.dp).clip(CircleShape).background(Color.White.copy(.75f)))
        }
        Column(Modifier.align(Alignment.CenterStart).fillMaxWidth(.46f).fillMaxHeight().windowInsetsPadding(safeArea).padding(start=44.dp,top=48.dp,bottom=8.dp),horizontalAlignment=Alignment.CenterHorizontally) {
            Box(Modifier.weight(1f).fillMaxWidth(),contentAlignment=Alignment.Center) {
                val size by animateFloatAsState(if(player.playing) 1f else .9f,spring(.7f,260f))
                Cover(player,song,Modifier.aspectRatio(1f).graphicsLayer { scaleX=size; scaleY=size }.shadow(34.dp,RoundedCornerShape(24.dp)).clip(RoundedCornerShape(24.dp)))
            }
            Column(Modifier.widthIn(max=460.dp).padding(top=22.dp)) {
                Title(player,nav,song)
                Progress(player,Modifier.padding(top=10.dp))
                Transport(player,nav,true)
            }
        }
    }
}

@Composable
private fun Stacked(player:Player,nav:Nav,song:Track) {
    val full by animateFloatAsState(if(nav.view==View.Cover) 1f else 0f,tween(320))
    Layers(under={
        Mood(player,song,Modifier.fillMaxSize())
        if(full>0f) BoxWithConstraints(Modifier.fillMaxSize().graphicsLayer { alpha=full }) {
            // Okładka od krawędzi do krawędzi, która u dołu rozpływa się w tło.
            val tall=minOf(maxWidth*1.12f,maxHeight*.58f)
            Cover(player,song,Modifier.fillMaxWidth().height(tall).graphicsLayer { compositingStrategy=CompositingStrategy.Offscreen }.drawWithContent {
                drawContent()
                drawRect(Brush.verticalGradient(listOf(Color.Black.copy(.38f),Color.Transparent),0f,size.height*.24f))
                drawRect(Brush.verticalGradient(.55f to Color.Black,.8f to Color.Black.copy(.5f),1f to Color.Transparent),blendMode=BlendMode.DstIn)
            })
        }
        AnimatedContent(nav.view,Modifier.fillMaxSize(),transitionSpec={ fadeIn(tween(260)) togetherWith fadeOut(tween(160)) }) { view ->
            if(view!=View.Cover) Box(Modifier.fillMaxSize().windowInsetsPadding(safeArea.only(WindowInsetsSides.Horizontal+WindowInsetsSides.Top)).padding(top=34.dp),contentAlignment=Alignment.TopCenter) {
                Column(Modifier.widthIn(max=560.dp).fillMaxSize().padding(horizontal=28.dp)) { if(view==View.Lyrics) Lyrics(player,song) else Queue(player) }
            }
        }
    }) {
        Column(Modifier.align(Alignment.TopCenter).widthIn(max=560.dp).fillMaxSize().windowInsetsPadding(safeArea),horizontalAlignment=Alignment.CenterHorizontally) {
            Column(Modifier.fillMaxWidth().press(label=t("Zamknij odtwarzacz")) { nav.player=false }.semantics { contentDescription=t("Zamknij odtwarzacz") }.heightIn(min=44.dp).padding(top=12.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                Box(Modifier.size(40.dp,5.dp).clip(CircleShape).background(Color.White.copy(.75f)))
                val from=if(player.output.isNotEmpty()) t("Gra na:")+" ${player.output}" else player.source.ifEmpty { song.album }.let { if(it.isEmpty()) "" else t("Gra z:")+" $it" }
                if(from.isNotEmpty() && nav.view==View.Cover) Text(from,Modifier.padding(top=8.dp,start=40.dp,end=40.dp),fontSize=13.sp,lineHeight=17.sp,fontWeight=FontWeight.SemiBold,color=Color.White,maxLines=1,overflow=TextOverflow.Ellipsis)
            }
            AnimatedContent(nav.view,Modifier.weight(1f).fillMaxWidth(),contentAlignment=Alignment.BottomCenter,transitionSpec={ fadeIn(tween(260)) togetherWith fadeOut(tween(160)) }) { view ->
                if(view==View.Cover) Controls(player,nav,song)
                else Box(Modifier.fillMaxSize(),contentAlignment=Alignment.BottomCenter) { ControlCard(player,nav,song,view) }
            }
        }
    }
}

/** Główny widok: tytuł, bieżący wers, postęp, sterowanie i głośność. */
@Composable
private fun Controls(player:Player,nav:Nav,song:Track) {
    Column(Modifier.fillMaxSize().padding(horizontal=30.dp),verticalArrangement=Arrangement.Bottom) {
        Title(player,nav,song)
        Teaser(player,song,Modifier.padding(top=20.dp)) { nav.view=View.Lyrics }
        Progress(player,Modifier.padding(top=8.dp))
        Transport(player,nav,false)
    }
}

/** Przyciski, głośność i dolny rząd. [side] oznacza układ tabletu, w którym tekst i kolejka są obok. */
@Composable
private fun Transport(player:Player,nav:Nav,side:Boolean) {
    Column {
        Row(Modifier.fillMaxWidth().padding(top=if(side) 2.dp else 18.dp,bottom=if(side) 4.dp else 20.dp),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
            IconTap(Glyph.rewind,t("Poprzedni"),Modifier.size(84.dp),56.dp,Color.White,player::previous)
            PlayTap(player,Modifier.size(84.dp),58.dp)
            IconTap(Glyph.forward,t("Następny"),Modifier.size(84.dp),56.dp,Color.White,player::next)
        }
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Icon(Glyph.quiet,null,Modifier.size(19.dp),tint=Color.White)
            Bar(player.volume,t("Głośność"),Modifier.weight(1f).padding(horizontal=12.dp),change=player::gain)
            Icon(Glyph.loud,null,Modifier.size(21.dp),tint=Color.White)
        }
        Row(Modifier.fillMaxWidth().padding(top=10.dp,bottom=if(side) 10.dp else 22.dp),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
            IconTap(Glyph.lyrics,t("Tekst utworu"),Modifier.size(50.dp),27.dp,if(side && nav.view!=View.Queue) Tone.accentSoft else Color.White) { nav.view=View.Lyrics }
            Row(Modifier.glass(CircleShape,4.dp,Tone.frost),verticalAlignment=Alignment.CenterVertically) {
                Mode(Glyph.shuffle,if(player.shuffled) t("Wyłącz losowanie") else t("Losowo"),player.shuffled) { player.shuffle() }
                Box(Modifier.size(1.dp,26.dp).background(Color.White.copy(.22f)))
                if(player.audio.outputs!=null) {
                    Mode(Glyph.tv,if(player.output.isEmpty()) t("Odtwarzaj na telewizorze") else t("Gra na:")+" ${player.output}",player.output.isNotEmpty()) { player.audio.outputs?.let { if(it.system) it.open() else nav.casting=true } }
                    Box(Modifier.size(1.dp,26.dp).background(Color.White.copy(.22f)))
                }
                Mode(if(player.loop==Loop.One) Glyph.repeatOne else Glyph.repeat,loopLabel(player),player.loop!=Loop.Off,player::cycle)
            }
            IconTap(Glyph.queue,t("Kolejka"),Modifier.size(50.dp),27.dp,if(side && nav.view==View.Queue) Tone.accentSoft else Color.White) { nav.view=View.Queue }
        }
    }
}
internal fun loopLabel(player:Player)=when(player.loop) { Loop.Off -> t("Powtarzaj kolejkę"); Loop.All -> t("Powtarzaj utwór"); Loop.One -> t("Wyłącz powtarzanie") }

@Composable
private fun Mode(icon:ImageVector,label:String,on:Boolean,action:()->Unit) {
    Box(Modifier.size(62.dp,46.dp).semantics { selected=on }.press(action=action).background(if(on) Color.White.copy(.88f) else Color.Transparent),contentAlignment=Alignment.Center) {
        Icon(icon,label,Modifier.size(22.dp),tint=if(on) Tone.base else Color.White)
    }
}

/** Wers, który właśnie leci. Widać go tylko, gdy tekst jest już pobrany. */
@Composable
private fun Teaser(player:Player,song:Track,modifier:Modifier,open:()->Unit) {
    val source=player.lyrics[song.url].orEmpty()
    val lines=remember(source) { verses(source) }
    val line=lines.lastOrNull { it.seconds!=null && it.seconds<=player.time+.15 } ?: return
    Row(modifier.fillMaxWidth().press(label=t("Pokaż tekst"),action=open),verticalAlignment=Alignment.CenterVertically) {
        Icon(Glyph.note,null,Modifier.size(19.dp),tint=Color.White)
        AnimatedContent(line.words,Modifier.weight(1f,false).padding(start=9.dp,end=3.dp),transitionSpec={ fadeIn(tween(220)) togetherWith fadeOut(tween(140)) }) {
            Text(it,color=soft,fontSize=16.sp,lineHeight=21.sp,fontWeight=FontWeight.Medium,maxLines=1,overflow=TextOverflow.Ellipsis)
        }
        Icon(Glyph.next,null,Modifier.size(16.dp),tint=soft)
    }
}

/** Sterowanie zebrane w jednej karcie pod tekstem lub kolejką. */
@Composable
private fun ControlCard(player:Player,nav:Nav,song:Track,view:View) {
    val shape=RoundedCornerShape(32.dp)
    Column(Modifier.padding(horizontal=14.dp).padding(top=8.dp,bottom=26.dp).fillMaxWidth().glass(shape,16.dp,Tone.frost).padding(horizontal=18.dp).padding(top=18.dp,bottom=12.dp),horizontalAlignment=Alignment.CenterHorizontally) {
        Text(song.name,fontSize=17.sp,lineHeight=22.sp,fontWeight=FontWeight.Bold,color=Color.White,maxLines=1,overflow=TextOverflow.Ellipsis)
        Text(player.problem.ifEmpty { song.artist.ifEmpty { t("Nieznany artysta") } },fontSize=16.sp,lineHeight=21.sp,color=soft,maxLines=1,overflow=TextOverflow.Ellipsis)
        Progress(player,Modifier.padding(top=2.dp),true)
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
            val liked=player.liked(song)
            IconTap(if(liked) Glyph.heartFull else Glyph.heart,if(liked) t("Usuń z ulubionych") else t("Dodaj do ulubionych"),Modifier.size(48.dp),25.dp,if(liked) Tone.accentSoft else Color.White) { player.like(song) }
            IconTap(Glyph.rewind,t("Poprzedni"),Modifier.size(60.dp),40.dp,Color.White,player::previous)
            PlayTap(player,Modifier.size(60.dp),42.dp)
            IconTap(Glyph.forward,t("Następny"),Modifier.size(60.dp),40.dp,Color.White,player::next)
            Box(Modifier.size(48.dp).press { nav.view=View.Cover }.padding(4.dp).clip(RoundedCornerShape(12.dp)).background(Color.White),contentAlignment=Alignment.Center) {
                Icon(if(view==View.Lyrics) Glyph.lyrics else Glyph.queue,if(view==View.Lyrics) t("Ukryj tekst") else t("Ukryj kolejkę"),Modifier.size(24.dp),tint=Tone.base)
            }
        }
    }
}

@Composable
private fun Title(player:Player,nav:Nav,song:Track) {
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end=12.dp)) {
            Text(song.name,Modifier.semantics { heading() },fontSize=23.sp,lineHeight=28.sp,fontWeight=FontWeight.Bold,letterSpacing=(-.5).sp,color=Color.White,maxLines=1,overflow=TextOverflow.Ellipsis)
            Text(player.problem.ifEmpty { song.artist.ifEmpty { t("Nieznany artysta") } },fontSize=20.sp,lineHeight=25.sp,color=Color.White.copy(.85f),maxLines=1,overflow=TextOverflow.Ellipsis)
        }
        val liked=player.liked(song)
        val beat by animateFloatAsState(if(liked) 1f else .94f,spring(.35f,600f))
        Round(if(liked) Glyph.heartFull else Glyph.heart,if(liked) t("Usuń z ulubionych") else t("Dodaj do ulubionych"),Modifier.graphicsLayer { scaleX=beat; scaleY=beat },if(liked) Tone.accentSoft else Color.White) { player.like(song) }
        Spacer(Modifier.width(6.dp))
        Round(Glyph.more,t("Więcej opcji")) { nav.menu=Menu(song) }
    }
}

@Composable
private fun Round(icon:ImageVector,label:String,modifier:Modifier=Modifier,tint:Color=Color.White,on:Boolean=false,action:()->Unit) {
    val skin=if(on) Modifier.clip(CircleShape).background(Color.White.copy(.88f)) else Modifier.glass(CircleShape,3.dp,Tone.frost)
    Box(modifier.size(46.dp).press(action=action).padding(4.dp).then(skin),contentAlignment=Alignment.Center) {
        Icon(icon,label,Modifier.size(19.dp),tint=if(on) Tone.base else tint)
    }
}

@Composable
private fun Progress(player:Player,modifier:Modifier=Modifier,inline:Boolean=false) {
    var aim by remember(player.current) { mutableStateOf<Float?>(null) }
    val total=player.total
    val part=aim ?: if(total>0) (player.time/total).toFloat().coerceIn(0f,1f) else 0f
    val at=part*total
    val left=clock(at)
    val right=if(total>0) "-"+clock(total-at) else "0:00"
    @Composable fun time(text:String)=Text(text,color=if(inline) Color.White else soft,fontSize=13.sp,fontWeight=FontWeight.Medium,maxLines=1)
    @Composable fun bar(modifier:Modifier)=Bar(part,t("Pozycja utworu"),modifier,enabled=total>0,thickness=if(inline) 6.dp else 11.dp,change={aim=it}) { player.seek(it*total); aim=null }
    if(inline) Row(modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        time(left); bar(Modifier.weight(1f).padding(horizontal=14.dp)); time(right)
    } else Column(modifier) {
        bar(Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) { time(left); time(right) }
    }
}

/** Cienki suwak bez uchwytu, który grubieje pod palcem. */
@Composable
private fun Bar(value:Float,label:String,modifier:Modifier,enabled:Boolean=true,thickness:Dp=7.dp,change:(Float)->Unit,done:(Float)->Unit={}) {
    var held by remember { mutableStateOf(false) }
    val thick by animateDpAsState(if(held) thickness+5.dp else thickness,spring(.7f,500f))
    val now by rememberUpdatedState(value)
    val move by rememberUpdatedState(change)
    val end by rememberUpdatedState(done)
    Canvas(modifier.height(34.dp).semantics {
        contentDescription=label
        progressBarRangeInfo=ProgressBarRangeInfo(value,0f..1f)
        if(enabled) setProgress { move(it.coerceIn(0f,1f)); end(it.coerceIn(0f,1f)); true }
    }.then(if(!enabled) Modifier else Modifier.pointerInput(Unit) {
        detectTapGestures { val p=(it.x/size.width).coerceIn(0f,1f); move(p); end(p) }
    }.pointerInput(Unit) {
        var p=0f
        detectHorizontalDragGestures(onDragStart={ held=true; p=now },onDragEnd={ held=false; end(p) },onDragCancel={ held=false; end(p) }) { touch,amount ->
            touch.consume(); p=(p+amount/size.width).coerceIn(0f,1f); move(p)
        }
    })) {
        val h=thick.toPx()
        val top=(size.height-h)/2
        val track=Path().apply { addRoundRect(RoundRect(0f,top,size.width,top+h,CornerRadius(h/2))) }
        clipPath(track) {
            drawRect(Color.White.copy(.30f))
            drawRect(Color.White.copy(if(held) 1f else .94f),size=Size(size.width*value,size.height))
        }
    }
}

/** [still] wyłącza dotykanie wersów, bo na telewizorze zabierałyby zaznaczenie pilotowi. */
@Composable
internal fun Lyrics(player:Player,song:Track,still:Boolean=false) {
    val source=player.lyrics[song.url].orEmpty()
    val lines=remember(source) { verses(source) }
    if(lines.isEmpty()) {
        var state by remember(song.url) { mutableStateOf(LyricsState.Loading) }
        var attempt by remember(song.url) { mutableStateOf(0) }
        val known=player.total>0
        LaunchedEffect(song.url,attempt,known) {
            // Długość utworu odróżnia właściwą wersję od coverów i remiksów.
            if(!known) return@LaunchedEffect
            state=LyricsState.Loading
            val found=runCatchingNetwork { findLyrics(song,player.total) }
            state=when { found==null -> LyricsState.Failed; found.isEmpty() -> LyricsState.Missing; else -> { player.write(song,found); LyricsState.Loading } }
        }
        Column(Modifier.fillMaxSize().padding(bottom=230.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
            when {
                state==LyricsState.Loading && known -> CircularProgressIndicator(color=Color.White,strokeWidth=3.dp)
                state==LyricsState.Failed -> {
                    Text(t("Nie udało się pobrać tekstu"),fontWeight=FontWeight.Bold,fontSize=20.sp,color=Color.White)
                    Text(t("Sprawdź połączenie z internetem."),Modifier.padding(top=4.dp,bottom=18.dp),color=soft)
                    Pill(t("Spróbuj ponownie"),null,true) { attempt++ }
                }
                state==LyricsState.Missing -> {
                    Text(t("Brak tekstu"),fontWeight=FontWeight.Bold,fontSize=20.sp,color=Color.White)
                    Text(t("Nie ma go w bazie LRCLIB."),Modifier.padding(top=4.dp),color=soft)
                }
                else -> Text(t("Włącz utwór, aby wczytać tekst."),color=soft)
            }
        }
        return
    }
    val timed=lines.any { it.seconds!=null }
    val now=lines.indexOfLast { it.seconds?.let { t -> t<=player.time+.15 } == true }
    val state=rememberLazyListState()
    val dragged by state.interactionSource.collectIsDraggedAsState()
    var free by remember { mutableStateOf(false) }
    // Po ręcznym przewinięciu tekst wraca do bieżącego wersu dopiero po chwili.
    LaunchedEffect(dragged) { if(dragged) free=true else if(free) { delay(3500); free=false } }
    LaunchedEffect(now,free) { if(now>=0 && !free) state.animateScrollToItem(now,-(state.layoutInfo.viewportSize.height*.24f).toInt()) }
    val canBlur=LocalBlur.current
    LazyColumn(Modifier.fillMaxSize().graphicsLayer { compositingStrategy=CompositingStrategy.Offscreen }.drawWithContent {
        drawContent()
        drawRect(Brush.verticalGradient(0f to Color.Transparent,.08f to Color.Black,.72f to Color.Black,.88f to Color.Transparent),blendMode=BlendMode.DstIn)
    },state,contentPadding=PaddingValues(top=34.dp,bottom=420.dp),verticalArrangement=Arrangement.spacedBy(24.dp)) {
        itemsIndexed(lines) { i,line ->
            val shade by animateFloatAsState(when { !timed || i==now -> 1f; free -> .6f; abs(i-now)==1 -> .62f; else -> .42f },tween(350))
            // Im dalej od śpiewanego wersu, tym mocniejsze rozmycie.
            val fog by animateDpAsState(if(!canBlur || !timed || free || now<0 || i==now) 0.dp else (.8f+.7f*abs(i-now)).coerceAtMost(3.6f).dp,tween(350))
            val grow by animateFloatAsState(if(!timed || i==now) 1f else .96f,spring(.8f,300f))
            Text(line.words,Modifier.fillMaxWidth().then(if(fog>0.dp) Modifier.blur(fog,BlurredEdgeTreatment.Unbounded) else Modifier).graphicsLayer { alpha=shade; scaleX=grow; scaleY=grow; transformOrigin=TransformOrigin(0f,.5f) }
                .then(if(line.seconds!=null && !still) Modifier.press { player.seek(line.seconds) } else Modifier),
                fontSize=31.sp,lineHeight=39.sp,letterSpacing=(-.7).sp,fontWeight=FontWeight.Bold,color=Color.White)
        }
    }
}

@Composable
private fun Queue(player:Player) {
    Row(Modifier.fillMaxWidth().padding(top=10.dp,bottom=6.dp),verticalAlignment=Alignment.CenterVertically) {
        Text(t("Następne"),Modifier.weight(1f).semantics { heading() },fontWeight=FontWeight.Bold,fontSize=20.sp,color=Color.White)
        Round(Glyph.shuffle,if(player.shuffled) t("Wyłącz losowanie") else t("Losowo"),on=player.shuffled) { player.shuffle() }
        Spacer(Modifier.width(8.dp))
        Round(if(player.loop==Loop.One) Glyph.repeatOne else Glyph.repeat,loopLabel(player),on=player.loop!=Loop.Off,action=player::cycle)
    }
    val rest=player.queue.drop(player.index+1)
    LazyColumn(Modifier.fillMaxSize(),contentPadding=WindowInsets.systemBars.only(WindowInsetsSides.Bottom).asPaddingValues().let { PaddingValues(bottom=it.calculateBottomPadding()+250.dp) }) {
        if(rest.isEmpty()) item { Text(if(player.loop==Loop.Off) t("To ostatni utwór w kolejce.") else t("Dalej kolejka zagra od początku."),Modifier.padding(vertical=22.dp),color=soft) }
        itemsIndexed(rest) { i,track ->
            val at=player.index+1+i
            Row(Modifier.fillMaxWidth().press { player.jump(at) }.padding(vertical=7.dp),verticalAlignment=Alignment.CenterVertically) {
                Cover(player,track,Modifier.size(46.dp).clip(RoundedCornerShape(8.dp)))
                Column(Modifier.weight(1f).padding(horizontal=12.dp)) {
                    Text(track.name,color=Color.White,maxLines=1,overflow=TextOverflow.Ellipsis,fontSize=16.sp,lineHeight=20.sp)
                    if(track.artist.isNotEmpty()) Text(track.artist,color=soft,maxLines=1,overflow=TextOverflow.Ellipsis,fontSize=14.sp,lineHeight=18.sp)
                }
                IconTap(Glyph.close,t("Usuń z kolejki"),size=17.dp,tint=soft) { player.dequeue(at) }
            }
        }
    }
}
