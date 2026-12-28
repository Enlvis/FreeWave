import io.ktor.client.*
import io.ktor.client.plugins.*
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.*
import kotlin.math.abs

internal enum class LyricsState { Loading,Missing,Failed }

/** Wybiera tekst dla nagrania o tej samej długości. Tekst z czasem wygrywa ze zwykłym. */
internal fun pickLyrics(body:String,seconds:Double):String {
    fun JsonObject.text(key:String)=(this[key] as? JsonPrimitive)?.contentOrNull.orEmpty()
    val near=Json.parseToJsonElement(body).jsonArray.mapNotNull { it as? JsonObject }
        .filter { row -> (row["duration"] as? JsonPrimitive)?.doubleOrNull?.let { abs(it-seconds)<=4 } == true }
        .sortedBy { row -> abs((row["duration"] as JsonPrimitive).double-seconds) }
    return near.firstNotNullOfOrNull { it.text("syncedLyrics").ifBlank { null } }
        ?: near.firstNotNullOfOrNull { it.text("plainLyrics").ifBlank { null } }.orEmpty()
}

/** Pyta otwartą bazę LRCLIB. Wysyła tylko tytuł i artystę. */
internal suspend fun findLyrics(song:Track,seconds:Double):String {
    val client=HttpClient { install(HttpTimeout) { requestTimeoutMillis=12000 } }
    try {
        val response=client.get("https://lrclib.net/api/search") {
            header(HttpHeaders.UserAgent,"FreeWave/$AppVersion (https://github.com/Enlvis/FreeWave)")
            parameter("track_name",song.name)
            if(song.artist.isNotEmpty()) parameter("artist_name",song.artist)
        }
        if(response.status.value!=200) error("HTTP ${response.status.value}")
        return pickLyrics(response.bodyAsText(),seconds)
    } finally { client.close() }
}

internal suspend fun <T> runCatchingNetwork(block:suspend ()->T):T? =
    try { block() } catch(e:CancellationException) { throw e } catch(_:Exception) { null }
