import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlin.io.encoding.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*

/** Plik wskazany przez użytkownika. Brak [data] znaczy, że nie da się go odczytać. [folder] zna tylko komputer. */
class Picked(val name:String,val data:ByteArray?,val folder:String="")
/** Większego pliku nie wczytujemy, żeby pomyłka nie zapchała pamięci. */
const val FileLimit=64*1024*1024

private val pictureName=Regex("[a-zA-Z0-9_-]{1,80}\\.[a-zA-Z0-9]{1,5}")
/** Plik okładki wgranej przez użytkownika. */
internal fun ownCover(list:Playlist)=list.cover.takeIf { it.startsWith("own:") }?.removePrefix("own:")?.takeIf(pictureName::matches)

/** Zapisana biblioteka: z pamięci aplikacji albo z kopii zapasowej. */
internal class Saved private constructor(private val root:JsonObject,private val foreign:Boolean) {
    private fun strings(value:JsonElement?)=(value as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
    // Starsze zapisy mają cztery pola, bo nie znały utworów z sieci.
    private fun rows(value:JsonElement?)=(value as? JsonArray).orEmpty().mapNotNull { row ->
        strings(row).takeIf { it.size>=4 }?.let { Track(it[1],it[0],it[2],it[3],it.getOrElse(4) { "" },it.getOrElse(5) { "" },it.getOrElse(6) { "" }) }
    }.filter { !foreign || trusted(it) }
    private fun word(key:String)=(root[key] as? JsonPrimitive)?.contentOrNull.orEmpty()
    val songs=rows(root["songs"])
    val guests=rows(root["guests"])
    val likes=strings(root["likes"]).toSet()
    val recent=strings(root["recent"])
    val playlists=(root["playlists"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.mapNotNull { p ->
        (p["name"] as? JsonPrimitive)?.contentOrNull?.let { Playlist(it,strings(p["urls"]),(p["cover"] as? JsonPrimitive)?.contentOrNull.orEmpty()) }
    }.map { if(it.cover.startsWith("own:") && ownCover(it)==null) it.copy(cover="") else it }
    val lyrics=(root["lyrics"] as? JsonObject).orEmpty().mapNotNull { (url,text) -> (text as? JsonPrimitive)?.contentOrNull?.let { url to it } }.toMap()
    val lost=strings(root["lost"]).toSet()
    /** Sesja z cudzego pliku mogłaby podłączyć obce konto, więc czytamy tylko własną. */
    val cloud=if(foreign) "" else cloudToken(word("cloud"))
    val cloudName=if(foreign) "" else word("cloudName")
    val cloudSeen=strings(root["cloudSeen"]).toSet()
    val cloudLists=(root["cloudLists"] as? JsonObject).orEmpty().mapNotNull { (id,name) -> (name as? JsonPrimitive)?.contentOrNull?.let { id to it } }.toMap()
    val host=word("host")
    val jamendo=word("jamendo")
    val nick=word("nick").take(20)
    val language=word("language")
    val flowing=word("flowing")!="false"
    val sharing=word("sharing")!="false"
    val taste=Taste.load(root["taste"])
    val fading=word("fading")!="false"
    val finishing=word("finishing")=="true"
    val tuned=word("tuned")=="true"
    val gains=strings(root["gains"]).mapNotNull { it.toFloatOrNull()?.takeIf(Float::isFinite)?.coerceIn(-ToneRange,ToneRange) }.takeIf { it.size==tones.size } ?: flat
    val spacious=word("spacious")=="true"
    val stage=Rig.entries.firstOrNull { it.name==word("stage") } ?: Rig.Headphones
    val depth=word("depth").toIntOrNull()?.takeIf { it in 0..2 } ?: 1
    val pictures:Map<String,ByteArray> =(root["pictures"] as? JsonObject).orEmpty().mapNotNull { (name,data) ->
        val code=(data as? JsonPrimitive)?.contentOrNull
        if(code==null || !pictureName.matches(name)) null else runCatching { name to Base64.decode(code) }.getOrNull()
    }.toMap()

    companion object {
        /** [foreign] to plik spoza aplikacji, więc jego adresy trzeba sprawdzić. */
        fun read(text:String,foreign:Boolean=false):Saved? {
            val root=runCatching { Json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return null
            return if(foreign && root["songs"] !is JsonArray) null else Saved(root,foreign)
        }
        /** Adres trafia do odtwarzacza, więc z kopii przechodzą tylko pliki z urządzenia i znane serwisy. */
        private fun trusted(song:Track):Boolean {
            val web=sourceOf(song.url)!=null
            val fine=if(web) knownAddress(song.url) else song.url.startsWith("content:") || song.url.startsWith("file:") || ':' !in song.url && '/' !in song.url
            return fine && listOf(song.art,song.link).all { it.isEmpty() || it.startsWith("https://") }
        }
    }
}

/** Znaki od 0x80 do 0xBF w Windows-1250. Dalej są już same litery. */
private const val middle="\u20AC\u0081\u201A\u0083\u201E\u2026\u2020\u2021\u0088\u2030\u0160\u2039\u015A\u0164\u017D\u0179\u0090\u2018\u2019\u201C\u201D\u2022\u2013\u2014\u0098\u2122\u0161\u203A\u015B\u0165\u017E\u017A"+
    "\u00A0\u02C7\u02D8\u0141\u00A4\u0104\u00A6\u00A7\u00A8\u00A9\u015E\u00AB\u00AC\u00AD\u00AE\u017B\u00B0\u00B1\u02DB\u0142\u00B4\u00B5\u00B6\u00B7\u00B8\u0105\u015F\u00BB\u013D\u02DD\u013E\u017C"
private const val upper="ŔÁÂĂÄĹĆÇČÉĘËĚÍÎĎĐŃŇÓÔŐÖ×ŘŮÚŰÜÝŢßŕáâăäĺćçčéęëěíîďđńňóôőö÷řůúűüýţ\u02D9"
/** Czyta tekst w UTF-8 albo UTF-16, a stare playlisty z Windowsa w polskim kodowaniu. */
internal fun decodeText(data:ByteArray):String {
    fun at(i:Int)=data[i].toInt() and 255
    if(data.size>=2 && (at(0)==0xFF && at(1)==0xFE || at(0)==0xFE && at(1)==0xFF)) {
        val low=if(at(0)==0xFF) 0 else 1
        return buildString { for(i in 2 until data.size-1 step 2) append((at(i+low) or (at(i+1-low) shl 8)).toChar()) }
    }
    return runCatching { data.decodeToString(throwOnInvalidSequence=true).removePrefix("\uFEFF") }.getOrElse {
        buildString { for(i in data.indices) { val c=at(i); append(if(c<0x80) c.toChar() else if(c<0xC0) middle[c-0x80] else upper[c-0xC0]) } }
    }
}

/** Okno kopii zapasowej z Ustawień. */
@Composable
internal fun ColumnScope.BackupPopup(player:Player,close:()->Unit) {
    val scope=rememberCoroutineScope()
    var state by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    fun say(text:String,bad:Boolean=false) { state=text; wrong=bad; busy=false }
    PopupTitle(Glyph.box,Color(0xFF2F9E8F),t("Kopia zapasowa"),close)
    Note(t("W pliku są utwory, ulubione, playlisty z okładkami, teksty i ustawienia. Samej muzyki z urządzenia w nim nie ma."))
    Spacer(Modifier.height(10.dp))
    Note(t("Przywracanie niczego nie usuwa, tylko dokłada to, czego brakuje."))
    if(state.isNotEmpty()) { Spacer(Modifier.height(12.dp)); Note(state,wrong) }
    Row(Modifier.fillMaxWidth().padding(top=18.dp),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
        PopupButton(t("Przywróć"),false,Modifier.weight(1f),!busy) {
            player.audio.openFile { file ->
                busy=true
                scope.launch {
                    val copy=withContext(Dispatchers.Default) { file.data?.let { Saved.read(decodeText(it),true) } }
                    if(copy==null) say(t("To nie jest kopia zapasowa FreeWave."),true)
                    else {
                        player.adopt(copy)
                        say(t("Przywrócono:")+" "+songCount(copy.songs.size)+", "+listCount(copy.playlists.size)+"."+if(player.lost.isEmpty()) "" else " "+t("Jeśli plik z urządzenia nie gra, dodaj go ponownie, a wróci na playlisty i do ulubionych."))
                    }
                }
            }
        }
        PopupButton(t("Zapisz kopię"),true,Modifier.weight(1f),!busy) {
            busy=true
            scope.launch {
                val text=withContext(Dispatchers.Default) { player.backup() }
                busy=false
                player.audio.saveFile(if(english) "FreeWave-backup.json" else "FreeWave-kopia.json",text) { ok -> if(ok) say(t("Kopia zapisana.")) else say(t("Nie udało się zapisać pliku."),true) }
            }
        }
    }
}
internal fun listCount(n:Int)=if(english) "$n playlist${if(n==1) "" else "s"}" else plural(n,"playlista","playlisty","playlist")
