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
import androidx.compose.ui.semantics.Role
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

internal data class Video(val id:String,val title:String)
internal fun parseVideos(body:String) = Json.parseToJsonElement(body).jsonArray.take(30).mapNotNull {
    val obj=it.jsonObject
    val id=obj["videoId"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
    if(!Regex("[a-zA-Z0-9_-]{11}").matches(id)) return@mapNotNull null
    Video(id,obj["title"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null)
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
        parseVideos(response.bodyAsText()).let { it to if(it.isEmpty()) "Brak wyników w YouTube." else "" }
    } catch(e:CancellationException) { throw e }
    catch(_:Exception) { emptyList<Video>() to "Serwer Invidious nie odpowiedział. Sprawdź adres w ustawieniach konta." }
    finally { client.close() }
}

private val genres=listOf("Pop","Elektronika","R&B","Jazz","Hip-hop","Rock","Indie","Ambient")

@Composable
internal fun SearchScreen(player:Player,nav:Nav,youtube:((String)->Unit)?) {
    val handler=LocalUriHandler.current
    val query=nav.query.trim()
    val host=player.host
    var results by remember(query,host) { mutableStateOf(emptyList<Video>()) }
    var message by remember(query,host) { mutableStateOf("") }
    val id=remember(query) { youtubeId(query) }
    val ready=validHost(host)
    fun open(url:String) { try { handler.openUri(url) } catch(_:Exception) { message="Nie można otworzyć linku." } }
    fun watch(video:String) { if(youtube!=null) youtube(video) else open("https://www.youtube.com/watch?v=$video") }
    LaunchedEffect(query,host) {
        if(query.length<2 || id!=null || !ready) return@LaunchedEffect
        delay(500)
        message="Szukam w YouTube…"
        val (found,info)=findVideos(host,query)
        results=found; message=info
    }
    val mine=if(query.isEmpty() || id!=null) emptyList() else player.newest.filter { s -> listOf(s.name,s.artist,s.album).any { it.contains(query,true) } }
    Screen("Przeglądaj",actions={ GlassTap(Glyph.user,"Konto") { nav.open(Kind.Account) } }) {
        item(key="search") { SearchField(nav,Modifier.fillMaxWidth().padding(horizontal=20.dp)) }
        if(query.isEmpty()) {
            item { Heading("Gatunki") }
            items(genres.indices.chunked(2)) { pair ->
                Row(Modifier.padding(horizontal=20.dp).padding(bottom=14.dp),horizontalArrangement=Arrangement.spacedBy(14.dp)) {
                    pair.forEach { i ->
                        Box(Modifier.weight(1f).aspectRatio(1.6f).press { nav.query=genres[i] }.clip(RoundedCornerShape(18.dp))) {
                            Artwork(60+i,Modifier.fillMaxSize())
                            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent,Color.Black.copy(.7f)))))
                            Text(genres[i],Modifier.align(Alignment.BottomStart).padding(13.dp),color=Color.White,fontWeight=FontWeight.Bold,fontSize=16.sp)
                        }
                    }
                }
            }
            return@Screen
        }
        if(id!=null) {
            item {
                Column(Modifier.padding(horizontal=20.dp,vertical=10.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Tone.raised).padding(22.dp)) {
                    Text("Link z YouTube",fontWeight=FontWeight.Bold,fontSize=20.sp)
                    Text(if(youtube!=null) "Film otworzy się w FreeWave." else "Film otworzy się w przeglądarce.",Modifier.padding(top=4.dp,bottom=18.dp),color=Tone.muted)
                    Pill("Odtwórz",Glyph.play,true,Modifier.fillMaxWidth()) { watch(id) }
                }
            }
        } else {
            if(mine.isNotEmpty()) {
                item { Heading("W Twojej bibliotece") }
                items(mine.take(20),key={it.url}) { song -> SongRow(player,nav,song) { player.play(mine,song,from="Wyniki wyszukiwania") } }
            }
            if(results.isNotEmpty()) {
                item { Heading("YouTube") }
                items(results,key={"yt"+it.id}) { video -> LinkRow(Glyph.play,video.title,null) { watch(video.id) } }
            }
            val words=query.encodeURLParameter()
            item { Heading("Szukaj dalej") }
            item { LinkRow(Glyph.link,"Szukaj w YouTube","Otwiera YouTube") { open("https://www.youtube.com/results?search_query=$words") } }
            item { LinkRow(Glyph.link,"Szukaj w Spotify","Otwiera Spotify") { open("https://open.spotify.com/search/$words") } }
            if(!ready) item { LinkRow(Glyph.search,"Włącz wyniki w aplikacji","Podaj serwer Invidious w ustawieniach konta") { nav.open(Kind.Account) } }
        }
        if(message.isNotEmpty()) item { Text(message,Modifier.padding(horizontal=20.dp,vertical=16.dp),color=Tone.muted,lineHeight=22.sp) }
    }
}

@Composable
private fun LinkRow(icon:ImageVector,title:String,info:String?,action:()->Unit) {
    Row(Modifier.fillMaxWidth().clickable(role=Role.Button,onClick=action).padding(horizontal=20.dp,vertical=9.dp),verticalAlignment=Alignment.CenterVertically) {
        Box(Modifier.size(46.dp).clip(RoundedCornerShape(12.dp)).background(Tone.raised),contentAlignment=Alignment.Center) { Icon(icon,null,Modifier.size(20.dp),tint=Tone.accentSoft) }
        Column(Modifier.weight(1f).padding(start=14.dp)) {
            Text(title,maxLines=2,overflow=TextOverflow.Ellipsis,fontSize=16.sp,lineHeight=20.sp)
            if(info!=null) Text(info,color=Tone.muted,fontSize=14.sp,lineHeight=18.sp)
        }
    }
}
