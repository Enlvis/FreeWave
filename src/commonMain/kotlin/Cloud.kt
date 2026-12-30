import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.ktor.http.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*

// SoundCloud przeniesiony z MetroWave (SoundCloudWebClient, SoundCloudCatalog, SoundCloudAccount i SoundCloudLoginScreen).

private const val cloudApi="https://api-v2.soundcloud.com"
private val scriptSource=Regex("""<script\b[^>]*?\bsrc\s*=\s*["'](https://a-v2\.sndcdn\.com/assets/[^"']+\.js)["']""")
private val publicId=Regex("""\bclient_id["']?\s*:\s*["']([a-zA-Z0-9]{32})["']""")
private val digits=Regex("[0-9]{1,18}")

/** Odpowiedź SoundCloud inna niż 200. */
internal class CloudError(val status:Int):Exception("SoundCloud HTTP $status")

const val CloudLogin="https://soundcloud.com/signin"
/** Sesja jest czytana tylko ze strony SoundCloud. Okno logowania nie otwiera też innych adresów. */
fun cloudPage(address:String):Boolean {
    val url=runCatching { Url(address) }.getOrNull() ?: return false
    return url.protocol==URLProtocol.HTTPS && url.port==443 && url.user==null && url.password==null && url.host in listOf("soundcloud.com","www.soundcloud.com","m.soundcloud.com","secure.soundcloud.com")
}
/** Sprawdza sesję z ciasteczka albo wklejoną ręcznie. Pusta odpowiedź znaczy, że to nie ona. */
fun cloudToken(value:String):String {
    val plain=value.trim().removePrefix("oauth_token=").removePrefix("OAuth ").trim('"')
    if(plain.length>12000) return ""
    return runCatching { plain.decodeURLPart() }.getOrNull()?.takeIf { Regex("[A-Za-z0-9._~+/=-]{16,4096}").matches(it) }.orEmpty()
}
/** Sesja z nagłówka ciasteczek "a=1; oauth_token=...". */
fun cloudCookie(cookies:String?):String =
    cookies.orEmpty().split(';').map { it.trim() }.firstOrNull { it.startsWith("oauth_token=") }?.let(::cloudToken).orEmpty()

/** Link do SoundCloud bez parametrów śledzących. */
internal fun cloudLink(input:String):String? {
    val raw=input.trim()
    if("soundcloud.com" !in raw || raw.any { it.isWhitespace() }) return null
    val url=runCatching { Url(if("://" in raw) raw else "https://$raw") }.getOrNull() ?: return null
    val path=url.encodedPath.trim('/')
    if(path.isEmpty()) return null
    return when(url.host.lowercase()) {
        "soundcloud.com","www.soundcloud.com","m.soundcloud.com" -> "https://soundcloud.com/$path"
        "on.soundcloud.com" -> "https://on.soundcloud.com/$path"
        else -> null
    }
}

/** SoundCloud nazywa gatunki inaczej niż Audius, a polecane liczą się według nazw z Audius. */
private val cloudGenres=mapOf("hip-hop & rap" to "Hip-Hop/Rap","hip-hop" to "Hip-Hop/Rap","hip hop" to "Hip-Hop/Rap","rap" to "Hip-Hop/Rap","r&b & soul" to "R&B/Soul","r&b" to "R&B/Soul","rnb" to "R&B/Soul",
    "dance & edm" to "Electronic","edm" to "Electronic","electronic" to "Electronic","electronica" to "Electronic","alternative rock" to "Alternative","indie" to "Alternative","lofi" to "Lo-Fi","lo-fi" to "Lo-Fi","jazz & blues" to "Jazz")
private fun genreTag(name:String):String {
    val plain=name.replace(";"," ").trim().take(40)
    return if(plain.isEmpty()) "" else "g:"+(cloudGenres[plain.lowercase()] ?: plain.replaceFirstChar(Char::uppercase))
}
private fun picture(address:String)=address.takeIf { it.startsWith("https://") }.orEmpty().replace("-large.","-t500x500.")

