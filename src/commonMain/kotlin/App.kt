import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip

import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import kotlinx.coroutines.delay
import kotlin.math.*

data class Track(val name:String, val url:String)
interface Audio {
    fun volume(level:Float)
    fun pick(add:(List<Track>)->Unit)
    fun start(url:String)
    fun toggle()
    fun seek(seconds:Double)
    val playing:Boolean
    val ended:Boolean
    val failed:Boolean
    val time:Double
    val duration:Double
}
private val pink = Color(0xFFFF375F)
private val ink = Color(0xFF1C1C1E)
internal fun clock(s:Double) = "${s.toInt()/60}:${(s.toInt()%60).toString().padStart(2,'0')}"

@Composable
fun App(audio:Audio, youtube:((String)->Unit)?=null) = PlayerScreen(audio,youtube)

@Composable
internal fun PlayerScreen(audio:Audio, youtube:((String)->Unit)?=null, initialTab:Int=0, initialQuery:String="", library:List<Track> = emptyList(), showPlayer:Boolean=false) {
    var songs by remember { mutableStateOf(library) }
    var selected by remember { mutableStateOf(library.lastOrNull()) }
    var likes by remember { mutableStateOf(setOf<Track>()) }
    var tab by remember { mutableStateOf(initialTab) }
    var query by remember { mutableStateOf(initialQuery) }
    var expanded by remember { mutableStateOf(showPlayer) }
    var listMode by remember { mutableStateOf(false) }
    var host by remember { mutableStateOf("") }
    var likedQueue by remember { mutableStateOf(false) }
    val favorites = likedQueue
    var playing by remember { mutableStateOf(false) }
    var time by remember { mutableStateOf(0.0) }
    var total by remember { mutableStateOf(0.0) }
    var error by remember { mutableStateOf(false) }
    val queue = if(favorites) songs.filter { it in likes } else songs
    fun play(song:Track) {
        selected = song
        audio.start(song.url)
    }
    fun step(delta:Int) {
        if(queue.isEmpty()) return
        val index = queue.indexOf(selected)
        play(queue[if(index<0) 0 else (index+delta+queue.size)%queue.size])
    }
    LaunchedEffect(queue) {
        while(true) {
            delay(180)
            playing = audio.playing
            time = audio.time.takeIf { it.isFinite() } ?: 0.0
            total = audio.duration.takeIf { it.isFinite() } ?: 0.0
            error = audio.failed
            if(audio.ended && queue.indexOf(selected) in 0 until queue.lastIndex) step(1)
        }
    }

    val session = remember { SoundCloudSession() }


    val titles=listOf("Biblioteka","Ulubione","Szukaj","Konto")
    val glyphs=listOf(Icons.Default.List,Icons.Default.Favorite,Icons.Default.Search,Icons.Default.AccountCircle)
    fun addFiles() = audio.pick { songs=(songs+it).distinctBy { s -> s.url }; tab=0; listMode=false }
    fun toggle() {
        val song=selected ?: return
        if(error || audio.ended) play(song) else audio.toggle()
    }
    fun like(song:Track) { likes=if(song in likes) likes-song else likes+song }
    fun open(song:Track) { likedQueue=tab==1; play(song) }
    val gray=Color(0xFF74747B)
    var volume by remember { mutableStateOf(1f) }
    val lyrics=remember { mutableStateMapOf<String,String>() }
    MaterialTheme(colorScheme=lightColorScheme(primary=pink,onPrimary=Color.White,surface=Color.White,background=Color.White,onSurface=ink)) {
        Surface(Modifier.fillMaxSize(),color=Color.White) {
            Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
                Row(Modifier.fillMaxWidth().padding(start=20.dp,end=12.dp,top=14.dp,bottom=8.dp),verticalAlignment=Alignment.CenterVertically) {
                    if(listMode || tab==3) IconButton({tab=0;listMode=false}) { Icon(Icons.Default.KeyboardArrowLeft,"Wróć",Modifier.size(34.dp),tint=pink) }
                    Text(if(listMode) "Utwory" else titles[tab],Modifier.weight(1f),fontFamily=if(tab==2) androidx.compose.ui.text.font.FontFamily.Serif else androidx.compose.ui.text.font.FontFamily.Default,fontSize=34.sp,fontWeight=FontWeight.Bold,letterSpacing=(-1.1).sp)
                    if(tab==0 && songs.isNotEmpty()) IconButton(::addFiles) { Icon(Icons.Default.Add,"Dodaj muzykę",Modifier.size(28.dp),tint=pink) }
                    if(tab!=3) IconButton({tab=3;listMode=false}) {
                        Icon(Icons.Default.AccountCircle,"Konto",Modifier.size(36.dp),tint=gray)
                    }
                }
                val content=Modifier.weight(1f).fillMaxWidth().padding(horizontal=20.dp)
                if(tab==3) {
                    Box(content) { SoundCloudAccount(session,host,{host=it}) }
                } else {
                    val visible=when(tab) {
                        1 -> songs.filter { it in likes }
                        2 -> songs.filter { query.isNotBlank() && it.name.contains(query,true) }
                        else -> songs
                    }.reversed()
                    key(tab,listMode) {
                        LazyColumn(content,contentPadding=PaddingValues(bottom=20.dp)) {
                            if(tab==0 && !listMode) {
                                item {
                                    LibraryRow("Utwory",0,songs.size) { listMode=true }
                                    LibraryRow("Ulubione",1,likes.size) { tab=1 }
                                }
                                if(songs.isNotEmpty()) {
                                    item { Heading("Ostatnio dodane") }
                                    items(visible.chunked(2)) { pair ->
                                        Row(Modifier.padding(bottom=18.dp),horizontalArrangement=Arrangement.spacedBy(14.dp)) {
                                            pair.forEach { song ->
                                                Column(Modifier.weight(1f).clickable { open(song) }) {
                                                    Artwork(seed(song),Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(10.dp)))
                                                    Text(song.name,Modifier.padding(top=6.dp),maxLines=1,overflow=TextOverflow.Ellipsis,color=if(selected==song) pink else ink,fontSize=16.sp)
                                                }
                                            }
                                            if(pair.size==1) Spacer(Modifier.weight(1f))
                                        }
                                    }
                                }
                            } else {
                                if(tab==2) {
                                    if(query.isBlank()) {
                                        
                                        items(listOf("Pop","Elektronika","R&B","Jazz","Hip-hop","Rock","Indie","Ambient").chunked(2)) { pair ->
                                            Row(Modifier.padding(bottom=12.dp),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                                                pair.forEach { genre ->
                                                    Box(Modifier.weight(1f).aspectRatio(1.76f).clip(RoundedCornerShape(12.dp)).clickable {query=genre}) {
                                                        Artwork(60+listOf("Pop","Elektronika","R&B","Jazz","Hip-hop","Rock","Indie","Ambient").indexOf(genre),Modifier.fillMaxSize())
                                                        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent,Color.Black.copy(.65f)))))
                                                        Text(genre,color=Color.White,modifier=Modifier.align(Alignment.BottomStart).padding(11.dp),fontWeight=FontWeight.Bold,fontSize=15.sp)
                                                    }
                                                }
                                            }
                                        }
                                    } else item { Column(Modifier.padding(top=16.dp)) { Discover(query,youtube,host) { tab=3 } } }
                                    if(visible.isNotEmpty()) item { Heading("W bibliotece") }
                                }
                                items(visible,key={it.url}) { song ->
                                    Row(Modifier.fillMaxWidth().clickable {open(song)}.padding(vertical=7.dp),verticalAlignment=Alignment.CenterVertically) {
                                        Artwork(seed(song),Modifier.size(52.dp).clip(RoundedCornerShape(7.dp)))
                                        Text(song.name,Modifier.weight(1f).padding(horizontal=12.dp),maxLines=1,overflow=TextOverflow.Ellipsis,color=if(selected==song) pink else ink)
                                        IconButton({like(song)}) { Icon(if(song in likes) Icons.Default.Favorite else Icons.Default.FavoriteBorder,"Ulubione",tint=pink) }
                                    }
                                    HorizontalDivider(Modifier.padding(start=64.dp),color=Color(0xFFE5E5EA))
                                }
                            }
                            if(tab!=2 && visible.isEmpty()) item {
                                Column(Modifier.fillMaxWidth().padding(top=42.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                                    Box(Modifier.size(234.dp,150.dp),contentAlignment=Alignment.Center) {
                                        listOf(1,2,0).forEachIndexed { i,index ->
                                            val pos=listOf(-1,1,0)[i]
                                            Artwork(index,Modifier.offset(x=(pos*54).dp,y=if(pos==0) 0.dp else 7.dp).rotate(pos*14f).size(if(pos==0) 128.dp else 112.dp).shadow(14.dp,RoundedCornerShape(14.dp)).clip(RoundedCornerShape(14.dp)))
                                        }
                                    }
                                    Text(if(tab==1) "Twoje ulubione" else "Twoja muzyka",Modifier.padding(top=18.dp),fontWeight=FontWeight.Bold,fontSize=24.sp)
                                    Text(if(tab==1) "Dotknij serca przy utworze, aby go tu zapisać." else "Dodaj utwory z urządzenia lub wklej link z YouTube w zakładce Szukaj.",Modifier.widthIn(max=310.dp).padding(top=6.dp,bottom=18.dp),textAlign=TextAlign.Center,color=gray,fontSize=16.sp,lineHeight=21.sp)
                                    Button({if(tab==1) tab=0 else addFiles()},shape=RoundedCornerShape(24.dp),contentPadding=PaddingValues(horizontal=28.dp,vertical=13.dp)) {
                                        Text(if(tab==1) "Otwórz bibliotekę" else "Wybierz pliki",fontWeight=FontWeight.SemiBold,fontSize=16.sp)
                                    }
                                }
                            }
                        }
                    }
                }
                if(error) Text("Nie można odtworzyć pliku",Modifier.padding(horizontal=20.dp),color=pink)
                selected?.let { song ->
                    Row(Modifier.padding(horizontal=12.dp,vertical=5.dp).fillMaxWidth().clip(RoundedCornerShape(26.dp)).shadow(7.dp,RoundedCornerShape(26.dp)).background(Color(0xFFF6F6F8)).clickable {expanded=true}.padding(start=10.dp,end=6.dp,top=7.dp,bottom=7.dp),verticalAlignment=Alignment.CenterVertically) {
                        Artwork(seed(song),Modifier.size(43.dp).clip(RoundedCornerShape(9.dp)))
                        Text(song.name,Modifier.weight(1f).padding(horizontal=10.dp),maxLines=1,overflow=TextOverflow.Ellipsis)
                        Controls(playing,false,::toggle,::step)
                    }
                }
                Row(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=9.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    if(tab==2) {
                        IconButton({tab=0;listMode=false},Modifier.size(50.dp).shadow(6.dp,CircleShape).background(Color.White,CircleShape)) {
                            Icon(Icons.Default.Home,"Biblioteka")
                        }
                        Row(Modifier.weight(1f).height(50.dp).shadow(7.dp,CircleShape).background(Color.White).padding(horizontal=14.dp),verticalAlignment=Alignment.CenterVertically) {
                            Icon(Icons.Default.Search,null,tint=gray)
                            androidx.compose.foundation.text.BasicTextField(query,{query=it},Modifier.weight(1f).padding(start=7.dp),singleLine=true,textStyle=LocalTextStyle.current.copy(fontSize=16.sp,color=ink),decorationBox={ field ->
                                if(query.isEmpty()) Text("Muzyka lub link YouTube",color=gray,fontSize=15.sp)
                                field()
                            })
                            if(query.isNotBlank()) IconButton({query=""}) { Icon(Icons.Default.Clear,"Wyczyść") }
                        }
                    } else {
                        Row(Modifier.weight(1f).height(58.dp).shadow(6.dp,CircleShape).background(Color.White).padding(4.dp)) {
                            repeat(2) { i ->
                                val tint=if(tab==i) pink else ink
                                Column(Modifier.weight(1f).fillMaxHeight().clip(CircleShape).background(if(tab==i) Color(0xFFF2F2F5) else Color.Transparent).clickable {tab=i;listMode=false},horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
                                    Icon(glyphs[i],null,Modifier.size(23.dp),tint=tint)
                                    Text(titles[i],fontWeight=FontWeight.Medium,fontSize=11.sp,color=tint)
                                }
                            }
                        }
                        IconButton({tab=2;listMode=false},Modifier.size(56.dp).shadow(6.dp,CircleShape).background(Color.White,CircleShape)) {
                            Icon(Icons.Default.Search,"Szukaj",Modifier.size(28.dp))
                        }
                    }
                }
            }
        }
        if(expanded) selected?.let { song ->
            NowPlaying(song,playing,time,total,volume,{volume=it;audio.volume(it)},audio::seek,
                {expanded=false},::toggle,::step,song in likes,{like(song)},lyrics[song.url].orEmpty(),
                {lyrics[song.url]=it},queue,::play)
        }
    }
}

