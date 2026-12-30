import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.*
import io.ktor.http.*
import kotlinx.serialization.json.*

/**
 * Oficjalny odtwarzacz YouTube w widoku przeglądarki. Aplikacja tylko nim steruje.
 * Zasady YouTube: co najmniej 200x200, zawsze widoczny podczas grania i nic go nie zasłania.
 * [view] to widok systemowy ze stroną [page], a [run] wykonuje w niej kod i oddaje wynik.
 */
class Tube(val view:@Composable (Modifier)->Unit,private val run:(String,(String)->Unit)->Unit) {
    private var want=""
    private var turn=0
    private var heard=false
    private var asks=0
    private var state=-1
    private var level=100
    private var paused=false
    var error=0; private set
    var time=0.0; private set
    var duration=0.0; private set
    val playing get()=want.isNotEmpty() && state==1
    val ended get()=want.isNotEmpty() && state==0
    val failed get()=error!=0
    val loading get()=want.isNotEmpty() && error==0 && (!heard || state==3)

    fun start(id:String) {
        require(Regex("[a-zA-Z0-9_-]{11}").matches(id))
        want=id; turn++; heard=false; asks=0; state=-1; error=0; time=0.0; duration=0.0; paused=false; send("go('$id',$turn)")
    }
    fun stop() { if(want.isEmpty()) return; want=""; turn++; state=-1; error=0; time=0.0; duration=0.0; send("go('',$turn)") }
    fun toggle() { paused=playing; send(if(paused) "p.pauseVideo()" else "p.playVideo()") }
    fun seek(seconds:Double) { if(state==0) state=3; send("p.seekTo(${seconds.coerceAtLeast(0.0)},true)") }
    fun volume(value:Float) { level=(value*100).toInt().coerceIn(0,100); send("p.setVolume($level)") }
    private fun send(code:String)=run("try{$code}catch(e){}") {}

    /** Pyta stronę o stan. Strona wczytuje się chwilę, więc polecenie jest ponawiane, aż ją zastanie. */
    fun poll() {
        if(want.isEmpty()) return
        val mine=turn
        // Strona pyta sieć o skrypt YouTube. Po 20 sekundach ciszy uznajemy, że go nie dostanie.
        if(!heard && ++asks>100) { error=-1; return }
        run("typeof look=='function'?look():''") { answer -> hear(answer,mine) }
    }
    internal fun hear(answer:String,mine:Int) {
        if(mine!=turn) return
        val row=answer.trim('"').split('|')
        if(row.size<5) return
        if(row[0]!="$turn") { send("go('$want',$turn);p.setVolume($level)"); return }
        val now=row[1].toIntOrNull() ?: return
        if(now==-2) return
        if(!heard) { heard=true; send("p.setVolume($level)") }
        // Poprzedni film mógł się skończyć, zanim zaczął się nowy.
        if(!(now==0 && time==0.0 && duration==0.0 && row[3]=="0")) state=now
        time=row[2].toDoubleOrNull() ?: 0.0
        duration=row[3].toDoubleOrNull() ?: 0.0
        error=row[4].toIntOrNull() ?: 0
    }
    companion object {
        /** Strona z odtwarzaczem. [site] przedstawia aplikację YouTube, czego wymagają jego zasady. */
        fun page(site:String)="""<!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1,user-scalable=no">
<meta name="referrer" content="strict-origin-when-cross-origin"><style>html,body,#p{margin:0;width:100%;height:100%;background:#000;border:0;overflow:hidden}</style></head><body><div id="p"></div><script>
var p=null,ready=false,id='',n=0,err=0;
function onYouTubeIframeAPIReady(){new YT.Player('p',{width:'100%',height:'100%',playerVars:{playsinline:1,rel:0,fs:0,origin:'$site'},events:{onReady:function(e){p=e.target;ready=true;if(id)p.loadVideoById(id)},onError:function(e){err=e.data}}})}
function go(v,k){id=v;n=k;err=0;if(!ready)return;if(v)p.loadVideoById(v);else p.stopVideo()}
function look(){return n+'|'+(ready?p.getPlayerState():-2)+'|'+(ready&&p.getCurrentTime?p.getCurrentTime()||0:0)+'|'+(ready&&p.getDuration?p.getDuration()||0:0)+'|'+err}
</script><script src="https://www.youtube.com/iframe_api"></script></body></html>"""
    }
}