/** Czy SoundCloud oddaje cały utwór. Przy SNIP byłoby 30 sekund, a przy BLOCK nic. */
private fun JsonObject.whole()=text("policy") in listOf("ALLOW","MONETIZE") && text("streamable")!="false" && text("sharing")!="private"
internal fun cloudTrack(row:JsonObject):Track? {
    val id=row.text("id")
    if(!digits.matches(id) || row.text("kind").let { it.isNotEmpty() && it!="track" } || !row.whole()) return null
    val user=row.child("user")
    val label=row.child("publisher_metadata")
    return Track(row.text("title").trim().ifEmpty { t("Bez tytułu") },Source.SoundCloud.prefix+id,
        label?.text("artist").orEmpty().trim().ifEmpty { user?.text("username").orEmpty().trim() },
        label?.text("album_title").orEmpty().trim(),
        picture(row.text("artwork_url").ifEmpty { user?.text("avatar_url").orEmpty() }),
        row.text("permalink_url").takeIf { it.startsWith("https://soundcloud.com/") }.orEmpty(),
        genreTag(row.text("genre")))
}
private fun cloudSet(row:JsonObject):Disc? {
    val id=row.text("id")
    if(!digits.matches(id)) return null
    val user=row.child("user")
    return Disc("set-$id",row.text("title").trim().ifEmpty { "Album" },user?.text("username").orEmpty().trim(),Source.SoundCloud,
        picture(row.text("artwork_url").ifEmpty { row.list("tracks").firstNotNullOfOrNull { it.text("artwork_url").ifEmpty { null } } ?: user?.text("avatar_url").orEmpty() }),row.text("track_count").toIntOrNull() ?: 0)
}
private fun cloudUser(row:JsonObject):Disc? {
    val id=row.text("id")
    return if(!digits.matches(id)) null else Disc("user-$id",row.text("username").trim().ifEmpty { "SoundCloud" },"",Source.SoundCloud,picture(row.text("avatar_url")),row.text("track_count").toIntOrNull() ?: 0)
}

/**
 * Adresy dźwięku od najlepszego. Jeden plik MP3 idzie przed HLS, bo działa z nim korektor na iPhonie i Chromecast.
 * Zaszyfrowane i skrócone wersje są pomijane.
 */
internal fun cloudFormats(row:JsonObject):List<String> {
    if(!row.whole()) return emptyList()
    class Format(val url:String,val hls:Boolean,val mp3:Boolean,val rate:Int)
    return row.child("media")?.list("transcodings").orEmpty().mapNotNull { item ->
        val format=item.child("format") ?: return@mapNotNull null
        val way=format.text("protocol")
        val kind=format.text("mime_type").substringBefore(';')
        val url=item.text("url")
        if(way !in listOf("progressive","hls") || kind !in listOf("audio/mpeg","audio/mp4","audio/aac") || item.text("snipped")=="true" || !url.startsWith("$cloudApi/")) null
        else Format(url,way=="hls",kind=="audio/mpeg",Regex("""(?:^|_)(\d{2,3})k(?:_|$)""").find(item.text("preset"))?.groupValues?.get(1)?.toIntOrNull() ?: 0)
    }.sortedWith(compareBy<Format> { it.hls }.thenBy { !it.mp3 }.thenByDescending { it.rate }).map { it.url }
}

/** Zalogowana osoba. */
internal data class Member(val id:String,val name:String)
/** To, na co wskazuje link: jeden utwór albo playlista lub profil w [disc]. */
internal data class Opened(val disc:Disc?,val songs:List<Track>)

