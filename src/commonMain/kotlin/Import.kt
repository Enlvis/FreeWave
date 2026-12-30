import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import io.ktor.http.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/** Wiersz z pliku playlisty, zanim znajdzie się jego utwór. */
internal data class Wanted(val name:String,val artist:String="",val album:String="",val link:String="") {
    val label get()=listOf(artist,name).filter { it.isNotEmpty() }.joinToString(" - ").ifEmpty { link }
}
internal data class Listing(val name:String,val songs:List<Wanted>)
private const val most=5000

/** Playlisty z pliku CSV albo M3U. Pusta lista znaczy, że to coś innego. */
internal fun readPlaylists(file:String,text:String):List<Listing> {
    val name=file.substringBeforeLast('.').trim().ifEmpty { "Playlista" }
    val kind=file.substringAfterLast('.',"").lowercase()
    // Plik M3U8 bywa też spisem kawałków jednej transmisji, a to nie jest playlista.
    if("#EXT-X-" in text) return emptyList()
    val lists=if(kind=="m3u" || kind=="m3u8" || text.startsWith("#EXTM3U",true) || "#EXTINF:" in text) listOf(readM3u(name,text)) else readCsv(name,text)
    var room=most
    return lists.map { list -> list.copy(songs=list.songs.take(room)).also { room-=it.songs.size } }.filter { it.songs.isNotEmpty() }
}

private val number=Regex("^\\d{1,3}\\s*[.\\-_)]\\s*(?=\\D)")
private fun readM3u(file:String,text:String):Listing {
    var title=file
    var label=""; var artist=""; var album=""
    val songs=ArrayList<Wanted>()
    for(raw in text.lineSequence()) {
        val line=raw.trim()
        fun after(mark:String)=if(line.startsWith(mark,true)) line.substring(mark.length).trim() else null
        if(line.isEmpty()) continue
        if(line.startsWith("#")) {
            after("#PLAYLIST:")?.let { if(it.isNotEmpty()) title=it }
            after("#EXTART:")?.let { artist=it }
            after("#EXTALB:")?.let { album=it }
            // Przed nazwą bywają dodatkowe pola w cudzysłowach, a w nich też mogą być przecinki.
            after("#EXTINF:")?.let { info ->
                var quoted=false
                val comma=info.indexOfFirst { c -> if(c=='"') quoted=!quoted; c==',' && !quoted }
                label=if(comma<0) "" else info.substring(comma+1).trim()
            }
            continue
        }
        val song=if(label.isNotEmpty()) trackOf(label,"") else {
            val path=if("%" in line) runCatching { line.decodeURLPart() }.getOrDefault(line) else line
            val plain=path.replace('\\','/').substringAfterLast('/')
            trackOf(plain.replace(number,"").ifEmpty { plain },"")
        }
        songs+=Wanted(song.name,artist.ifEmpty { song.artist },album,line)
        label=""; artist=""; album=""
    }
    return Listing(title,songs)
}

/** Dzieli CSV na komórki. Komórka w cudzysłowie może mieć w sobie przecinek i nową linię. */
internal fun cells(text:String):List<List<String>> {
    val head=text.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty()
    val split=listOf(',',';','\t').maxBy { mark -> var quoted=false; head.count { c -> if(c=='"') quoted=!quoted; c==mark && !quoted } }
    val rows=ArrayList<List<String>>()
    var row=ArrayList<String>()
    val cell=StringBuilder()
    var quoted=false
    fun close() { row.add(cell.toString().trim()); cell.clear() }
    fun end() { close(); if(row.any { it.isNotEmpty() }) rows.add(row); row=ArrayList() }
    var i=0
    while(i<text.length) {
        val c=text[i]
        when {
            quoted -> if(c!='"') cell.append(c) else if(text.getOrNull(i+1)=='"') { cell.append('"'); i++ } else quoted=false
            c=='"' && cell.isBlank() -> { cell.clear(); quoted=true }
            c==split -> close()
            c=='\n' || c=='\r' -> end()
            else -> cell.append(c)
        }
        i++
    }
    end()
    return rows
}
private val nameColumns=listOf("track name","track title","song title","song name","title","name","track","song","tytul","tytul utworu","nazwa utworu","utwor","nazwa")
private val artistColumns=Regex("(track |song )?artists?( names?)?( s)?( 1)?|wykonawca|wykonawcy|artysta|artysci")
private val albumColumns=listOf("album","album name","album title","nazwa albumu")
private val listColumns=listOf("playlist name","playlist","playlist title","playlista","nazwa playlisty")
private val linkColumns=listOf("video id","videoid","media id","mediaid","youtube id","youtube url","url","link","id")
private fun readCsv(file:String,text:String):List<Listing> {
    val rows=cells(text)
    val head=rows.firstOrNull()?.map(::simple) ?: return emptyList()
    fun column(names:List<String>)=names.firstNotNullOfOrNull { name -> head.indexOf(name).takeIf { it>=0 } } ?: -1
    val name=column(nameColumns)
    val artist=head.indexOfFirst(artistColumns::matches)
    val album=column(albumColumns)
    val list=column(listColumns)
    val link=column(linkColumns)
    if(name<0 && link<0) return emptyList()
    return rows.drop(1).mapNotNull { row ->
        fun at(i:Int)=row.getOrNull(i).orEmpty()
        val song=Wanted(at(name),at(artist),at(album),at(link))
        // Bez tytułu da się znaleźć tylko film z YouTube.
        if(song.name.isEmpty() && youtubeId(song.link)==null) null else at(list).ifEmpty { file } to song
    }.groupBy({ it.first },{ it.second }).map { (title,songs) -> Listing(title,songs) }
}

