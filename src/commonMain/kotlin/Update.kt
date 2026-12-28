import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.*

/** Plik nowej wersji z latest.json, który dokłada do wydania build.yml. */
class Release(val build:Int,val version:String,val url:String,val sha:String)

/** Sposób, w jaki dany system instaluje nową wersję. */
interface Updater {
    /** Numer builda z GitHuba. Zero oznacza wersję zbudowaną samodzielnie, która o nic nie pyta. */
    val build:Int
    /** Nazwa pliku w latest.json. */
    val kind:String
    /** Pobiera od razu w tle, bez pytania. */
    val quiet:Boolean get()=false
    /** Pobiera i sprawdza plik. Fałsz oznacza, że się nie udało. */
    suspend fun prepare(release:Release,progress:(Float)->Unit):Boolean=true
    fun install(release:Release)
}

private const val home="https://github.com/Enlvis/FreeWave/releases/"
internal fun parseRelease(body:String,kind:String,build:Int):Release? {
    val root=Json.parseToJsonElement(body).jsonObject
    val latest=root["build"]?.jsonPrimitive?.intOrNull ?: return null
    val file=(root["files"] as? JsonObject)?.get(kind) as? JsonObject ?: return null
    val url=file["url"]?.jsonPrimitive?.contentOrNull.orEmpty()
    // Aktualizacja może pochodzić tylko z wydań tego repozytorium.
    if(latest<=build || !url.startsWith(home)) return null
    return Release(latest,root["version"]?.jsonPrimitive?.contentOrNull.orEmpty(),url,file["sha256"]?.jsonPrimitive?.contentOrNull.orEmpty())
}

internal class Updates(private val updater:Updater,private val web:Web) {
    var release by mutableStateOf<Release?>(null); private set
    /** Postęp pobierania od 0 do 1 albo nic, gdy nic się nie pobiera. */
    var progress by mutableStateOf<Float?>(null); private set
    var ready by mutableStateOf(false); private set
    var failed by mutableStateOf(false); private set
    var hidden by mutableStateOf(false)
    var busy by mutableStateOf(false); private set
    /** GitHub odpowiedział, więc brak nowej wersji jest pewny. */
    var reached by mutableStateOf(false); private set

    suspend fun check() {
        if(updater.build<=0) { reached=true; return }
        if(release!=null || busy) return
        busy=true
        try { release=parseRelease(web.text(home+"latest/download/latest.json"),updater.kind,updater.build); reached=true }
        catch(e:CancellationException) { throw e } catch(_:Exception) { reached=false }
        finally { busy=false }
        if(release!=null && updater.quiet) prepare()
    }
    private suspend fun prepare() {
        val next=release ?: return
        progress=0f; failed=false
        ready=updater.prepare(next) { progress=it }
        progress=null; failed=!ready
    }
    suspend fun go() {
        if(progress!=null) return
        if(!ready) prepare()
        if(ready) release?.let(updater::install)
    }
}
internal val LocalUpdates=staticCompositionLocalOf<Updates?> { null }

/** Szklana kapsuła z nową wersją. Znika po zamknięciu do następnego uruchomienia. */
@Composable
internal fun UpdatePill(updates:Updates,modifier:Modifier,start:()->Unit) {
    val shown=updates.release!=null && !updates.hidden
    AnimatedVisibility(shown,modifier,enter=fadeIn()+slideInVertically { -it },exit=fadeOut()+slideOutVertically { -it }) {
        Row(Modifier.widthIn(max=460.dp).fillMaxWidth().glass(CircleShape,16.dp,Tone.frost).padding(start=10.dp,end=6.dp,top=7.dp,bottom=7.dp),verticalAlignment=Alignment.CenterVertically) {
            Icon(Glyph.logo,null,Modifier.size(38.dp),tint=Tone.accent)
            Column(Modifier.weight(1f).padding(horizontal=8.dp)) {
                Text(t("Nowa wersja"),fontSize=15.sp,lineHeight=19.sp,fontWeight=FontWeight.SemiBold,maxLines=1,overflow=TextOverflow.Ellipsis)
                val part=updates.progress
                Text(when { part!=null -> t("Pobieram")+" ${(part*100).toInt()}%"; updates.failed -> t("Nie udało się. Spróbuj ponownie"); updates.ready -> t("Gotowa do instalacji"); else -> updates.release?.version.orEmpty() },fontSize=13.sp,lineHeight=16.sp,color=Color.White.copy(.75f),maxLines=1,overflow=TextOverflow.Ellipsis)
            }
            if(updates.progress==null) Box(Modifier.press(action=start).height(38.dp).clip(CircleShape).background(Tone.accent).padding(horizontal=17.dp),contentAlignment=Alignment.Center) {
                Text(t("Zaktualizuj"),fontSize=14.sp,fontWeight=FontWeight.SemiBold,color=Color.White)
            } else CircularProgressIndicator({ updates.progress ?: 0f },Modifier.padding(horizontal=8.dp).size(24.dp),color=Tone.accentSoft,strokeWidth=3.dp)
            IconTap(Glyph.close,t("Zamknij"),size=16.dp,tint=Tone.muted) { updates.hidden=true }
        }
    }
}