/** Tytuły filmów mają zwykle artystę w środku i dopiski w nawiasach. Tekst piosenki da się znaleźć tylko po czystej nazwie. */
internal fun tubeNames(title:String,channel:String):Pair<String,String> {
    val clean=title.replace(Regex("""\s*[(\[][^)\]]*(official|oficjaln|lyric|audio|video|teledysk|visuali[sz]er|\bhd\b|\b4k\b)[^)\]]*[)\]]""",RegexOption.IGNORE_CASE),"").trim().ifEmpty { title.trim() }
    val who=channel.removeSuffix(" - Topic").removeSuffix("VEVO").trim()
    val parts=clean.split(Regex("\\s[-–]\\s"),2)
    return if(parts.size==2 && !channel.endsWith(" - Topic")) parts[1].trim() to parts[0].trim() else clean to who
}
internal fun tubeTrack(id:String,title:String,channel:String):Track {
    val (name,artist)=tubeNames(title,channel)
    return Track(name,Source.YouTube.prefix+id,artist,art="https://i.ytimg.com/vi/$id/hqdefault.jpg",link="https://www.youtube.com/watch?v=$id")
}
/** Publiczny opis filmu, dostępny bez klucza. */
internal fun parseTube(id:String,body:String):Track {
    val row=Json.parseToJsonElement(body).jsonObject
    fun text(key:String)=(row[key] as? JsonPrimitive)?.contentOrNull.orEmpty()
    return tubeTrack(id,text("title").ifEmpty { "YouTube" },text("author_name"))
}
internal fun tubeInfo(id:String)="https://www.youtube.com/oembed?format=json&url="+"https://www.youtube.com/watch?v=$id".encodeURLParameter()

internal val tubeSmall=200.dp
/** Miejsce filmu, gdy odtwarzacz jest otwarty. Układ odtwarzacza zostawia je puste. */
internal class Stage(val x:Dp,val y:Dp,val width:Dp,val height:Dp)
internal fun stage(width:Dp,height:Dp,top:Dp,start:Dp):Stage {
    if(width>height*1.15f) {
        val art=minOf(width*.56f,height*1.12f)
        val room=art*.92f-start
        val w=minOf(room-28.dp,820.dp).coerceAtLeast(tubeSmall)
        val h=(w*9/16).coerceAtLeast(tubeSmall)
        return Stage(start+(room-w)/2+10.dp,((height-h-60.dp)/2).coerceAtLeast(top+8.dp),w,h)
    }
    val w=minOf(width,760.dp)
    return Stage((width-w)/2,top+54.dp,w,(w*9/16).coerceAtLeast(tubeSmall))
}

/** Okno filmu: duże w otwartym odtwarzaczu, a poza nim najmniejsze dozwolone, w rogu. Rysuje się nad wszystkim, żeby nic go nie zasłoniło. */
@Composable
internal fun TubeWindow(player:Player,nav:Nav,rail:Dp) {
    val tube=player.audio.tube ?: return
    if(!player.video) return
    val edges=safeArea.asPaddingValues()
    val side=LocalLayoutDirection.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val top=edges.calculateTopPadding()
        val stage=stage(maxWidth,maxHeight,top,edges.calculateLeftPadding(side))
        val sheet=nav.menu!=null || nav.popup!=null || nav.picking || nav.casting || nav.dressing!=null
        val page=nav.rooming || nav.dozing || nav.tuning || nav.spacing
        val full=nav.player && !sheet && !page
        val corner=maxWidth-edges.calculateRightPadding(side)-tubeSmall-12.dp
        // Panele wysuwają się od dołu, więc okienko ucieka wtedy do góry.
        val low=maxHeight-edges.calculateBottomPadding()-tubeSmall-(if(rail>0.dp) 90.dp else 150.dp)
        val move=spring<Dp>(.86f,320f)
        val x by animateDpAsState(if(full) stage.x else corner,move)
        val y by animateDpAsState(if(full) stage.y else if(sheet || nav.player && !page) top+8.dp else low,move)
        val w by animateDpAsState(if(full) stage.width else tubeSmall,move)
        val h by animateDpAsState(if(full) stage.height else tubeSmall,move)
        val round=if(full && stage.x==0.dp) 0.dp else 14.dp
        tube.view(Modifier.absoluteOffset(x,y).size(w.coerceAtLeast(tubeSmall),h.coerceAtLeast(tubeSmall)).clip(RoundedCornerShape(round)))
    }
}
