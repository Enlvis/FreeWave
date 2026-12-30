import java.net.HttpURLConnection
import java.net.URI
import javafx.application.Platform
import kotlin.test.*
import kotlinx.coroutines.*
import kotlinx.serialization.json.*

/** Prawdziwy SoundCloud. Potrzebuje internetu, więc działa tylko z CLOUD=1. */
class CloudLiveTest {
    private fun note(text:String)=println("::notice::$text")
    @Test fun playsFromSoundCloud() {
        if(System.getenv("CLOUD")!="1") return
        runBlocking {
            val kinds=LinkedHashMap<String,Int>()
            val names=HashMap<String,String>()
            var last=""
            val spy=object:Web by Internet {
                override suspend fun ask(url:String,token:String):Answer = Internet.ask(url,token).also { answer ->
                    names[url.substringBefore('?')]?.let { last=it }
                    if(answer.status!=200) note("${answer.status} ${url.substringBefore('?')}")
                    if(Regex(".*/tracks/\\d+\\?.*").matches(url)) Json.parseToJsonElement(answer.body).jsonObject.child("media")?.list("transcodings").orEmpty().forEach { row -> val name=row.text("preset")+" "+row.child("format")?.text("protocol"); names[row.text("url").substringBefore('?')]=name; kinds[name]=(kinds[name] ?: 0)+1 }
                }
            }
            val cloud=Cloud(spy)
            val songs=cloud.search("lofi")
            note("utwory: ${songs.size}, pierwszy: ${songs.firstOrNull()}")
            assertTrue(songs.size>5)
            val discs=cloud.albums("night")
            note("albumy: ${discs.size}, pierwszy z utworami: ${discs.firstOrNull()?.let { cloud.album(it.id).second.size }} z ${discs.firstOrNull()?.count}")
            note("podobne: ${cloud.related(songs.first().url.removePrefix("sc:")).size}")
            note("link: ${cloud.open(songs.first().link).songs.single().url==songs.first().url}")
            var good=0
            val presets=HashMap<String,String>()
            val links=songs.take(8).mapNotNull { song -> runCatching { cloud.stream(song.url.removePrefix("sc:")) }.onFailure { note("${song.link}: $it") }.getOrNull()?.also { presets[it]=last } }
            for(link in links) {
                val page=URI(link).toURL().openConnection() as HttpURLConnection
                val size=page.inputStream.use { it.readNBytes(40000).size }
                note("${page.responseCode} ${page.contentType} $size B, ${if(".m3u8" in link) "HLS" else "plik"}, ${URI(link).host}")
                if(page.responseCode==200 && size>0) good++
            }
            note("formaty: $kinds")
            note("lista: "+URI(links.first()).toURL().readText().lines().take(9).joinToString(" ") { it.replace(Regex("https://\\S+")) { m -> m.value.substringBefore('?').takeLast(40) } })
            // Telewizor z Google Cast pobiera strumień z innej strony, więc serwer musi mu na to pozwolić.
            val far=java.net.http.HttpClient.newHttpClient().send(java.net.http.HttpRequest.newBuilder(URI(links.first())).header("Origin","https://www.gstatic.com").build(),java.net.http.HttpResponse.BodyHandlers.discarding())
            note("dla Chromecast: ${far.headers().map().filterKeys { "allow" in it }}")
            if(windows) note("dekoder AAC w systemie: "+listOf("msmpeg2adec.dll","MSAudDecMFT.dll").map { "$it ${java.io.File(System.getenv("WINDIR"),"System32/$it").exists()}" })
            assertEquals(8,good)
            Platform.startup { Platform.setImplicitExit(false) }
            val audio=DesktopAudio()
            var played=0
            val each=links.groupBy { presets[it] }.values.flatMap { it.take(2) }
            for(link in each) {
                audio.start(link)
                for(i in 1..60) if(audio.time<1 && !audio.failed) delay(500)
                note("${presets[link]} gra ${audio.time} s z ${audio.duration}, ${audio.problem.ifEmpty { "bez błędu" }}")
                if(audio.time>=1) played++
            }
            assertEquals(each.size,played)
            audio.stop()
        }
    }
}
