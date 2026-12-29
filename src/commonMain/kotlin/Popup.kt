import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import kotlinx.coroutines.launch

/** Okno z płynnego szkła na środku ekranu. Leży w warstwie nad treścią, bo szkło załamuje to, co ma pod sobą. */
@Composable
internal fun BoxScope.GlassPopup(open:Boolean,close:()->Unit,rail:Dp,wide:Dp=430.dp,tall:Dp=0.dp,content:@Composable ColumnScope.()->Unit) {
    val show by animateFloatAsState(if(open) 1f else 0f,if(open) spring(.74f,420f) else tween(170))
    if(!open && show<.01f) return
    val seen={ show.coerceIn(0f,1f) }
    Box(Modifier.fillMaxSize().graphicsLayer { alpha=seen() }.background(Color.Black.copy(.46f)).pointerInput(Unit) { detectTapGestures { close() } })
    Box(Modifier.fillMaxSize().padding(start=rail).windowInsetsPadding(safeArea).padding(14.dp),contentAlignment=Alignment.Center) {
        val shape=RoundedCornerShape(34.dp)
        // Nad odtwarzaczem nie ma warstwy do załamania, więc tło musi być prawie pełne.
        val tint=if(LocalBackdrop.current==null) Color(0xF01B1526) else Color(0x8A100D18)
        Column(Modifier.widthIn(max=wide).fillMaxWidth().then(if(tall>0.dp) Modifier.heightIn(max=tall).fillMaxHeight() else Modifier)
            .graphicsLayer { alpha=seen(); val s=.86f+.14f*show; scaleX=s; scaleY=s }.glass(shape,30.dp,tint).pointerInput(Unit) { detectTapGestures { } }.padding(20.dp),content=content)
    }
}

/** Nagłówek okna: tytuł, zamknięcie i ikona, jeśli okno dotyczy konkretnego serwisu. */
@Composable
internal fun PopupTitle(icon:ImageVector?,color:Color,title:String,close:()->Unit) {
    Row(Modifier.fillMaxWidth().padding(bottom=14.dp),verticalAlignment=Alignment.CenterVertically) {
        if(icon!=null) Box(Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(color),contentAlignment=Alignment.Center) { Icon(icon,null,Modifier.size(24.dp),tint=Color.White) }
        Text(title,Modifier.weight(1f).padding(start=if(icon!=null) 14.dp else 4.dp,end=14.dp).semantics { heading() },fontSize=22.sp,lineHeight=27.sp,letterSpacing=(-.5).sp,fontWeight=FontWeight.Bold,maxLines=1,overflow=TextOverflow.Ellipsis)
        Box(Modifier.size(44.dp).press(action=close).padding(5.dp).clip(CircleShape).background(Color.White.copy(.14f)),contentAlignment=Alignment.Center) { Icon(Glyph.close,t("Zamknij"),Modifier.size(16.dp),tint=Color.White) }
    }
}
/** Przycisk na całą szerokość okna. */
@Composable
internal fun PopupButton(label:String,strong:Boolean,modifier:Modifier=Modifier,on:Boolean=true,action:()->Unit) {
    val fill by animateColorAsState(if(!on) Color.White.copy(.08f) else if(strong) Tone.accent else Color.White.copy(.15f))
    Box(modifier.height(48.dp).then(if(on) Modifier.press(action=action) else Modifier).clip(CircleShape).background(fill).padding(horizontal=20.dp),contentAlignment=Alignment.Center) {
        Text(label,fontSize=16.sp,fontWeight=FontWeight.SemiBold,color=Color.White.copy(if(on) 1f else .5f),maxLines=1,overflow=TextOverflow.Ellipsis)
    }
}

class FileItem(val name:String,val path:String,val folder:Boolean,val info:String="")
class FilePlace(val name:String,val path:String)
/** Pliki urządzenia dla własnego okna wyboru. iPhone go nie ma, bo Apple pozwala tylko na okno systemowe. */
interface Files {
    val places:List<FilePlace>
    /** Zawartość folderu albo nic, gdy aplikacja nie ma do niego dostępu. */
    suspend fun open(path:String):List<FileItem>?
    fun above(path:String):FilePlace?
    /** Czyta wybrane pliki, a foldery z całą zawartością. */
    suspend fun read(paths:List<String>):List<Track>
    fun ask(done:(Boolean)->Unit)=done(true)
    /** Cała muzyka, którą zna urządzenie, bez pytania o zgodę. */
    suspend fun all():List<Track> = emptyList()
    /** Utwór ze ścieżki w playliście, która leży w folderze [folder]. */
    suspend fun find(folder:String,path:String):Track?=null
}
internal fun addMusic(player:Player,nav:Nav) { if(player.audio.files!=null) nav.picking=true else player.audio.pick(player::add) }

