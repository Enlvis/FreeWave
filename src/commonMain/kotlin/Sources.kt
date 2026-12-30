import androidx.compose.runtime.*
import io.ktor.client.*
import io.ktor.client.plugins.*
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.*

/** Serwisy, których utwory grają w zwykłym odtwarzaczu. Przedrostek zapisuje się w adresie utworu. */
internal enum class Source(val label:String,val prefix:String) {
    Audius("Audius","audius:"),Archive("Internet Archive","ia:"),Jamendo("Jamendo","jamendo:"),SoundCloud("SoundCloud","sc:"),
    /** Gra tylko w oficjalnym odtwarzaczu z Tube.kt. */
    YouTube("YouTube","yt:")
}
internal fun albumsFrom(source:Source)=(if(english) "Albums from " else "Albumy z ")+source.label
internal fun sourceOf(url:String)=Source.entries.firstOrNull { url.startsWith(it.prefix) }

/** Adres, z którego da się odtworzyć utwór. Pliki z urządzenia zostają bez zmian, a o SoundCloud pyta [Cloud.stream]. */
internal fun streamUrl(url:String,jamendoKey:String):String? {
    val source=sourceOf(url) ?: return url
    val id=url.removePrefix(source.prefix)
    return when(source) {
        Source.Audius -> "https://api.audius.co/v1/tracks/$id/stream?app_name=FreeWave"
        Source.Archive -> "https://archive.org/download/$id"
        Source.Jamendo -> if(validKey(jamendoKey)) "https://api.jamendo.com/v3.0/tracks/file/?client_id=$jamendoKey&id=$id&action=stream&audioformat=mp32" else null
        Source.YouTube,Source.SoundCloud -> null
    }
}
internal fun validKey(key:String)=Regex("[a-zA-Z0-9]{6,64}").matches(key)

internal class Answer(val status:Int,val body:String,val url:String)
internal interface Web {
    /** Pyta o stronę i oddaje też kod odpowiedzi. [token] to sesja SoundCloud, z którą nie wolno iść za przekierowaniem. */
    suspend fun ask(url:String,token:String=""):Answer=Answer(200,text(url),url)
    suspend fun text(url:String):String
    suspend fun bytes(url:String):ByteArray
}
internal object Internet:Web {
    private val client by lazy { HttpClient { install(HttpTimeout) { requestTimeoutMillis=20000; connectTimeoutMillis=10000 } } }
    private suspend fun open(url:String):HttpResponse {
        require(url.startsWith("https://"))
        val response=client.get(url) { header(HttpHeaders.UserAgent,"FreeWave/$AppVersion (https://github.com/Enlvis/FreeWave)") }
        if(response.status.value!=200) error("HTTP ${response.status.value}")
        return response
    }
    override suspend fun text(url:String)=open(url).bodyAsText()
    private val strict by lazy { HttpClient { followRedirects=false; install(HttpTimeout) { requestTimeoutMillis=20000; connectTimeoutMillis=10000 } } }
    override suspend fun ask(url:String,token:String):Answer {
        require(url.startsWith("https://"))
        val response=(if(token.isEmpty()) client else strict).get(url) {
            header(HttpHeaders.UserAgent,"FreeWave/$AppVersion (https://github.com/Enlvis/FreeWave)")
            if(token.isNotEmpty()) header(HttpHeaders.Authorization,"OAuth $token")
        }
        return Answer(response.status.value,response.bodyAsText(),response.request.url.toString())
    }
    override suspend fun bytes(url:String)=open(url).readRawBytes()
}
internal val LocalWeb=staticCompositionLocalOf<Web> { Internet }

/** Album z sieci na liście wyników. Utwory dociągają się po otwarciu. [count] to liczba utworów, a zero znaczy, że nie jest znana. */
internal data class Disc(val id:String,val title:String,val artist:String,val source:Source=Source.Archive,val art:String="",val count:Int=0) {
    /** Adres dla nawigacji, na przykład "audius:kpgMNk3". */
    val key get()=source.prefix+id
    val cover get()=if(source==Source.Archive) archiveArt(id) else art
}