private val folded=buildMap {
    for((plain,marked) in listOf("a" to "ąáàâäãåāă","c" to "ćçč","d" to "ďđ","e" to "ęéèêëēěė","g" to "ğ","i" to "íìîïīı","l" to "łľĺ","n" to "ńñň","o" to "óòôöõøōő","r" to "řŕ","s" to "śšșş","ss" to "ß","t" to "ťțţ","u" to "úùûüūůű","y" to "ýÿ","z" to "źżž"))
        for(sign in marked) put(sign,plain)
}
/** Same małe litery i cyfry, bez ogonków i znaków, żeby drobne różnice w zapisie nie przeszkadzały. */
internal fun simple(text:String)=buildString {
    for(sign in text.lowercase()) { val plain=folded[sign]; if(plain!=null) append(plain) else if(sign.isLetterOrDigit()) append(sign) else if(sign!='\'' && sign!='\u2019' && isNotEmpty() && last()!=' ') append(' ') }
}.trim()
private val extras=Regex("[(\\[][^)\\]]*\\b(feat|ft|featuring|remaster|remastered|official|oficjalny|oficjalne|lyrics?|audio|video|teledysk|explicit|bonus track|mono|stereo)\\b[^)\\]]*[)\\]]",RegexOption.IGNORE_CASE)
private val tails=Regex("\\s[-\u2013]\\s[^-]*\\b(remaster|remastered|mono|stereo)\\b.*$|\\s(feat|ft)\\.?\\s.*$",RegexOption.IGNORE_CASE)
/** Tytuł bez dopisków, które każdy serwis dodaje inaczej. Remiks i wersja koncertowa zostają, bo to inne nagrania. */
internal fun bare(title:String)=simple(title.replace(extras," ").replace(tails,"")).ifEmpty { simple(title) }
private fun crew(artist:String)=artist.split(Regex("[,;&/+]|\\s(x|feat\\.?|ft\\.?|featuring|and|i)\\s",RegexOption.IGNORE_CASE)).map(::simple).filter { it.isNotEmpty() }
/** Czy to ten utwór. [sure] wymaga też zgodnego artysty. */
internal fun matches(wanted:Wanted,song:Track,sure:Boolean):Boolean {
    val same=crew(wanted.artist).let { mine -> crew(song.artist).any { it in mine } } || simple(wanted.artist).let { it.isNotEmpty() && it==simple(song.artist) }
    val open=!sure && (wanted.artist.isBlank() || song.artist.isBlank())
    // W serwisach z muzyką niezależną artysta bywa wpisany w tytuł.
    return bare(wanted.name)==bare(song.name) && (same || open) || wanted.artist.isNotBlank() && bare(song.name)==simple(wanted.artist)+" "+bare(wanted.name)
}

/** Szuka utworów z pliku: najpierw w bibliotece i na urządzeniu, potem w serwisach, które grają w aplikacji. */
@Stable
internal class Importer(private val player:Player,private val catalog:Catalog,private val lists:List<Listing>,private val folder:String) {
    val total=lists.sumOf { it.songs.size }
    var done by mutableStateOf(0); private set
    var ready by mutableStateOf(false); private set
    /** Nazwy założonych playlist i liczba utworów w każdej. */
    var made by mutableStateOf(emptyList<Pair<String,Int>>()); private set
    var missing by mutableStateOf(emptyList<Wanted>()); private set
    /** Czy jakieś pytanie do sieci zostało bez odpowiedzi. */
    var offline by mutableStateOf(false); private set
    private var known=emptyMap<String,List<Track>>()

