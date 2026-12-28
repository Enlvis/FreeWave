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

internal data class Verse(val seconds:Double?,val words:String)
internal fun verses(source:String):List<Verse> {
    val pattern=Regex("""\[(\d+):(\d{2}(?:\.\d+)?)\]""")
    return source.lineSequence().filter { it.isNotBlank() }.map { line ->
        val stamp=pattern.find(line)
        Verse(stamp?.let { it.groupValues[1].toDouble()*60+it.groupValues[2].toDouble() },
            line.substring(stamp?.range?.last?.plus(1) ?: 0).trim())
    }.filter { it.words.isNotBlank() }.toList()
}
private val soft=Color.White.copy(.64f)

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
            Mood(player,song,Modifier.fillMaxSize())
            NowPlaying(player,nav,song)
        }
    }
}

@Composable
private fun NowPlaying(player:Player,nav:Nav,song:Track) {
    Box(Modifier.fillMaxSize().safeDrawingPadding(),contentAlignment=Alignment.TopCenter) {
    Column(Modifier.widthIn(max=560.dp).fillMaxSize().padding(horizontal=28.dp),horizontalAlignment=Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().height(36.dp).press(label="Zamknij odtwarzacz") { nav.player=false }.semantics { contentDescription="Zamknij odtwarzacz" },contentAlignment=Alignment.Center) {
            Box(Modifier.size(38.dp,5.dp).clip(CircleShape).background(Color.White.copy(.42f)))
        }
        AnimatedContent(nav.view,Modifier.weight(1f).fillMaxWidth(),transitionSpec={ fadeIn(tween(240)) togetherWith fadeOut(tween(160)) }) { view ->
            when(view) {
                View.Cover -> Column(Modifier.fillMaxSize()) {
                    val scale by animateFloatAsState(if(player.playing) 1f else .82f,spring(.62f,260f))
                    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(),contentAlignment=Alignment.Center) {
                        val shape=RoundedCornerShape(16.dp)
                        Cover(player,song,Modifier.size(minOf(maxWidth,maxHeight-16.dp).coerceAtLeast(60.dp)).graphicsLayer { scaleX=scale; scaleY=scale; shadowElevation=30.dp.toPx(); this.shape=shape; clip=true })
                    }
                    Title(player,nav,song,Modifier.padding(top=10.dp,bottom=14.dp),false)
                }
                View.Lyrics -> Column(Modifier.fillMaxSize()) { Title(player,nav,song,Modifier.padding(vertical=8.dp),true); Lyrics(player,song) }
                View.Queue -> Column(Modifier.fillMaxSize()) { Title(player,nav,song,Modifier.padding(vertical=8.dp),true); Queue(player) }
            }
        }
        Progress(player)
        Row(Modifier.fillMaxWidth().padding(top=14.dp,bottom=12.dp),horizontalArrangement=Arrangement.SpaceEvenly,verticalAlignment=Alignment.CenterVertically) {
            IconTap(Glyph.rewind,"Poprzedni",Modifier.size(64.dp),40.dp,Color.White,player::previous)
            IconTap(if(player.playing) Glyph.pause else Glyph.play,if(player.playing) "Pauza" else "Odtwórz",Modifier.size(76.dp),52.dp,Color.White,player::toggle)
            IconTap(Glyph.forward,"Następny",Modifier.size(64.dp),40.dp,Color.White,player::next)
        }
        Row(Modifier.fillMaxWidth().padding(top=2.dp),verticalAlignment=Alignment.CenterVertically) {
            Icon(Glyph.quiet,null,Modifier.size(17.dp),tint=soft)
            Bar(player.volume,"Głośność",Modifier.weight(1f).padding(horizontal=10.dp),live=true,change=player::gain)
            Icon(Glyph.loud,null,Modifier.size(19.dp),tint=soft)
        }
        Row(Modifier.fillMaxWidth().padding(top=8.dp,bottom=10.dp),horizontalArrangement=Arrangement.SpaceEvenly) {
            Switch(Glyph.lyrics,"Tekst utworu",nav.view==View.Lyrics) { nav.view=if(nav.view==View.Lyrics) View.Cover else View.Lyrics }
            Switch(Glyph.queue,"Kolejka",nav.view==View.Queue) { nav.view=if(nav.view==View.Queue) View.Cover else View.Queue }
        }
    }
    }
}

