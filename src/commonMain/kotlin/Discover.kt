import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import io.ktor.client.*
import io.ktor.client.plugins.*
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import kotlinx.coroutines.*
import kotlinx.serialization.json.*

/** Kanały "Artysta - Topic" mają zamiast teledysku nieruchomą okładkę płyty, więc idą na początek. */
internal fun coversFirst(found:List<Video>)=found.sortedByDescending { it.channel.endsWith(" - Topic") }
internal data class Video(val id:String,val title:String,val channel:String="")
internal fun parseVideos(body:String) = Json.parseToJsonElement(body).jsonArray.take(30).mapNotNull {
    val obj=it.jsonObject
    val id=obj["videoId"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
    if(!Regex("[a-zA-Z0-9_-]{11}").matches(id)) return@mapNotNull null
    Video(id,obj["title"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null,(obj["author"] as? JsonPrimitive)?.contentOrNull.orEmpty())
}

internal fun youtubeId(input:String):String? {
    val raw=input.trim()
    val valid=Regex("[a-zA-Z0-9_-]{11}")
    if(valid.matches(raw)) return raw
    val url=runCatching { Url(if("://" in raw) raw else "https://$raw") }.getOrNull() ?: return null
    if(url.protocol !in listOf(URLProtocol.HTTP,URLProtocol.HTTPS)) return null
    val parts=url.encodedPath.trim('/').split('/')
    val id=when(url.host.lowercase()) {
        "youtu.be" -> parts.singleOrNull()
        "youtube.com","www.youtube.com","music.youtube.com","m.youtube.com" -> when(parts.first()) {
            "watch" -> url.parameters["v"]
            "shorts","embed","live" -> parts.getOrNull(1)
            else -> null
        }
        else -> null
    }
    return id?.takeIf(valid::matches)
}

internal fun validHost(host:String)=Regex("https://[a-zA-Z0-9.-]+(:[0-9]{1,5})?").matches(host.trim().trimEnd('/'))

/** Wynik wyszukiwania: lista filmów albo komunikat dla użytkownika. */
private suspend fun findVideos(host:String,query:String):Pair<List<Video>,String> {
    val client=HttpClient { followRedirects=false; install(HttpTimeout) { requestTimeoutMillis=12000 } }
    return try {
        val response=client.get("${host.trim().trimEnd('/')}/api/v1/search") { parameter("q",query); parameter("type","video") }
        if(response.status.value!=200) error("HTTP")
        coversFirst(parseVideos(response.bodyAsText())).let { it to if(it.isEmpty()) t("Brak wyników w YouTube.") else "" }
    } catch(e:CancellationException) { throw e }
    catch(_:Exception) { emptyList<Video>() to t("Serwer Invidious nie odpowiedział. Sprawdź adres w Ustawieniach.") }
    finally { client.close() }
}

@Composable
internal fun SearchScreen(player:Player,nav:Nav,embed:((String)->Unit)?) {
    val handler=LocalUriHandler.current
    val catalog=LocalCatalog.current
    val query=nav.query.trim()
    val wide=wide
    val columns=if(wide) LocalColumns.current.coerceAtMost(4) else 2
    var note by remember(query) { mutableStateOf("") }
    fun open(url:String) { try { handler.openUri(url) } catch(_:Exception) { note=t("Nie można otworzyć linku.") } }
    val tube=player.audio.tube!=null
    fun watch(id:String) { if(embed!=null) embed(youtubePlayer(id)) else open("https://www.youtube.com/watch?v=$id") }
    val video=remember(query) { youtubeId(query).takeIf { "youtu" in query } }
    val sound=remember(query) { cloudLink(query) }
    // Serwisy pytamy dopiero, gdy użytkownik przestanie pisać.
    var asked by remember { mutableStateOf("") }
    LaunchedEffect(query) { if(query.length<2 || video!=null || sound!=null) asked="" else { delay(450); asked=query } }

    Screen(t("Przeglądaj"),actions={ if(!wide) GlassTap(Glyph.gear,t("Ustawienia")) { nav.open(Kind.Settings) } }) {
        item(key="search") { SearchField(nav,Modifier.widthIn(max=660.dp).fillMaxWidth().padding(horizontal=20.dp)) }
        if(query.isEmpty()) {
            item { Heading(t("Gatunki")) }
            items(genres.indices.chunked(columns)) { pair ->
                Row(Modifier.padding(horizontal=20.dp).padding(bottom=14.dp),horizontalArrangement=Arrangement.spacedBy(14.dp)) {
                    pair.forEach { i ->
                        Box(Modifier.weight(1f).arrive(i).aspectRatio(1.6f).press { nav.open(Kind.Genre,genres[i].label) }.clip(RoundedCornerShape(18.dp))) {
                            GenreArt(genres[i],Modifier.fillMaxSize())
                            Text(t(genres[i].label),Modifier.align(Alignment.BottomStart).padding(13.dp),color=Color.White,fontWeight=FontWeight.Bold,fontSize=16.sp)
                        }
                    }
                    repeat(columns-pair.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            return@Screen
        }
        if(video!=null && tube) {
            item(key="film") {
                val found=rememberFetch(video) { catalog.tube(video) }
                // Bez opisu film i tak zagra, tylko nie znamy jego nazwy.
                val song=found.value ?: if(found.failed) tubeTrack(video,"YouTube","") else null
                Column(Modifier.padding(top=12.dp)) {
                    if(song==null) Waiting(found,"") else {
                        SongRow(player,nav,song) { player.play(listOf(song),song,from="YouTube") }
                        Row(Modifier.padding(horizontal=20.dp,vertical=16.dp),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                            Pill(t("Odtwórz"),Glyph.play,true,Modifier.weight(1f)) { player.play(listOf(song),song,from="YouTube") }
                            Pill(t("Do kolejki"),Glyph.queue,false,Modifier.weight(1f)) { player.enqueue(song) }
                        }
                        Text(t("Film gra w oficjalnym odtwarzaczu YouTube, który musi być widoczny. Po wyjściu z aplikacji muzyka się zatrzyma."),Modifier.padding(horizontal=20.dp),color=Tone.muted,fontSize=14.sp,lineHeight=19.sp)
                    }
                }
            }
            return@Screen
        }
        if(sound!=null) {
            item(key="sound") { Sound(player,nav,sound,embed) }
            return@Screen
        }
        if(video!=null) {
            val service="YouTube"
            item {
                Column(Modifier.padding(horizontal=20.dp,vertical=16.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Tone.raised).padding(22.dp)) {
                    Text(t("Link z")+" $service",fontWeight=FontWeight.Bold,fontSize=20.sp)
                    Text(if(embed!=null) (if(english) "Plays in a window with the official $service player, outside the queue." else "Zagra w oknie z oficjalnym odtwarzaczem $service, poza kolejką.") else t("Otworzy się w przeglądarce."),Modifier.padding(top=4.dp,bottom=18.dp),color=Tone.muted,lineHeight=22.sp)
                    Pill(t("Odtwórz"),Glyph.play,true,Modifier.fillMaxWidth()) { watch(video) }
                    if(note.isNotEmpty()) Text(note,Modifier.padding(top=12.dp),color=Tone.accentSoft)
                }
            }
            return@Screen
        }
        item(key="filters") { Filters(nav) }
        fun shows(name:String)=nav.filter.isEmpty() || nav.filter==name
        val single=nav.filter.isNotEmpty()
        val mine=player.newest.filter { s -> listOf(s.name,s.artist,s.album).any { it.contains(query,true) } }
        if(shows("Biblioteka")) {
            if(mine.isNotEmpty()) {
                item { Heading(t("W Twojej bibliotece")) }
                items(if(single) mine else mine.take(4),key={it.url}) { song -> SongRow(player,nav,song) { player.play(mine,song,from=t("Wyniki wyszukiwania")) } }
            } else if(single) item { Text(t("Nie masz takiego utworu."),Modifier.padding(horizontal=20.dp,vertical=24.dp),color=Tone.muted) }
        }
        if(nav.filter=="SoundCloud") item(key="soundcloud-albums") { Discs(player,nav,Source.SoundCloud,asked) { catalog.cloud.albums(asked) } }
        if(shows("SoundCloud")) item(key="soundcloud") { Songs(player,nav,Source.SoundCloud,asked,single) { catalog.cloud.search(asked) } }
        if(!single) item(key="soundcloud-albums") { Discs(player,nav,Source.SoundCloud,asked) { catalog.cloud.albums(asked) } }
        if(nav.filter=="Audius") item(key="audius-albums") { Discs(player,nav,Source.Audius,asked) { catalog.audiusAlbums(asked) } }
        if(shows("Audius")) item(key="audius") {
            Songs(player,nav,Source.Audius,asked,single) { catalog.audius(asked) }
        }
        if(!single) item(key="audius-albums") { Discs(player,nav,Source.Audius,asked) { catalog.audiusAlbums(asked) } }
        val jamendo:LazyListScope.()->Unit={ if(validKey(player.jamendo)) item(key="jamendo-albums") { Discs(player,nav,Source.Jamendo,asked) { catalog.jamendoAlbums(asked,player.jamendo) } } }
        if(nav.filter=="Jamendo") jamendo()
        if(shows("Jamendo")) item(key="jamendo") {
            if(validKey(player.jamendo)) Songs(player,nav,Source.Jamendo,asked,single) { catalog.jamendo(asked,player.jamendo) }
            else if(single) Column { Spacer(Modifier.height(16.dp)); LinkRow(Glyph.link,t("Podłącz Jamendo"),t("Wklej darmowy klucz w Ustawieniach")) { nav.open(Kind.Settings) } }
        }
        if(!single) jamendo()
        if(shows("Internet Archive")) item(key="archive") { Albums(player,nav,asked,single) { catalog.archive(asked) } }
        if(shows("YouTube")) item(key="youtube") { Videos(player,nav,asked,::watch) { open("https://www.youtube.com/results?search_query=${query.encodeURLParameter()}") } }
        if(!single) item(key="spotify") { LinkRow(Brand.spotify.icon,t("Szukaj w Spotify"),t("Otwiera Spotify")) { open("https://open.spotify.com/search/${query.encodeURLParameter()}") } }
        if(note.isNotEmpty()) item { Text(note,Modifier.padding(horizontal=20.dp,vertical=16.dp),color=Tone.muted) }
    }
}

/** Wklejony link SoundCloud. Gdy nie da się go zagrać w kolejce, zostaje oficjalny odtwarzacz. */
@Composable
private fun Sound(player:Player,nav:Nav,link:String,embed:((String)->Unit)?) {
    val catalog=LocalCatalog.current
    val handler=LocalUriHandler.current
    val found=rememberFetch(link) { catalog.cloud.open(link) }
    val disc=found.value?.disc
    val songs=found.value?.songs.orEmpty()
    Column(Modifier.padding(top=12.dp)) {
        if(songs.isEmpty()) {
            if(found.busy) { Waiting(found,""); return@Column }
            Column(Modifier.padding(horizontal=20.dp,vertical=4.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Tone.raised).padding(22.dp)) {
                Text(t("Link z")+" SoundCloud",fontWeight=FontWeight.Bold,fontSize=20.sp)
                Text(t("SoundCloud nie oddaje tego linku w całości, więc otworzy się w jego odtwarzaczu, poza kolejką."),Modifier.padding(top=4.dp,bottom=18.dp),color=Tone.muted,lineHeight=22.sp)
                val page=soundCloudPlayer(link)
                Pill(t("Odtwórz"),Glyph.play,true,Modifier.fillMaxWidth()) { if(embed!=null && page!=null) embed(page) else runCatching { handler.openUri(link) } }
            }
            return@Column
        }
        val title=disc?.title ?: "SoundCloud"
        if(disc!=null) GroupRow({ Picture(player,disc.cover,disc.title,it) },disc.title,songCount(songs.size),RoundedCornerShape(10.dp)) { nav.open(Kind.Online,disc.key) }
        else SongRow(player,nav,songs.first()) { player.play(songs,songs.first(),from=title) }
        Row(Modifier.padding(horizontal=20.dp,vertical=16.dp),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            Pill(t("Odtwórz"),Glyph.play,true,Modifier.weight(1f)) { player.play(songs,songs.first(),from=title) }
            Pill(t("Do kolejki"),Glyph.queue,false,Modifier.weight(1f)) { songs.forEach(player::enqueue) }
        }
    }
}

/** Wybór serwisu nad wynikami. */
@Composable
private fun Filters(nav:Nav) {
    val row=rememberLazyListState()
    LazyRow(Modifier.padding(top=16.dp).grab(row),row,contentPadding=PaddingValues(horizontal=20.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        items(listOf("Wszystko","Biblioteka","SoundCloud","Audius","Internet Archive","Jamendo","YouTube")) { name ->
            val value=if(name=="Wszystko") "" else name
            val on=nav.filter==value
            Box(Modifier.heightIn(min=38.dp).semantics { selected=on }.press { nav.filter=value }.clip(CircleShape).background(if(on) Tone.accent else Color.White.copy(.10f)).padding(horizontal=16.dp),contentAlignment=Alignment.Center) {
                Text(t(name),fontSize=14.sp,fontWeight=FontWeight.SemiBold,color=Color.White,maxLines=1)
            }
        }
    }
}

/** Wyniki z jednego serwisu. Na liście wszystkich widać tylko kilka pierwszych. */
@Composable
private fun <T:Any> Results(title:String,query:String,single:Boolean,open:()->Unit,load:suspend ()->List<T>,row:@Composable (T,List<T>)->Unit) {
    if(query.isEmpty()) return
    val found=rememberFetch(title,query,load=load)
    val all=found.value.orEmpty()
    // Pusty serwis nie zajmuje miejsca wśród wyników z innych.
    if(!single && found.value!=null && all.isEmpty()) return
    Column {
        Heading(title,if(!single && all.size>4) open else null)
        if(all.isEmpty()) Waiting(found,t("Brak wyników")) else (if(single) all else all.take(4)).forEach { row(it,all) }
    }
}
@Composable
private fun Songs(player:Player,nav:Nav,source:Source,query:String,single:Boolean,load:suspend ()->List<Track>) =
    Results(source.label,query,single,{ nav.filter=source.label },load) { song,all -> SongRow(player,nav,song) { player.play(all,song,from=source.label) } }

@Composable
private fun Albums(player:Player,nav:Nav,query:String,single:Boolean,load:suspend ()->List<Disc>) =
    Results(Source.Archive.label,query,single,{ nav.filter=Source.Archive.label },load) { item,_ ->
        GroupRow({ Picture(player,item.cover,item.title,it) },item.title,item.artist.ifEmpty { "Album" },RoundedCornerShape(10.dp)) { nav.open(Kind.Online,item.key) }
    }

/** Albumy z serwisu jako okładki przewijane w bok. */
@Composable
private fun Discs(player:Player,nav:Nav,source:Source,query:String,load:suspend ()->List<Disc>) {
    if(query.isEmpty()) return
    val found=rememberFetch(source,query,load=load).value.orEmpty()
    if(found.isEmpty()) return
    val row=rememberLazyListState()
    Column {
        Heading(albumsFrom(source))
        LazyRow(Modifier.grab(row),row,contentPadding=PaddingValues(horizontal=20.dp),horizontalArrangement=Arrangement.spacedBy(14.dp)) {
            items(found,key={ it.key }) { disc ->
                Column(Modifier.width(142.dp).press(label=disc.title) { nav.open(Kind.Online,disc.key) }) {
                    Picture(player,disc.cover,disc.title,Modifier.size(142.dp).clip(RoundedCornerShape(14.dp)))
                    Text(disc.title,Modifier.padding(top=8.dp),maxLines=1,overflow=TextOverflow.Ellipsis,fontSize=14.sp,lineHeight=18.sp,fontWeight=FontWeight.Medium)
                    Text(listOf(disc.artist,if(disc.count>0) songCount(disc.count) else "").filter { it.isNotEmpty() }.joinToString(", "),maxLines=1,overflow=TextOverflow.Ellipsis,color=Tone.muted,fontSize=13.sp,lineHeight=17.sp)
                }
            }
        }
    }
}

@Composable
private fun Videos(player:Player,nav:Nav,query:String,watch:(String)->Unit,site:()->Unit) {
    val host=player.host
    var results by remember(query,host) { mutableStateOf(emptyList<Video>()) }
    var message by remember(query,host) { mutableStateOf("") }
    val ready=validHost(host)
    LaunchedEffect(query,host) {
        if(query.isEmpty() || !ready) return@LaunchedEffect
        message=t("Szukam w YouTube…")
        val (found,info)=findVideos(host,query)
        results=found; message=info
    }
    Column {
        Heading(t("YouTube i Spotify"))
        if(player.audio.tube!=null) {
            val songs=remember(results) { results.map { tubeTrack(it.id,it.title,it.channel) } }
            songs.forEach { song -> SongRow(player,nav,song) { player.play(songs,song,from="YouTube") } }
        } else results.forEach { video -> LinkRow(Glyph.play,video.title,null) { watch(video.id) } }
        if(message.isNotEmpty()) Text(message,Modifier.padding(horizontal=20.dp,vertical=10.dp),color=Tone.muted,lineHeight=22.sp)
        LinkRow(Brand.youtube.icon,t("Szukaj w YouTube"),t("Otwiera YouTube. Skopiowany link zagra tutaj"),site)
    }
}

@Composable
private fun LinkRow(icon:ImageVector,title:String,info:String?,action:()->Unit) {
    Row(Modifier.fillMaxWidth().clickable(role=Role.Button,onClick=action).padding(horizontal=20.dp,vertical=9.dp),verticalAlignment=Alignment.CenterVertically) {
        val brand=listOf(Brand.spotify,Brand.youtube).firstOrNull { it.icon===icon }
        Box(Modifier.size(46.dp).clip(RoundedCornerShape(12.dp)).background(brand?.color ?: Tone.raised),contentAlignment=Alignment.Center) { Icon(icon,null,Modifier.size(if(brand!=null) 26.dp else 20.dp),tint=if(brand!=null) Color.White else Tone.accentSoft) }
        Column(Modifier.weight(1f).padding(start=14.dp)) {
            Text(title,maxLines=2,overflow=TextOverflow.Ellipsis,fontSize=16.sp,lineHeight=20.sp)
            if(info!=null) Text(info,color=Tone.muted,fontSize=14.sp,lineHeight=18.sp)
        }
    }
}
