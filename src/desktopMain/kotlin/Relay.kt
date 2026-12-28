import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.io.File
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.URI
import java.util.UUID
import java.util.concurrent.Executors

/**
 * Pośrednik dla Windows, gdzie JavaFX zawiesza się na strumieniach z sieci.
 * Pobiera utwór do pliku tymczasowego i od razu podaje go odtwarzaczowi spod 127.0.0.1. Inne komputery go nie widzą.
 */
class Relay {
    private val key=UUID.randomUUID().toString()
    private val server=HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(),0),0).apply {
        executor=Executors.newCachedThreadPool { Thread(it).apply { isDaemon=true } }
        createContext("/$key/",::serve)
        start()
    }
    @Volatile private var current:Fetch?=null

    fun link(url:String):String {
        current?.close()
        val next=Fetch(url)
        current=next
        return "http://127.0.0.1:${server.address.port}/$key/${next.id}.mp3"
    }
    fun close() { current?.close(); current=null }

    private fun serve(call:HttpExchange) = call.use {
        val fetch=current?.takeIf { call.requestURI.path.endsWith("/${it.id}.mp3") }
        val size=fetch?.size() ?: -1
        if(fetch==null || size<=0) { call.sendResponseHeaders(if(fetch==null) 404 else 502,-1); return@use }
        val asked=Regex("""bytes=(\d+)-(\d*)""").find(call.requestHeaders.getFirst("Range").orEmpty())
        val from=(asked?.groupValues?.get(1)?.toLongOrNull() ?: 0).coerceIn(0,size-1)
        val to=(asked?.groupValues?.get(2)?.toLongOrNull() ?: (size-1)).coerceIn(from,size-1)
        call.responseHeaders.apply {
            add("Content-Type",fetch.kind); add("Accept-Ranges","bytes")
            if(asked!=null) add("Content-Range","bytes $from-$to/$size")
        }
        val code=if(asked!=null) 206 else 200
        if(call.requestMethod=="HEAD") { call.responseHeaders.add("Content-Length","${to-from+1}"); call.sendResponseHeaders(code,-1); return@use }
        call.sendResponseHeaders(code,to-from+1)
        // Odtwarzacz zrywa połączenie przy przewijaniu, więc błąd zapisu jest tu normalny.
        runCatching { fetch.copy(from,to,call.responseBody) }
    }

    private class Fetch(private val url:String) {
        val id=UUID.randomUUID().toString()
        @Volatile var kind="audio/mpeg"; private set
        private var total=0L
        private var ready=0L
        private var over=false
        private val lock=Object()
        private val file=File.createTempFile("freewave",".part").apply { deleteOnExit() }

        init { Thread(::load).apply { isDaemon=true }.start() }

        private fun open(from:Long=0)=(URI(url).toURL().openConnection() as HttpURLConnection).apply {
            connectTimeout=15000; readTimeout=30000
            setRequestProperty("User-Agent","FreeWave/$AppVersion (https://github.com/Enlvis/FreeWave)")
            if(from>0) setRequestProperty("Range","bytes=$from-")
        }
        private fun load() {
            try {
                val link=open()
                link.inputStream.use { input ->
                    kind=link.contentType ?: kind
                    synchronized(lock) { total=link.contentLengthLong; lock.notifyAll() }
                    RandomAccessFile(file,"rw").use { out ->
                        val part=ByteArray(65536)
                        while(true) {
                            val n=input.read(part)
                            if(n<0 || synchronized(lock) { over }) break
                            out.write(part,0,n)
                            synchronized(lock) { ready+=n; lock.notifyAll() }
                        }
                    }
                }
            } catch(_:Exception) { }
            synchronized(lock) { over=true; lock.notifyAll() }
        }
        /** Czeka na nagłówki. Zero albo mniej oznacza, że serwis nie odpowiedział. */
        fun size():Long=synchronized(lock) { while(total==0L && !over) lock.wait(500); total }
        fun copy(from:Long,to:Long,out:java.io.OutputStream) {
            // Przewinięcie daleko do przodu bierze resztę prosto z serwisu, bez czekania na pobranie początku.
            if(from>synchronized(lock) { if(over) Long.MAX_VALUE else ready+1_500_000 }) {
                val link=open(from)
                if(link.responseCode==206) { link.inputStream.use { it.copyTo(out) }; return }
            }
            var at=from
            RandomAccessFile(file,"r").use { input ->
                val part=ByteArray(65536)
                input.seek(at)
                while(at<=to) {
                    val have=synchronized(lock) { while(ready<=at && !over) lock.wait(500); ready }
                    if(have<=at) return
                    val n=input.read(part,0,minOf(part.size.toLong(),have-at,to-at+1).toInt())
                    if(n<0) return
                    out.write(part,0,n); at+=n
                }
            }
        }
        fun close() { synchronized(lock) { over=true; lock.notifyAll() }; file.delete() }
    }
}
private inline fun HttpExchange.use(work:(HttpExchange)->Unit) { try { work(this) } finally { close() } }