@Composable
private fun Switch(icon:ImageVector,label:String,on:Boolean,action:()->Unit) {
    Box(Modifier.size(50.dp).semantics { selected=on }.press(action=action).clip(CircleShape).background(if(on) Color.White.copy(.9f) else Color.Transparent),contentAlignment=Alignment.Center) {
        Icon(icon,label,Modifier.size(24.dp),tint=if(on) Tone.base else Color.White.copy(.8f))
    }
}

@Composable
private fun Title(player:Player,nav:Nav,song:Track,modifier:Modifier,small:Boolean) {
    Row(modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        if(small) Cover(player,song,Modifier.padding(end=13.dp).size(60.dp).clip(RoundedCornerShape(10.dp)))
        Column(Modifier.weight(1f)) {
            Text(song.name,fontSize=if(small) 17.sp else 22.sp,lineHeight=if(small) 21.sp else 27.sp,fontWeight=FontWeight.Bold,letterSpacing=(-.4).sp,color=Color.White,maxLines=1,overflow=TextOverflow.Ellipsis)
            Text(if(player.failed) "Nie można odtworzyć pliku" else song.artist.ifEmpty { "Nieznany artysta" },fontSize=if(small) 15.sp else 19.sp,lineHeight=if(small) 19.sp else 24.sp,color=if(player.failed) Tone.accentSoft else soft,maxLines=1,overflow=TextOverflow.Ellipsis)
        }
        val liked=player.liked(song)
        val beat by animateFloatAsState(if(liked) 1f else .94f,spring(.35f,600f))
        Round(if(liked) Glyph.heartFull else Glyph.heart,if(liked) "Usuń z ulubionych" else "Dodaj do ulubionych",Modifier.graphicsLayer { scaleX=beat; scaleY=beat },if(liked) Tone.accentSoft else Color.White) { player.like(song) }
        Spacer(Modifier.width(10.dp))
        Round(Glyph.more,"Więcej opcji") { nav.menu=Menu(song) }
    }
}

@Composable
private fun Round(icon:ImageVector,label:String,modifier:Modifier=Modifier,tint:Color=Color.White,on:Boolean=false,action:()->Unit) {
    Box(modifier.size(44.dp).press(action=action).padding(4.dp).clip(CircleShape).background(Color.White.copy(if(on) .88f else .15f)),contentAlignment=Alignment.Center) {
        Icon(icon,label,Modifier.size(19.dp),tint=if(on) Tone.base else tint)
    }
}

@Composable
private fun Progress(player:Player) {
    var aim by remember(player.current) { mutableStateOf<Float?>(null) }
    val total=player.total
    val part=aim ?: if(total>0) (player.time/total).toFloat().coerceIn(0f,1f) else 0f
    val at=part*total
    Bar(part,"Pozycja utworu",Modifier.fillMaxWidth(),enabled=total>0,change={aim=it}) { player.seek(it*total); aim=null }
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
        Text(clock(at),color=soft,fontSize=12.sp,fontWeight=FontWeight.Medium)
        Text(if(total>0) "-"+clock(total-at) else "0:00",color=soft,fontSize=12.sp,fontWeight=FontWeight.Medium)
    }
}

/** Cienki suwak bez uchwytu, który grubieje pod palcem. */
@Composable
private fun Bar(value:Float,label:String,modifier:Modifier,enabled:Boolean=true,live:Boolean=false,change:(Float)->Unit,done:(Float)->Unit={}) {
    var held by remember { mutableStateOf(false) }
    val thick by animateDpAsState(if(held) 13.dp else 7.dp,spring(.7f,500f))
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
            drawRect(Color.White.copy(.24f))
            drawRect(Color.White.copy(if(held) 1f else .82f),size=Size(size.width*value,size.height))
        }
    }
}