/** Zapytania do SoundCloud. Używa publicznego identyfikatora ze strony soundcloud.com, tak jak MetroWave. */
internal class Cloud(private val web:Web) {
    private val lock=Mutex()
    private var client=""
    /** Identyfikator co jakiś czas się zmienia, więc po odmowie [expired] czytamy go ze strony od nowa. */
    private suspend fun clientId(expired:String=""):String = lock.withLock {
        if(client.isNotEmpty() && client!=expired) return@withLock client
        val page=web.ask("https://soundcloud.com/")
        if(page.status!=200) throw CloudError(page.status)
        // Skrypt z identyfikatorem jest zwykle ostatni.
        for(script in scriptSource.findAll(page.body).map { it.groupValues[1] }.distinct().toList().asReversed()) {
            val code=web.ask(script)
            if(code.status!=200) continue
            client=publicId.find(code.body)?.groupValues?.get(1) ?: continue
            return@withLock client
        }
        error("Brak identyfikatora SoundCloud")
    }
    private fun with(url:String,vararg extra:Pair<String,String>)=URLBuilder(url).apply { for((name,value) in extra) parameters[name]=value }.buildString()
    private suspend fun get(address:String,token:String=""):JsonElement {
        val url=if(address.startsWith("/")) cloudApi+address else address
        // Sesja nie może trafić pod żaden inny adres, także z odpowiedzi serwera.
        require(url.startsWith("$cloudApi/"))
        val id=clientId()
        var answer=web.ask(with(url,"client_id" to id),token)
        if(answer.status==401) {
            val fresh=clientId(id)
            if(fresh!=id) answer=web.ask(with(url,"client_id" to fresh),token)
        }
        if(answer.status!=200) throw CloudError(answer.status)
        return withContext(Dispatchers.Default) { Json.parseToJsonElement(answer.body) }
    }
    private fun rows(page:JsonElement)=if(page is JsonArray) page.mapNotNull { it as? JsonObject } else page.jsonObject.list("collection")
    /** Wszystkie strony listy, aż zbierze się [most] wierszy. */
    private suspend fun all(path:String,token:String="",most:Int=2000):List<JsonObject> {
        val found=ArrayList<JsonObject>()
        val seen=HashSet<String>()
        var next=path
        while(next.isNotEmpty() && seen.add(next) && found.size<most) {
            val page=get(next,token)
            found+=rows(page)
            next=(page as? JsonObject)?.text("next_href").orEmpty().takeIf { it.startsWith("$cloudApi/") }.orEmpty()
        }
        return found.take(most)
    }

    private val memory=LinkedHashMap<String,Any>()
    @Suppress("UNCHECKED_CAST")
    private suspend fun <T:Any> once(key:String,load:suspend ()->T):T {
        memory[key]?.let { return it as T }
        val value=load()
        if(memory.size>=32) memory.remove(memory.keys.first())
        memory[key]=value
        return value
    }
    suspend fun search(query:String):List<Track> = once("q:$query") { rows(get("/search/tracks?limit=30&q=${query.encodeURLParameter()}")).mapNotNull(::cloudTrack).distinctBy { it.url } }
    suspend fun albums(query:String):List<Disc> = once("a:$query") { rows(get("/search/albums?limit=12&q=${query.encodeURLParameter()}")).mapNotNull(::cloudSet).distinctBy { it.id } }
    suspend fun related(id:String):List<Track> = once("r:$id") { rows(get("/tracks/$id/related?limit=40")).mapNotNull(::cloudTrack).distinctBy { it.url } }