internal fun JsonObject.text(key:String)=when(val value=this[key]) {
    is JsonPrimitive -> value.contentOrNull.orEmpty()
    is JsonArray -> value.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.joinToString(", ")
    else -> ""
}
internal fun JsonObject.child(key:String)=this[key] as? JsonObject
internal fun JsonObject.list(key:String)=(this[key] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
private fun root(body:String)=Json.parseToJsonElement(body).jsonObject
private fun plain(text:String)=text.replace("&quot;","\"").replace("&#039;","'").replace("&#39;","'").replace("&lt;","<").replace("&gt;",">").replace("&amp;","&").trim()
private fun safe(url:String)=url.takeIf { it.startsWith("https://") }.orEmpty()

internal fun parseAudius(body:String):List<Track> = root(body).list("data").mapNotNull { row ->
    val id=row.text("id")
    val open=row.text("is_streamable")!="false" && row.text("is_stream_gated")!="true" && row.text("is_delete")!="true" && row.child("access")?.text("stream")!="false"
    if(!open || !Regex("[a-zA-Z0-9]+").matches(id)) return@mapNotNull null
    val art=row.child("artwork")
    Track(row.text("title").trim().ifEmpty { t("Bez tytułu") },Source.Audius.prefix+id,row.child("user")?.text("name").orEmpty().trim(),
        row.child("album_backlink")?.text("playlist_name").orEmpty(),safe(art?.text("480x480").orEmpty()),
        row.text("permalink").takeIf { it.startsWith("/") }?.let { "https://audius.co$it" }.orEmpty(),
        (listOf("g:"+row.text("genre"),"m:"+row.text("mood"))+row.text("tags").split(',').take(8).map { "t:"+it.trim().lowercase() }).filter { it.length>2 }.joinToString(";") { it.replace(";"," ") })
}.distinctBy { it.url }

internal fun parseJamendo(body:String):List<Track> = root(body).let { answer ->
    if(answer.child("headers")?.text("status")=="failed") error("Jamendo")
    answer.list("results").mapNotNull { row ->
        val id=row.text("id")
        if(!Regex("[0-9]+").matches(id)) return@mapNotNull null
        Track(plain(row.text("name")),Source.Jamendo.prefix+id,plain(row.text("artist_name")),plain(row.text("album_name")),safe(row.text("image")),safe(row.text("shareurl")),
            ((row.child("musicinfo")?.child("tags")?.get("genres") as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty()).joinToString(";") { "g:"+it.replaceFirstChar(Char::uppercase) })
    }
}

private val plainId=Regex("[a-zA-Z0-9]+")
internal fun parseAudiusAlbums(body:String):List<Disc> = root(body).child("data")?.list("albums").orEmpty().mapNotNull { row ->
    val id=row.text("id")
    val count=row.text("track_count").toIntOrNull() ?: 0
    val open=row.text("is_album")=="true" && row.text("is_stream_gated")!="true" && row.text("is_delete")!="true" && row.child("access")?.text("stream")!="false"
    if(!open || count==0 || !plainId.matches(id)) null
    else Disc(id,row.text("playlist_name").trim().ifEmpty { "Album" },row.child("user")?.text("name").orEmpty().trim(),Source.Audius,safe(row.child("artwork")?.text("480x480").orEmpty()),count)
}.distinctBy { it.id }

private fun jamendoRows(body:String)=root(body).let { answer -> if(answer.child("headers")?.text("status")=="failed") error("Jamendo"); answer.list("results") }
internal fun parseJamendoAlbums(body:String):List<Disc> = jamendoRows(body).mapNotNull { row ->
    val id=row.text("id")
    if(!plainId.matches(id)) null else Disc(id,plain(row.text("name")),plain(row.text("artist_name")),Source.Jamendo,safe(row.text("image")))
}
/** Utwory albumu z Jamendo. Dane artysty i okładka są przy albumie, a nie przy utworach. */
internal fun parseJamendoAlbum(body:String):Pair<Disc,List<Track>>? {
    val row=jamendoRows(body).firstOrNull() ?: return null
    val disc=Disc(row.text("id"),plain(row.text("name")),plain(row.text("artist_name")),Source.Jamendo,safe(row.text("image")))
    return disc to row.list("tracks").filter { plainId.matches(it.text("id")) }.sortedBy { it.text("position").toIntOrNull() ?: Int.MAX_VALUE }.map {
        Track(plain(it.text("name")),Source.Jamendo.prefix+it.text("id"),disc.artist,disc.title,disc.art,"https://www.jamendo.com/track/"+it.text("id"))
    }
}

private val archiveId=Regex("[a-zA-Z0-9._-]+")
internal fun parseArchive(body:String):List<Disc> = root(body).child("response")?.list("docs").orEmpty().mapNotNull { row ->
    val id=row.text("identifier")
    if(!archiveId.matches(id)) null else Disc(id,row.text("title").ifEmpty { id },row.text("creator"))
}
internal fun archiveArt(id:String)="https://archive.org/services/img/$id"

/** Każdy utwór ma w Archive kilka formatów. Wybieramy jeden plik MP3 na utwór, w kolejności z albumu. */
internal fun parseArchiveAlbum(id:String,body:String):Pair<Disc,List<Track>> {
    val all=root(body)
    val info=all.child("metadata")
    val item=Disc(id,info?.text("title").orEmpty().ifEmpty { id },info?.text("creator").orEmpty())
    val best=listOf("VBR MP3","320Kbps MP3","256Kbps MP3","192Kbps MP3","MP3","128Kbps MP3","64Kbps MP3")
    val files=all.list("files").filter { it.text("name").endsWith(".mp3",true) && it.text("private")!="true" }
        .groupBy { it.text("original").ifEmpty { it.text("name") }.substringBeforeLast('.').removeSuffix("_64kb").removeSuffix("_vbr") }
        .values.map { same -> same.minBy { file -> best.indexOf(file.text("format")).let { if(it<0) best.size else it } } }
    val tracks=files.sortedWith(compareBy<JsonObject> { it.text("track").substringBefore('/').trim().toIntOrNull() ?: Int.MAX_VALUE }.thenBy { it.text("name") }).map { file ->
        val name=file.text("name")
        val artist=file.text("artist").ifEmpty { item.artist }
        val title=file.text("title").removePrefix("$artist - ").trim()
        Track(title.ifEmpty { trackOf(name.substringAfterLast('/'),"").name },Source.Archive.prefix+id+"/"+name.split('/').joinToString("/") { it.encodeURLPathPart() },
            artist,item.title,archiveArt(id),"https://archive.org/details/$id")
    }
    return item to tracks
}

internal data class Genre(val label:String,val audius:String)
internal val genres=listOf(Genre("Pop","Pop"),Genre("Elektronika","Electronic"),Genre("R&B","R&B/Soul"),Genre("Jazz","Jazz"),
    Genre("Hip-hop","Hip-Hop/Rap"),Genre("Rock","Rock"),Genre("Klasyka","Classical"),Genre("Lo-fi","Lo-Fi"),
    Genre("Indie","Alternative"),Genre("Ambient","Ambient"),Genre("Techno","Techno"),Genre("Metal","Metal"))

/** Nagrania z domeny publicznej w Internet Archive: komplet Chopina i symfonie Beethovena z Musopen. */
private val halls=listOf("musopen-chopin" to "Fryderyk Chopin","Musopen-Libre" to "Ludwig van Beethoven")
private val composers=listOf("Bach","Mozart","Debussy","Vivaldi","Satie","Liszt","Tchaikovsky","Schubert","Grieg","Rachmaninoff")
private val modern=Regex("remix|\\btrap\\b|type beat|lo-?fi|techno|\\bedm\\b|dubstep|drill|phonk|synth|\\bhouse\\b|\\brap\\b|disco|hardstyle|\\bbass\\b",RegexOption.IGNORE_CASE)
/** Pod gatunkiem Classical ludzie wrzucają na Audius wszystko. Zostają utwory z nazwiskiem kompozytora i bez współczesnych przeróbek. */
internal fun trueClassics(found:List<Track>,composer:String)=found.filter { composer.lowercase() in it.name.lowercase() && "g:Classical" in it.tags && !modern.containsMatchIn(it.name+" "+it.tags) }

/** Zapytania do serwisów. Ostatnie odpowiedzi zostają w pamięci, żeby powrót na ekran nie pobierał ich od nowa. */
internal class Catalog(private val web:Web,val cloud:Cloud=Cloud(web)) {
    private val memory=LinkedHashMap<String,Any>()
    @Suppress("UNCHECKED_CAST")
    private suspend fun <T:Any> once(url:String,parse:(String)->T):T {
        memory[url]?.let { return it as T }
        val value=parse(web.text(url))
        if(memory.size>=48) memory.remove(memory.keys.first())
        memory[url]=value
        return value
    }
    suspend fun trending(genre:String="",time:String="week"):List<Track> = if(genre=="Classical") classical() else once("https://api.audius.co/v1/tracks/trending?time=$time&limit=30&app_name=FreeWave"+if(genre.isEmpty()) "" else "&genre=${genre.encodeURLParameter()}",::parseAudius)
    /** Muzyka poważna: nagrania Musopen i wykonania znanych kompozytorów z Audius. [day] zmienia wybór. */
    suspend fun classical(day:Long=0):List<Track> = coroutineScope {
        val dice=kotlin.random.Random(day)
        val asks:List<suspend ()->List<Track>> = halls.map { (id,who) -> suspend { album(Source.Archive.prefix+id).second.map { it.copy(artist=who,tags="g:Classical;t:piano") }.shuffled(dice) } }+
            composers.shuffled(dice).take(5).map { who -> suspend { trueClassics(once("https://api.audius.co/v1/tracks/search?query=$who&genre=Classical&limit=30&app_name=FreeWave",::parseAudius),who) } }
        val found=asks.map { ask -> async { runCatchingNetwork { ask() }.orEmpty() } }.awaitAll()
        if(found.all { it.isEmpty() }) error("Brak sieci")
        weave(found)
    }
    /** Popularne utwory od mniej znanych artystów. */
    suspend fun underground()=once("https://api.audius.co/v1/tracks/trending/underground?limit=30&app_name=FreeWave",::parseAudius)
    suspend fun audius(query:String)=once("https://api.audius.co/v1/tracks/search?query=${query.encodeURLParameter()}&limit=20&app_name=FreeWave",::parseAudius)
    suspend fun jamendo(query:String,key:String)=once("https://api.jamendo.com/v3.0/tracks/?client_id=$key&format=json&limit=20&imagesize=400&include=musicinfo&search=${query.encodeURLParameter()}",::parseJamendo)
    suspend fun archive(query:String):List<Disc> {
        // Zostają same słowa, bo znaki specjalne mają w tej wyszukiwarce własne znaczenie.
        val words=query.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }.joinToString(" AND ") { it.lowercase() }
        if(words.isEmpty()) return emptyList()
        val ask="mediatype:audio AND collection:(netlabels OR etree) AND (title:($words) OR creator:($words))".encodeURLParameter()
        return once("https://archive.org/advancedsearch.php?q=$ask&fl=identifier,title,creator&sort%5B%5D=downloads+desc&rows=15&output=json",::parseArchive)
    }
    suspend fun tube(id:String):Track=once(tubeInfo(id)) { parseTube(id,it) }
    /** Albumy z wyników. Audius podaje potem same utwory, więc tytuł i okładkę trzeba zapamiętać. */
    private val discs=HashMap<String,Disc>()
    private fun keep(found:List<Disc>)=found.also { list -> list.forEach { discs[it.key]=it } }
    suspend fun audiusAlbums(query:String)=keep(once("https://api.audius.co/v1/search/autocomplete?kind=albums&query=${query.encodeURLParameter()}&limit=12&app_name=FreeWave",::parseAudiusAlbums))
    suspend fun jamendoAlbums(query:String,key:String):List<Disc> {
        fun ask(by:String)="https://api.jamendo.com/v3.0/albums/?client_id=$key&format=json&limit=12&imagesize=400&order=popularity_total&$by=${query.encodeURLParameter()}"
        val named=once(ask("namesearch"),::parseJamendoAlbums)
        // Zapytanie może być nazwą artysty, a nie albumu.
        val made=if(named.size>=12) emptyList() else runCatchingNetwork { once(ask("artist_name"),::parseJamendoAlbums) }.orEmpty()
        return keep((made+named).distinctBy { it.id })
    }
    suspend fun album(address:String,jamendo:String=""):Pair<Disc,List<Track>> {
        val source=Source.entries.first { address.startsWith(it.prefix) }
        val id=address.removePrefix(source.prefix)
        return when(source) {
            Source.Audius -> {
                val songs=once("https://api.audius.co/v1/playlists/$id/tracks?app_name=FreeWave",::parseAudius)
                val disc=discs[address] ?: Disc(id,songs.firstOrNull()?.album.orEmpty().ifEmpty { "Album" },songs.firstOrNull()?.artist.orEmpty(),source)
                disc to songs.map { it.copy(album=disc.title) }
            }
            Source.Jamendo -> once("https://api.jamendo.com/v3.0/albums/tracks/?client_id=$jamendo&format=json&imagesize=400&id=$id") { parseJamendoAlbum(it) ?: error("Jamendo") }
            Source.YouTube -> error("YouTube")
            Source.SoundCloud -> cloud.album(id)
            Source.Archive -> once("https://archive.org/metadata/$id") { parseArchiveAlbum(id,it) }
        }
    }
}
/** Przeplata listy, żeby pierwsze miejsca z każdej były traktowane jako równie popularne. */
internal fun weave(lists:List<List<Track>>)=(0 until (lists.maxOfOrNull { it.size } ?: 0)).flatMap { i -> lists.mapNotNull { it.getOrNull(i) } }.distinctBy { it.url }
internal val LocalCatalog=staticCompositionLocalOf<Catalog> { error("Brak katalogu") }

/** Stan pobierania: jeszcze trwa, gotowe albo błąd z możliwością ponowienia. */
@Stable
internal class Fetch<T:Any> {
    var value by mutableStateOf<T?>(null)
    var failed by mutableStateOf(false)
    var attempt by mutableStateOf(0)
    val busy get()=value==null && !failed
}
@Composable
internal fun <T:Any> rememberFetch(vararg keys:Any?,load:suspend ()->T):Fetch<T> {
    val fetch=remember(*keys) { Fetch<T>() }
    LaunchedEffect(fetch,fetch.attempt) {
        if(fetch.value!=null) return@LaunchedEffect
        fetch.failed=false
        try { fetch.value=load() } catch(e:CancellationException) { throw e } catch(_:Exception) { fetch.failed=true }
    }
    return fetch
}

/** Link do utworu, playlisty lub profilu, który zagra oficjalny odtwarzacz SoundCloud. */
internal fun soundCloudPlayer(input:String):String? {
    val link=cloudLink(input)?.takeIf { it.startsWith("https://soundcloud.com/") } ?: return null
    return "https://w.soundcloud.com/player/?url=${link.encodeURLParameter()}&color=%23fd037a&auto_play=true&visual=true"
}
internal fun youtubePlayer(id:String)="https://www.youtube.com/embed/$id?playsinline=1"