@Composable
private fun Lyrics(player:Player,song:Track) {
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
        Column(Modifier.fillMaxSize(),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
            when {
                state==LyricsState.Loading && known -> CircularProgressIndicator(color=Color.White,strokeWidth=3.dp)
                state==LyricsState.Failed -> {
                    Text("Nie udało się pobrać tekstu",fontWeight=FontWeight.Bold,fontSize=20.sp,color=Color.White)
                    Text("Sprawdź połączenie z internetem.",Modifier.padding(top=4.dp,bottom=18.dp),color=soft)
                    Pill("Spróbuj ponownie",null,true) { attempt++ }
                }
                state==LyricsState.Missing -> {
                    Text("Brak tekstu",fontWeight=FontWeight.Bold,fontSize=20.sp,color=Color.White)
                    Text("Nie ma go w bazie LRCLIB.",Modifier.padding(top=4.dp),color=soft)
                }
                else -> Text("Włącz utwór, aby wczytać tekst.",color=soft)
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
    LaunchedEffect(now,free) { if(now>=0 && !free) state.animateScrollToItem((now-1).coerceAtLeast(0)) }
    LazyColumn(Modifier.fillMaxSize().graphicsLayer { compositingStrategy=CompositingStrategy.Offscreen }.drawWithContent {
        drawContent()
        drawRect(Brush.verticalGradient(0f to Color.Transparent,.06f to Color.Black,.86f to Color.Black,1f to Color.Transparent),blendMode=BlendMode.DstIn)
    },state,contentPadding=PaddingValues(top=22.dp,bottom=120.dp),verticalArrangement=Arrangement.spacedBy(20.dp)) {
        itemsIndexed(lines) { i,line ->
            val shade by animateFloatAsState(when { !timed || i==now -> 1f; free -> .6f; else -> .34f },tween(350))
            val grow by animateFloatAsState(if(!timed || i==now) 1f else .96f,spring(.8f,300f))
            Text(line.words,Modifier.fillMaxWidth().graphicsLayer { alpha=shade; scaleX=grow; scaleY=grow; transformOrigin=TransformOrigin(0f,.5f) }
                .then(if(line.seconds!=null) Modifier.press { player.seek(line.seconds) } else Modifier),
                fontSize=29.sp,lineHeight=36.sp,letterSpacing=(-.7).sp,fontWeight=FontWeight.Bold,color=Color.White)
        }
    }
}

@Composable
private fun Queue(player:Player) {
    Row(Modifier.fillMaxWidth().padding(top=10.dp,bottom=6.dp),verticalAlignment=Alignment.CenterVertically) {
        Text("Następne",Modifier.weight(1f).semantics { heading() },fontWeight=FontWeight.Bold,fontSize=20.sp,color=Color.White)
        Round(Glyph.shuffle,if(player.shuffled) "Wyłącz losowanie" else "Losowo",on=player.shuffled) { player.shuffle() }
        Spacer(Modifier.width(8.dp))
        Round(if(player.loop==Loop.One) Glyph.repeatOne else Glyph.repeat,when(player.loop) { Loop.Off -> "Powtarzaj kolejkę"; Loop.All -> "Powtarzaj utwór"; Loop.One -> "Wyłącz powtarzanie" },on=player.loop!=Loop.Off,action=player::cycle)
    }
    val rest=player.queue.drop(player.index+1)
    LazyColumn(Modifier.fillMaxSize()) {
        if(rest.isEmpty()) item { Text(if(player.loop==Loop.Off) "To ostatni utwór w kolejce." else "Dalej kolejka zagra od początku.",Modifier.padding(vertical=22.dp),color=soft) }
        itemsIndexed(rest) { i,track ->
            val at=player.index+1+i
            Row(Modifier.fillMaxWidth().press { player.jump(at) }.padding(vertical=7.dp),verticalAlignment=Alignment.CenterVertically) {
                Cover(player,track,Modifier.size(46.dp).clip(RoundedCornerShape(8.dp)))
                Column(Modifier.weight(1f).padding(horizontal=12.dp)) {
                    Text(track.name,color=Color.White,maxLines=1,overflow=TextOverflow.Ellipsis,fontSize=16.sp,lineHeight=20.sp)
                    if(track.artist.isNotEmpty()) Text(track.artist,color=soft,maxLines=1,overflow=TextOverflow.Ellipsis,fontSize=14.sp,lineHeight=18.sp)
                }
                IconTap(Glyph.close,"Usuń z kolejki",size=17.dp,tint=soft) { player.dequeue(at) }
            }
        }
    }
}