@Composable
internal fun Controls(playing:Boolean,big:Boolean,toggle:()->Unit,step:(Int)->Unit) {
    if(big) IconButton({step(-1)},Modifier.size(56.dp)) { TransportIcon(-2,Modifier.size(38.dp)) }
    IconButton(toggle,Modifier.size(if(big) 78.dp else 46.dp)) { TransportIcon(if(playing) 0 else 1,Modifier.size(if(big) 62.dp else 29.dp)) }
    IconButton({step(1)},Modifier.size(if(big) 56.dp else 46.dp)) { TransportIcon(2,Modifier.size(if(big) 38.dp else 28.dp)) }
}

@Composable
private fun Heading(label:String) {
    Text(label,Modifier.padding(top=23.dp,bottom=14.dp),fontSize=23.sp,fontWeight=FontWeight.Bold,letterSpacing=(-.5).sp)
}

@Composable
private fun LibraryRow(label:String,index:Int,count:Int?,action:()->Unit) {
    Row(Modifier.fillMaxWidth().height(55.dp).clickable(onClick=action),verticalAlignment=Alignment.CenterVertically) {
        Icon(listOf(Icons.Default.List,Icons.Default.FavoriteBorder,Icons.Default.AddCircle)[index],null,Modifier.size(26.dp),tint=pink)
        Text(label,Modifier.weight(1f).padding(start=14.dp),fontSize=20.sp)
        if(count!=null && count>0) Text(count.toString(),color=Color.Gray)
        Icon(Icons.Default.KeyboardArrowRight,null,tint=Color.Gray)
    }
    HorizontalDivider(Modifier.padding(start=40.dp),color=Color(0xFFE5E5EA))
}