/** Wybór muzyki w wyglądzie aplikacji. */
@Composable
internal fun BoxScope.FilePicker(player:Player,nav:Nav,rail:Dp) {
    val files=player.audio.files ?: return
    val close={ nav.picking=false }
    GlassPopup(nav.picking,close,rail,640.dp,680.dp) {
        val scope=rememberCoroutineScope()
        var path by remember { mutableStateOf(files.places.first().path) }
        var items by remember { mutableStateOf<List<FileItem>?>(null) }
        var closed by remember { mutableStateOf(false) }
        var attempt by remember { mutableStateOf(0) }
        var chosen by remember { mutableStateOf(emptySet<String>()) }
        var reading by remember { mutableStateOf(false) }
        LaunchedEffect(path,attempt) {
            items=null; closed=false
            val found=files.open(path)
            closed=found==null
            items=found.orEmpty()
        }
        LaunchedEffect(closed) { if(closed) files.ask { if(it) attempt++ } }
        PopupTitle(null,Tone.accent,t("Dodaj muzykę"),close)
        if(files.places.size>1) {
            val row=rememberLazyListState()
            LazyRow(Modifier.fillMaxWidth().grab(row),row,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                items(files.places) { place ->
                    val on=path==place.path
                    Box(Modifier.height(36.dp).semantics { selected=on }.press { path=place.path }.clip(CircleShape).background(if(on) Tone.accent else Color.White.copy(.13f)).padding(horizontal=15.dp),contentAlignment=Alignment.Center) { Text(place.name,fontSize=14.sp,fontWeight=FontWeight.SemiBold,color=Color.White,maxLines=1) }
                }
            }
        }
        val above=files.above(path)
        val list=items.orEmpty()
        Row(Modifier.fillMaxWidth().padding(top=8.dp).heightIn(min=44.dp),verticalAlignment=Alignment.CenterVertically) {
            if(above!=null) IconTap(Glyph.back,t("Folder wyżej"),size=22.dp,tint=Color.White) { path=above.path }
            Text(files.places.firstOrNull { it.path==path }?.name ?: path.trimEnd('/','\\').substringAfterLast('/').substringAfterLast('\\').ifEmpty { path },Modifier.weight(1f).padding(horizontal=6.dp),fontSize=16.sp,fontWeight=FontWeight.SemiBold,maxLines=1,overflow=TextOverflow.Ellipsis)
            val songs=list.filter { !it.folder }.map { it.path }
            if(songs.isNotEmpty()) {
                val all=chosen.containsAll(songs)
                Box(Modifier.heightIn(min=44.dp).press { chosen=if(all) chosen-songs.toSet() else chosen+songs }.padding(horizontal=8.dp),contentAlignment=Alignment.Center) { Text(if(all) t("Odznacz") else t("Zaznacz wszystko"),fontSize=14.sp,fontWeight=FontWeight.SemiBold,color=Tone.accentSoft) }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.Black.copy(.22f)),contentAlignment=Alignment.Center) {
            when {
                items==null || reading -> CircularProgressIndicator(color=Color.White,strokeWidth=3.dp)
                closed -> Text(t("Aplikacja nie ma dostępu do muzyki. Zezwól na niego w ustawieniach telefonu albo użyj okna systemowego."),Modifier.padding(30.dp),color=Color.White.copy(.75f),textAlign=TextAlign.Center,lineHeight=21.sp)
                list.isEmpty() -> Text(t("Nie ma tu muzyki"),color=Color.White.copy(.65f))
                else -> LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(vertical=6.dp)) { items(list,key={ it.path }) { item ->
                    val on=item.path in chosen
                    fun flip() { chosen=if(on) chosen-item.path else chosen+item.path }
                    Row(Modifier.fillMaxWidth().clickable(role=if(item.folder) Role.Button else Role.Checkbox) { if(item.folder) path=item.path else flip() }.semantics { selected=on }.heightIn(min=56.dp).padding(start=14.dp,end=6.dp),verticalAlignment=Alignment.CenterVertically) {
                        Icon(if(item.folder) Glyph.folder else Glyph.note,null,Modifier.size(24.dp),tint=if(item.folder) Color(0xFFFFC46B) else Tone.accentSoft)
                        Column(Modifier.weight(1f).padding(horizontal=13.dp,vertical=7.dp)) {
                            Text(item.name,fontSize=15.sp,lineHeight=19.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
                            if(item.info.isNotEmpty()) Text(item.info,fontSize=13.sp,lineHeight=17.sp,color=Color.White.copy(.6f),maxLines=1,overflow=TextOverflow.Ellipsis)
                        }
                        Box(Modifier.size(44.dp).press(label=t("Zaznacz")) { flip() },contentAlignment=Alignment.Center) {
                            Box(Modifier.size(24.dp).clip(CircleShape).background(if(on) Tone.accent else Color.Transparent).border(1.6.dp,if(on) Tone.accent else Color.White.copy(.45f),CircleShape),contentAlignment=Alignment.Center) { if(on) Icon(Glyph.check,null,Modifier.size(15.dp),tint=Color.White) }
                        }
                    }
                } }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top=14.dp),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            PopupButton(t("Z systemu"),false,Modifier.weight(1f)) { close(); player.audio.pick(player::add) }
            PopupButton(if(chosen.isEmpty()) t("Wybierz pliki") else t("Dodaj")+" (${chosen.size})",true,Modifier.weight(1f),chosen.isNotEmpty() && !reading) {
                reading=true
                scope.launch { val songs=files.read(chosen.toList()); reading=false; chosen=emptySet(); player.add(songs); close() }
            }
        }
    }
}
