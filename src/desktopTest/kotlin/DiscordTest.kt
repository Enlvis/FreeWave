import java.io.File
import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.nio.*
import java.nio.channels.*
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.test.*
import kotlinx.serialization.json.*

class DiscordTest {
    private val song=Track("Neon Coast","audius:1","Vela","Sól","https://example.com/a.jpg")

    @Test fun describesSong() {
        val told=Discord.activity(Status(song,true,10.0,200.0),1_000_000,0)
        assertEquals("FreeWave",told["details"]!!.jsonPrimitive.content)
        assertEquals("Neon Coast",told["state"]!!.jsonPrimitive.content)
        assertEquals(0,told["status_display_type"]!!.jsonPrimitive.int)
        assertEquals("Vela",told["assets"]!!.jsonObject["large_text"]!!.jsonPrimitive.content)
        assertEquals("https://example.com/a.jpg",told["assets"]!!.jsonObject["large_image"]!!.jsonPrimitive.content)
        assertEquals(990_000,told["timestamps"]!!.jsonObject["start"]!!.jsonPrimitive.long)
        assertEquals(1_190_000,told["timestamps"]!!.jsonObject["end"]!!.jsonPrimitive.long)
        // Plik z komputera nie ma adresu okładki, a bardzo krótki tytuł trzeba dopełnić.
        val plain=Discord.activity(Status(Track("A","file:/a.mp3"),true,0.0,0.0),0,0)
        assertEquals("logo",plain["assets"]!!.jsonObject["large_image"]!!.jsonPrimitive.content)
        assertEquals(2,plain["state"]!!.jsonPrimitive.content.length)
        assertNull(plain["timestamps"])
    }
    @Test fun showsAppWithoutMusic() {
        val idle=Discord.activity(Status(null,false,0.0,0.0),9_000,5_000)
        assertEquals("FreeWave",idle["details"]!!.jsonPrimitive.content); assertEquals("Wybiera muzykę",idle["state"]!!.jsonPrimitive.content); assertEquals(5_000,idle["timestamps"]!!.jsonObject["start"]!!.jsonPrimitive.long)
        assertEquals("logo",idle["assets"]!!.jsonObject["large_image"]!!.jsonPrimitive.content)
        val button=idle["buttons"]!!.jsonArray.single().jsonObject
        assertEquals("Pobierz FreeWave",button["label"]!!.jsonPrimitive.content); assertEquals("https://github.com/Enlvis/FreeWave/releases",button["url"]!!.jsonPrimitive.content)
        val paused=Discord.activity(Status(song,false,10.0,200.0,3),0,0)
        assertEquals("Neon Coast",paused["state"]!!.jsonPrimitive.content)
        assertEquals("Wstrzymano, Vela, Słucha razem (3)",paused["assets"]!!.jsonObject["large_text"]!!.jsonPrimitive.content)
    }

    /** Udawany Discord po drugiej stronie gniazda. Windows używa potoku, więc tam ten test się pomija. */
    @Test fun talksToDiscord() {
        if(System.getProperty("os.name").startsWith("Windows")) return
        val place=File.createTempFile("discord","").apply { delete() }
        val heard=LinkedBlockingQueue<Pair<Int,JsonObject>>()
        val server=ServerSocketChannel.open(StandardProtocolFamily.UNIX).bind(UnixDomainSocketAddress.of(place.toPath()))
        Thread {
            val peer=server.accept()
            fun take(n:Int)=ByteBuffer.allocate(n).order(ByteOrder.LITTLE_ENDIAN).also { while(it.hasRemaining()) if(peer.read(it)<0) error("koniec"); it.flip() }
            // Zamknięcie połączenia kończy wątek błędem, co jest tu normalne.
            runCatching { while(true) {
                val head=take(8); val kind=head.int
                heard.add(kind to Json.parseToJsonElement(String(take(head.int).array())).jsonObject)
                val answer="{\"evt\":\"READY\"}".toByteArray()
                peer.write(ByteBuffer.allocate(8+answer.size).order(ByteOrder.LITTLE_ENDIAN).putInt(1).putInt(answer.size).put(answer).flip())
            } }
        }.apply { isDaemon=true }.start()
        val discord=Discord { listOf(place) }
        discord.show(Status(song,true,1.0,200.0))
        val hello=heard.poll(10,TimeUnit.SECONDS)!!
        assertEquals(0,hello.first); assertEquals("1587203090443145322",hello.second["client_id"]!!.jsonPrimitive.content)
        val first=heard.poll(10,TimeUnit.SECONDS)!!.second
        assertEquals("SET_ACTIVITY",first["cmd"]!!.jsonPrimitive.content)
        assertEquals("Neon Coast",first["args"]!!.jsonObject["activity"]!!.jsonObject["state"]!!.jsonPrimitive.content)
        discord.show(null)
        assertNull(heard.poll(10,TimeUnit.SECONDS)!!.second["args"]!!.jsonObject["activity"])
        discord.close(); server.close(); place.delete()
    }
}