    private var begun=false
    /** Drugie wywołanie nic nie robi, żeby nie powstały dwie takie same playlisty. */
    suspend fun run() { if(!begun) { begun=true; search() } }
    private suspend fun search() = coroutineScope {
        val near=player.songs+runCatchingNetwork { player.audio.files?.all() }.orEmpty()
        known=withContext(Dispatchers.Default) { near.groupBy { bare(it.name) } }
        val gate=Semaphore(4)
        for(list in lists) {
            val found=list.songs.map { song -> async { gate.withPermit { find(song) }.also { done++ } } }.awaitAll()
            missing=missing+list.songs.filterIndexed { i,_ -> found[i]==null }
            val songs=found.filterNotNull().distinctBy { it.url }
            if(songs.isNotEmpty()) made=made+(player.collect(list.name,songs) to songs.size)
        }
        ready=true
    }
    private suspend fun find(song:Wanted):Track? {
        if(song.name.isNotEmpty()) known[bare(song.name)]?.firstOrNull { matches(song,it,false) }?.let { return it }
        // Film z YouTube zagra tylko tam, gdzie jest jego oficjalny odtwarzacz.
        val film=if(player.audio.tube==null) null else youtubeId(song.link)
        if(film!=null) return if(song.name.isNotEmpty()) tubeTrack(film,"","").copy(name=song.name,artist=song.artist,album=song.album) else ask { catalog.tube(film) }
        if(folder.isNotEmpty() && song.link.isNotEmpty()) runCatchingNetwork { player.audio.files?.find(folder,song.link) }?.let { return it }
        if(song.name.isEmpty() || song.artist.isEmpty()) return null
        val words=song.artist.split(',',';').first().trim()+" "+song.name
        ask { catalog.cloud.search(words) }?.firstOrNull { matches(song,it,true) }?.let { return it }
        ask { catalog.audius(words) }?.firstOrNull { matches(song,it,true) }?.let { return it }
        return if(!validKey(player.jamendo)) null else ask { catalog.jamendo(words,player.jamendo) }?.firstOrNull { matches(song,it,true) }
    }
    private suspend fun <T:Any> ask(block:suspend ()->T):T? = runCatchingNetwork(block).also { if(it==null) offline=true }
}

/** Okno importu z Ustawień i ze strony playlist. */
@Composable
internal fun ColumnScope.ImportPopup(player:Player,nav:Nav,close:()->Unit) {
    val catalog=LocalCatalog.current
    val scope=rememberCoroutineScope()
    var wrong by remember { mutableStateOf(false) }
    val job=nav.importer
    PopupTitle(Glyph.bring,Color(0xFF4E7DF0),t("Import playlisty"),close)
    if(job==null) {
        Note(t("Wybierz plik CSV albo M3U, na przykład playlistę ze Spotify zapisaną przez Exportify lub TuneMyMusic."))
        Spacer(Modifier.height(10.dp))
        Note(t("Utwory szukają się w Twojej bibliotece, a potem w SoundCloud, Audius i Jamendo. Część piosenek może się nie znaleźć."))
        if(wrong) { Spacer(Modifier.height(12.dp)); Note(t("Nie widzę tu playlisty. Plik CSV potrzebuje w pierwszym wierszu nazw kolumn, na przykład Title i Artist."),true) }
        Spacer(Modifier.height(18.dp))
        PopupButton(t("Wybierz plik"),true,Modifier.fillMaxWidth()) {
            player.audio.openFile { file -> scope.launch {
                val lists=withContext(Dispatchers.Default) { file.data?.let { readPlaylists(file.name,decodeText(it)) }.orEmpty() }
                wrong=lists.isEmpty()
                if(lists.isNotEmpty()) nav.importer=Importer(player,catalog,lists,file.folder)
            } }
        }
    } else if(!job.ready) {
        Note(t("Szukam utworów:")+" ${job.done} / ${job.total}")
        Box(Modifier.padding(top=14.dp).fillMaxWidth().height(8.dp).clip(CircleShape).background(Color.White.copy(.2f))) {
            Box(Modifier.fillMaxWidth(job.done.toFloat()/job.total.coerceAtLeast(1)).fillMaxHeight().clip(CircleShape).background(Tone.accent))
        }
        Row(Modifier.fillMaxWidth().padding(top=18.dp),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            PopupButton(t("Przerwij"),false,Modifier.weight(1f)) { nav.importer=null }
            PopupButton(t("Ukryj"),true,Modifier.weight(1f),action=close)
        }
    } else {
        // Po zamknięciu okna wynik nie jest już potrzebny.
        DisposableEffect(job) { onDispose { if(nav.importer===job) nav.importer=null } }
        val found=job.total-job.missing.size
        Note(t("Znalezione utwory:")+" $found / ${job.total}")
        if(job.offline) { Spacer(Modifier.height(10.dp)); Note(t("Część pytań do sieci została bez odpowiedzi. Sprawdź internet i spróbuj ponownie."),true) }
        if(job.missing.isNotEmpty()) {
            Text(t("Nie znalazłem"),Modifier.padding(top=16.dp,bottom=8.dp).semantics { heading() },fontSize=14.sp,fontWeight=FontWeight.SemiBold)
            LazyColumn(Modifier.fillMaxWidth().heightIn(max=190.dp).clip(RoundedCornerShape(18.dp)).background(Color.Black.copy(.22f)),contentPadding=PaddingValues(horizontal=14.dp,vertical=8.dp)) {
                items(job.missing) { Text(it.label,Modifier.padding(vertical=5.dp),fontSize=14.sp,lineHeight=18.sp,color=Color.White.copy(.8f),maxLines=1,overflow=TextOverflow.Ellipsis) }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top=18.dp),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            PopupButton(t("Gotowe"),job.made.isEmpty(),Modifier.weight(1f),action=close)
            if(job.made.isNotEmpty()) PopupButton(t("Pokaż"),true,Modifier.weight(1f)) {
                val list=job.made.singleOrNull()?.first
                close(); nav.choose(Tab.Library); if(list==null) nav.open(Kind.Playlists) else nav.open(Kind.List,list)
            }
        }
    }
}