    /** Lista ma pełne dane tylko pierwszych utworów. Resztę dociągamy po numerach. */
    private suspend fun fill(tracks:List<JsonObject>,token:String=""):List<Track> {
        val bare=tracks.filter { it.text("permalink_url").isEmpty() }.map { it.text("id") }.filter(digits::matches).distinct()
        val found=bare.chunked(50).flatMap { ids -> rows(get("/tracks?ids=${ids.joinToString("%2C")}",token)) }.associateBy { it.text("id") }
        return tracks.mapNotNull { cloudTrack(found[it.text("id")] ?: it) }.distinctBy { it.url }
    }
    private suspend fun set(id:String,token:String=""):Pair<Disc,List<Track>> {
        val row=get("/playlists/$id?representation=full",token).jsonObject
        return (cloudSet(row) ?: error("SoundCloud")) to fill(row.list("tracks"),token)
    }
    /** [id] to "set-123" albo "user-123". */
    suspend fun album(id:String):Pair<Disc,List<Track>> = once("d:$id") {
        val number=id.substringAfter('-')
        require(digits.matches(number))
        if(id.startsWith("user-")) (cloudUser(get("/users/$number").jsonObject) ?: error("SoundCloud")) to rows(get("/users/$number/tracks?limit=50")).mapNotNull(::cloudTrack)
        else set(number)
    }
    suspend fun open(link:String):Opened = once("l:$link") {
        // Krótki link z telefonu przekierowuje na właściwą stronę.
        val target=if(link.startsWith("https://on.")) cloudLink(web.ask(link).url)?.takeIf { !it.startsWith("https://on.") } ?: error("SoundCloud") else link
        val row=get("/resolve?url=${target.encodeURLParameter()}").jsonObject
        when(row.text("kind")) {
            "track" -> Opened(null,listOf(cloudTrack(row) ?: error("SoundCloud")))
            "playlist" -> cloudSet(row)?.let { Opened(it,fill(row.list("tracks"))) } ?: error("SoundCloud")
            "user" -> cloudUser(row)?.let { Opened(it,album(it.id).second) } ?: error("SoundCloud")
            else -> error("SoundCloud")
        }
    }
    /** Adres dźwięku. Jest podpisany i po pewnym czasie wygasa, więc pytamy o niego przy każdym odtworzeniu. */
    suspend fun stream(id:String):String {
        require(digits.matches(id))
        val row=get("/tracks/$id").jsonObject
        val pass=row.text("track_authorization")
        for(format in cloudFormats(row)) {
            val answer=runCatchingNetwork { get(if(pass.isEmpty()) format else with(format,"track_authorization" to pass)).jsonObject.text("url") }.orEmpty()
            if(answer.startsWith("https://")) return answer
        }
        error("Brak dźwięku")
    }

    suspend fun me(token:String):Member {
        val row=get("/me",token).jsonObject
        val id=row.text("id")
        check(digits.matches(id))
        return Member(id,row.text("username").trim().ifEmpty { "SoundCloud" })
    }
    /** Polubione od najnowszych. */
    suspend fun likes(token:String,person:Member)=all("/users/${person.id}/track_likes?limit=100",token).mapNotNull { cloudTrack(it.child("track") ?: it) }.distinctBy { it.url }
    /** Własne i polubione playlisty z utworami. Playlista, która nie odpowie, zostaje pominięta. */
    suspend fun playlists(token:String,person:Member):List<Pair<Disc,List<Track>>> = coroutineScope {
        val sets=all("/users/${person.id}/playlists/liked_and_owned?limit=50",token,100).mapNotNull { cloudSet(it.child("playlist") ?: it) }.distinctBy { it.id }
        sets.chunked(4).flatMap { part -> part.map { async { runCatchingNetwork { set(it.id.removePrefix("set-"),token) } } }.awaitAll() }.filterNotNull()
    }
}
internal val LocalCloud=staticCompositionLocalOf<Cloud?> { null }

