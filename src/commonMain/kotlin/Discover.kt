import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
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

@Composable
fun Discover(query:String,youtube:((String)->Unit)?,host:String,settings:()->Unit) {
    val handler=LocalUriHandler.current
    val scope=rememberCoroutineScope()
    var results by remember(query) { mutableStateOf(emptyList<Video>()) }
    var message by remember(query) { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    fun open(url:String) {
        try { handler.openUri(url) } catch(_:Exception) { message="Nie można otworzyć linku." }
    }
    fun play(id:String) {
        if(youtube!=null) youtube(id) else open("https://www.youtube.com/watch?v=$id")
    }
    val id=remember(query) { youtubeId(query) }
    if(id!=null) {
        if(host.isBlank()) { TextButton(settings) { Text("Skonfiguruj wyszukiwanie Invidious") }; return }
    Button({play(id)},Modifier.fillMaxWidth()) { Text("Odtwórz w YouTube") }
        return
    }
    val encoded=query.trim().encodeURLParameter()
    Row {
        TextButton({open("https://open.spotify.com/search/$encoded")},enabled=query.isNotBlank()) { Text("Spotify ↗") }
        TextButton({open("https://www.youtube.com/results?search_query=$encoded")},enabled=query.isNotBlank()) { Text("YouTube ↗") }
    }
    if(host.isBlank()) { TextButton(settings) { Text("Skonfiguruj wyszukiwanie Invidious") }; return }
    Button({
        val base=host.trim().trimEnd('/')
        if(!Regex("https://[a-zA-Z0-9.-]+(:[0-9]{1,5})?").matches(base)) {
            message="Podaj adres HTTPS serwera Invidious."
            return@Button
        }
        busy=true
        results=emptyList()
        message=""
        scope.launch {
            val client=HttpClient { followRedirects=false; install(HttpTimeout) { requestTimeoutMillis=12000 } }
            try {
                val response=client.get("$base/api/v1/search") { parameter("q",query); parameter("type","video") }
                if(response.status.value!=200) error("HTTP")
                results=parseVideos(response.bodyAsText())
                if(results.isEmpty()) message="Brak wyników."
            } catch(e:CancellationException) { throw e }
            catch(_:Exception) { message="Serwer nie zwrócił wyników. Otwórz YouTube lub zmień serwer." }
            finally { client.close(); busy=false }
        }
    },enabled=!busy && query.isNotBlank() && host.isNotBlank()) {
        Text(if(busy) "Szukam…" else "Szukaj przez Invidious")
    }
    if(message.isNotEmpty()) Text(message)
    LazyColumn(Modifier.heightIn(max=200.dp)) {
        items(results) { video ->
            TextButton({play(video.id)}) { Text(video.title) }
        }
    }
}

