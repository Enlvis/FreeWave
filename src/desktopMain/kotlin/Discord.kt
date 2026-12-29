import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.Channels
import java.nio.channels.SocketChannel
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlinx.serialization.json.*

/**
 * Status „Słucha FreeWave” w Discordzie. Rozmawia z uruchomionym Discordem przez jego lokalne łącze,
 * więc nie potrzebuje logowania ani Social SDK. Bez Discorda po prostu nic nie robi.
 */
class Discord(private val places:()->List<File> = ::standardPlaces):Presence {
    private val worker=Executors.newSingleThreadScheduledExecutor { Thread(it,"discord").apply { isDaemon=true } }
    private var line:Line?=null
    @Volatile private var wanted:JsonObject?=null
    private var sent:JsonObject?=null
    private var tried=0L

    // Discord przyjmuje około pięciu zmian na 20 sekund, więc kilka szybkich zmian łączymy w jedną.
    init { worker.scheduleWithFixedDelay({ runCatching(::sync) },1,4,TimeUnit.SECONDS) }

    private val born=System.currentTimeMillis()
    override fun show(status:Status?) { wanted=status?.let { activity(it,System.currentTimeMillis(),born) } }
    override fun close() { wanted=null; runCatching { worker.submit { runCatching(::sync) }.get(1,TimeUnit.SECONDS) }; worker.shutdownNow() }

    private fun sync() {
        val next=wanted
        if(line==null) {
            sent=null
            // Discord mógł zostać uruchomiony później, więc szukamy go co pół minuty.
            if(next==null || System.currentTimeMillis()-tried<30_000) return
            tried=System.currentTimeMillis()
            line=connect() ?: return
        }
        if(next==sent) return
        val ok=runCatching {
            line!!.send(1,buildJsonObject {
                put("cmd","SET_ACTIVITY"); put("nonce",UUID.randomUUID().toString())
                putJsonObject("args") { put("pid",ProcessHandle.current().pid()); if(next!=null) put("activity",next) }
            })
        }.isSuccess
        if(ok) sent=next else { line?.close(); line=null }
    }
    private fun connect():Line? {
        for(place in places()) {
            val found=runCatching { Line.open(place) }.getOrNull() ?: continue
            if(runCatching { found.send(0,buildJsonObject { put("v",1); put("client_id",id) }) }.isSuccess) return found
            found.close()
        }
        return null
    }

    /** Połączenie z Discordem. Każda wiadomość to numer rodzaju, długość i JSON, a po każdej przychodzi odpowiedź. */
    private class Line(private val input:InputStream,private val output:OutputStream,private val end:()->Unit) {
        fun send(kind:Int,body:JsonObject) {
            val text=body.toString().toByteArray()
            output.write(ByteBuffer.allocate(8+text.size).order(ByteOrder.LITTLE_ENDIAN).putInt(kind).putInt(text.size).put(text).array())
            output.flush()
            while(true) {
                val head=ByteBuffer.wrap(exactly(8)).order(ByteOrder.LITTLE_ENDIAN)
                val answer=head.int
                val data=exactly(head.int.coerceIn(0,1_000_000))
                when(answer) {
                    2 -> error("Discord zamknął połączenie")
                    3 -> { output.write(ByteBuffer.allocate(8+data.size).order(ByteOrder.LITTLE_ENDIAN).putInt(4).putInt(data.size).put(data).array()); output.flush() }
                    else -> return
                }
            }
        }
        private fun exactly(size:Int)=input.readNBytes(size).also { if(it.size<size) error("Koniec połączenia") }
        fun close() { runCatching(end) }

        companion object {
            fun open(place:File):Line {
                if(windows) {
                    val pipe=RandomAccessFile(place.path,"rw")
                    return Line(object:InputStream() {
                        override fun read()=pipe.read()
                        override fun read(b:ByteArray,off:Int,len:Int)=pipe.read(b,off,len)
                    },object:OutputStream() {
                        override fun write(b:Int)=pipe.write(b)
                        override fun write(b:ByteArray,off:Int,len:Int)=pipe.write(b,off,len)
                    },pipe::close)
                }
                val socket=SocketChannel.open(StandardProtocolFamily.UNIX)
                socket.connect(UnixDomainSocketAddress.of(place.toPath()))
                return Line(Channels.newInputStream(socket),Channels.newOutputStream(socket),socket::close)
            }
        }
    }

    companion object {
        /** Numer aplikacji FreeWave z Discord Developer Portal. Jest publiczny. */
        private const val id="1587203090443145322"

        private fun standardPlaces():List<File> {
            if(windows) return (0..9).map { File("\\\\.\\pipe\\discord-ipc-$it") }
            val roots=listOf("XDG_RUNTIME_DIR","TMPDIR","TMP","TEMP").mapNotNull(System::getenv)+"/tmp"
            // Discord z Flatpaka i Snapa trzyma łącze w podfolderze.
            return roots.distinct().flatMap { root -> listOf("","app/com.discordapp.Discord/","snap.discord/").flatMap { sub -> (0..9).map { File(root,"${sub}discord-ipc-$it") } } }.filter { it.exists() }
        }

        internal fun activity(status:Status,now:Long,born:Long)=buildJsonObject {
            val song=status.song
            // Discord wymaga od 2 do 128 znaków.
            fun fit(text:String)=text.trim().take(128).padEnd(2,'\u2800')
            put("type",2)
            // Na liście znajomych widać tytuł utworu, a bez muzyki nazwę aplikacji.
            put("status_display_type",if(song!=null && status.playing) 2 else 0)
            put("details",fit(song?.name ?: t("Wybiera muzykę")))
            // Kod pokoju zostaje tajemnicą, widać tylko liczbę osób.
            val together=if(status.people>1) t("Słucha razem")+" (${status.people})" else ""
            listOf(if(song==null) "" else if(status.playing) song.artist else t("Wstrzymano"),together).filter { it.isNotBlank() }.joinToString(", ").let { if(it.isNotEmpty()) put("state",fit(it)) }
            if(song==null || !status.playing) putJsonObject("timestamps") { put("start",born) }
            else if(status.total>0) putJsonObject("timestamps") { val start=now-(status.time*1000).toLong(); put("start",start); put("end",start+(status.total*1000).toLong()) }
            putJsonObject("assets") {
                val cover=song!=null && song.art.startsWith("https://") && song.art.length<=256
                put("large_image",if(cover) song!!.art else "logo")
                put("large_text",fit(song?.album.orEmpty().ifBlank { "FreeWave" }))
                if(cover) { put("small_image","logo"); put("small_text","FreeWave") }
            }
            putJsonArray("buttons") { addJsonObject { put("label",t("Pobierz FreeWave")); put("url","https://github.com/Enlvis/FreeWave/releases") } }
        }
    }
}