/** Konto SoundCloud: logowanie i dokładanie polubionych oraz playlist do biblioteki. */
@Stable
internal class Account(private val player:Player,private val cloud:Cloud) {
    var busy by mutableStateOf(false); private set
    var problem by mutableStateOf(""); private set
    /** Sesja do sprawdzenia albo pusty tekst, który prosi o samą synchronizację. */
    private val asks=Channel<String>(Channel.CONFLATED)
    fun enter(value:String) {
        val token=cloudToken(value)
        if(token.isEmpty()) problem=t("To nie wygląda na token SoundCloud.") else { problem=""; asks.trySend(token) }
    }
    fun refresh() { problem=""; asks.trySend("") }
    fun leave() { player.leaveCloud(); problem="" }
    /** Działa przez cały czas w App, więc zamknięcie okna niczego nie przerywa. */
    suspend fun live() {
        if(player.cloud.isNotEmpty()) work("")
        for(token in asks) work(token)
    }
    private suspend fun work(fresh:String) {
        val token=fresh.ifEmpty { player.cloud }
        if(token.isEmpty()) return
        busy=true
        try {
            val person=cloud.me(token)
            if(fresh.isNotEmpty()) player.joinCloud(fresh,person.name)
            val likes=cloud.likes(token,person)
            val lists=cloud.playlists(token,person)
            // Ktoś mógł się w tym czasie wylogować.
            if(player.cloud==token) player.bring(likes,lists)
            problem=""
        } catch(e:CancellationException) { throw e }
        catch(e:Exception) {
            val refused=(e as? CloudError)?.status==401
            if(refused && fresh.isEmpty() && player.cloud==token) player.leaveCloud()
            problem=if(refused) (if(fresh.isEmpty()) t("Sesja SoundCloud wygasła. Zaloguj się ponownie.") else t("SoundCloud odrzucił logowanie. Spróbuj ponownie.")) else t("SoundCloud nie odpowiada. Spróbuj później.")
        } finally { busy=false }
    }
}

/** Okno SoundCloud z Ustawień. */
@Composable
internal fun ColumnScope.CloudPopup(player:Player,nav:Nav,close:()->Unit) {
    val account=nav.account
    val gap=Modifier.height(12.dp)
    val busy=account?.busy==true
    val wrong=account?.problem.orEmpty()
    PopupTitle(Brand.soundCloud.icon,Brand.soundCloud.color,"SoundCloud",close)
    if(player.cloud.isNotEmpty()) {
        Note(t("Zalogowano jako")+" "+player.cloudName)
        Spacer(gap)
        Note(if(busy) t("Pobieram polubione i playlisty…") else t("Polubione i playlisty z konta są w Bibliotece. Zmiany z FreeWave nie trafiają na SoundCloud."))
        if(wrong.isNotEmpty()) { Spacer(gap); Note(wrong,true) }
        Row(Modifier.fillMaxWidth().padding(top=18.dp),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            PopupButton(t("Wyloguj"),false,Modifier.weight(1f)) { account?.leave() }
            PopupButton(t("Synchronizuj"),true,Modifier.weight(1f),!busy) { account?.refresh() }
        }
        return
    }
    val window=player.audio.canLogin
    var typing by remember { mutableStateOf(!window) }
    var token by remember { mutableStateOf("") }
    Note(t("Wyszukiwarka i linki działają bez konta. Po zalogowaniu Twoje polubione i playlisty pojawią się w Bibliotece."))
    if(!typing) { Spacer(gap); Note(t("W oknie logowania użyj e-maila i hasła. Jeśli logujesz się przez Google, Apple albo Facebooka, wybierz „Mam token”.")) }
    if(typing) {
        Spacer(gap)
        Note(t("Zaloguj się na soundcloud.com w przeglądarce i skopiuj wartość ciasteczka oauth_token. Nikomu jej nie pokazuj, bo daje dostęp do konta."))
        Spacer(gap); Entry(token,{ token=it },"oauth_token",secret=true) { account?.enter(token) }
    }
    if(wrong.isNotEmpty()) { Spacer(gap); Note(wrong,true) }
    if(busy) { Spacer(gap); Note(t("Sprawdzam konto…")) }
    Row(Modifier.fillMaxWidth().padding(top=18.dp),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
        if(window) PopupButton(if(typing) t("Wróć") else t("Mam token"),false,Modifier.weight(1f),!busy) { typing=!typing }
        if(typing) PopupButton(t("Połącz"),true,Modifier.weight(1f),!busy && token.isNotBlank()) { account?.enter(token) }
        else PopupButton(t("Zaloguj się"),true,Modifier.weight(1f),!busy) { player.audio.login { value -> if(value.isNotEmpty()) account?.enter(value) } }
    }
}
