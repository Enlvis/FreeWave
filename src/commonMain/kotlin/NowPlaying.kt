import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*

internal data class Verse(val seconds:Double?,val words:String)
internal fun verses(source:String):List<Verse> {
    val pattern=Regex("""\[(\d+):(\d{2}(?:\.\d+)?)\]""")
    return source.lineSequence().filter { it.isNotBlank() }.map { line ->
        val stamp=pattern.find(line)
        Verse(stamp?.let { it.groupValues[1].toDouble()*60+it.groupValues[2].toDouble() },
            line.substring(stamp?.range?.last?.plus(1) ?: 0).trim())
    }.filter { it.words.isNotBlank() }.toList()
}

@Composable
internal fun NowPlaying(song:Track,playing:Boolean,time:Double,total:Double,volume:Float,
    gain:(Float)->Unit,seek:(Double)->Unit,close:()->Unit,toggle:()->Unit,step:(Int)->Unit,
    liked:Boolean,like:()->Unit,source:String,save:(String)->Unit,queue:List<Track>,play:(Track)->Unit) {
    var page by remember { mutableStateOf(0) }
    var editing by remember(song) { mutableStateOf(false) }
    val lines=remember(source) { verses(source) }
    val current=lines.indexOfLast { it.seconds?.let { t -> t<=time } == true }
    val color=accents[seed(song)%6]
    val soft=Color.White.copy(.66f)
    val sliders=SliderDefaults.colors(thumbColor=Color.White,activeTrackColor=Color.White.copy(.84f),inactiveTrackColor=Color.White.copy(.23f))
    Surface(Modifier.fillMaxSize(),color=Color.Black,contentColor=Color.White) {
        Column(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(lerp(color,Color.Black,.28f),lerp(color,Color(0xFF353439),.62f),Color(0xFF19171B)))).safeDrawingPadding().padding(horizontal=26.dp),horizontalAlignment=Alignment.CenterHorizontally) {
            IconButton(close) { Box(Modifier.size(38.dp,5.dp).clip(CircleShape).background(Color.White.copy(.45f))) }
            if(page==0) Box(Modifier.weight(1f).fillMaxWidth(),contentAlignment=Alignment.Center) {
                Artwork(seed(song),Modifier.aspectRatio(1f).shadow(22.dp,RoundedCornerShape(12.dp)).clip(RoundedCornerShape(12.dp)))
            }
            Row(Modifier.fillMaxWidth().padding(vertical=10.dp),verticalAlignment=Alignment.CenterVertically) {
                if(page!=0) Artwork(seed(song),Modifier.padding(end=12.dp).size(52.dp).clip(RoundedCornerShape(7.dp)))
                Column(Modifier.weight(1f)) {
                    Text(song.name.substringAfter(" - "),fontSize=if(page==0) 22.sp else 17.sp,fontWeight=FontWeight.Bold,maxLines=2,overflow=TextOverflow.Ellipsis)
                    Text(song.name.substringBefore(" - ","Na urządzeniu"),color=soft,maxLines=1,overflow=TextOverflow.Ellipsis)
                }
                IconButton(like) { Icon(if(liked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,"Ulubione",tint=Color.White) }
                if(page==1) IconButton({editing=true}) { Icon(Icons.Default.Edit,"Edytuj tekst") }
            }
            if(page==1) {
                val state=rememberLazyListState()
                LaunchedEffect(current,song) { if(current>=0) state.animateScrollToItem((current-1).coerceAtLeast(0)) }
                if(lines.isEmpty()) Box(Modifier.weight(1f),contentAlignment=Alignment.Center) {
                    FilledTonalButton({editing=true}) { Text("Dodaj tekst utworu") }
                } else LazyColumn(Modifier.weight(1f).fillMaxWidth(),state=state,contentPadding=PaddingValues(vertical=18.dp),verticalArrangement=Arrangement.spacedBy(18.dp)) {
                    itemsIndexed(lines) { i,line ->
                        Text(line.words,Modifier.clickable(enabled=line.seconds!=null){line.seconds?.let(seek)},fontSize=28.sp,lineHeight=34.sp,fontWeight=FontWeight.Bold,
                            color=if(i==current || current<0) Color.White else Color.White.copy(.42f))
                    }
                }
            }
            if(page==2) LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                item { Text("Kolejka",fontWeight=FontWeight.Bold,fontSize=24.sp) }
                items(queue) { track ->
                    Text(track.name,Modifier.fillMaxWidth().clickable {play(track)}.padding(vertical=14.dp),color=if(track==song) Color.White else soft)
                }
            }
            Slider(if(total>0) (time/total).toFloat().coerceIn(0f,1f) else 0f,{ seek(it*total) },colors=sliders,modifier=Modifier.height(32.dp))
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                Text(clock(time),color=soft,fontSize=12.sp)
                Text("-"+clock((total-time).coerceAtLeast(0.0)),color=soft,fontSize=12.sp)
            }
            Row(Modifier.padding(vertical=12.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(18.dp)) {
                Controls(playing,true,toggle,step)
            }
            Row(verticalAlignment=Alignment.CenterVertically) {
                Text("−",color=soft,fontSize=22.sp)
                Slider(volume,gain,Modifier.weight(1f).padding(horizontal=8.dp),colors=sliders)
                Text("+",color=soft,fontSize=20.sp)
            }
            Row(Modifier.fillMaxWidth().padding(bottom=12.dp),horizontalArrangement=Arrangement.SpaceAround) {
                listOf("Tekst","Okładka","Kolejka").forEachIndexed { index,title ->
                    val target=listOf(1,0,2)[index]
                    TextButton({page=target},colors=ButtonDefaults.textButtonColors(containerColor=if(page==target) Color.White.copy(.14f) else Color.Transparent)) {
                        Text(title,color=Color.White)
                    }
                }
            }
        }
    }
    if(editing) {
        var draft by remember { mutableStateOf(source) }
        AlertDialog(onDismissRequest={editing=false},title={Text("Tekst utworu")},text={
            OutlinedTextField(draft,{draft=it},minLines=5,maxLines=10,placeholder={Text("Wklej tekst lub LRC ze znacznikami [00:12.50]")})
        },confirmButton={TextButton({save(draft);editing=false}) { Text("Zapisz") }},dismissButton={TextButton({editing=false}) { Text("Anuluj") }})
    }
}
