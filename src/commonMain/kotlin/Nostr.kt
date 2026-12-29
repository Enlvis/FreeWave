import io.ktor.client.*
import io.ktor.client.plugins.*
import io.ktor.client.plugins.websocket.*
import io.ktor.websocket.*
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.serialization.json.*

/** Łącze między osobami w pokoju. Przenosi już zaszyfrowane wiadomości. */
internal interface Wire {
    /** Liczba działających połączeń. */
    val links:Int
    suspend fun listen(room:String,hear:(String)->Unit)
    fun send(room:String,text:String)
}

/** Rodzaj wiadomości Nostr, którego przekaźniki nie zapisują, tylko od razu podają dalej (20000-29999). */
private const val kind=21717
internal val relays=listOf("wss://relay.damus.io","wss://relay.primal.net","wss://nos.lol","wss://relay.snort.social","wss://offchain.pub")

/** Zdarzenie Nostr. Treść to Base64, więc nie wymaga znaków specjalnych w JSON. */
internal fun nostrEvent(secret:ByteArray,public:String,room:String,text:String,seconds:Long):String {
    val id=sha256("""[0,"$public",$seconds,$kind,[["t","$room"]],"$text"]""".encodeToByteArray())
    return """{"id":"${id.hex()}","pubkey":"$public","created_at":$seconds,"kind":$kind,"tags":[["t","$room"]],"content":"$text","sig":"${Schnorr.sign(secret,id).hex()}"}"""
}

/** Publiczne przekaźniki Nostr. Każda wiadomość idzie przez wszystkie, więc awaria jednego nie psuje pokoju. */
internal class Nostr(private val now:()->Long,private val servers:List<String> = relays):Wire {
    private val secret=Schnorr.secret()
    private val public=Schnorr.public(secret).hex()
    private val outs=servers.associateWith { Channel<String>(64,BufferOverflow.DROP_OLDEST) }
    private val open=HashSet<String>()
    private val known=LinkedHashSet<String>()
    /** Odpowiedzi serwerów, przydatne w teście na żywo. */
    val log=ArrayList<String>()
    override val links get()=open.size

    override fun send(room:String,text:String) {
        val event=nostrEvent(secret,public,room,text,now()/1000)
        outs.values.forEach { it.trySend("""["EVENT",$event]""") }
    }
    override suspend fun listen(room:String,hear:(String)->Unit) {
        val client=HttpClient { install(WebSockets) { pingIntervalMillis=25000 }; install(HttpTimeout) { connectTimeoutMillis=10000 } }
        try {
            coroutineScope { servers.forEach { server -> launch {
                var wait=1000L
                while(true) {
                    try {
                        client.webSocket(server) {
                            send("""["REQ","pokoj",{"kinds":[$kind],"#t":["$room"],"since":${now()/1000-5}}]""")
                            open+=server; wait=1000
                            val writer=launch { for(message in outs.getValue(server)) send(message) }
                            try { for(frame in incoming) if(frame is Frame.Text) take(server,frame.readText(),hear) } finally { writer.cancel() }
                        }
                    } catch(e:CancellationException) { currentCoroutineContext().ensureActive() }
                    catch(e:Exception) { note(server,"$e") }
                    open-=server
                    delay(wait); wait=(wait*2).coerceAtMost(30000)
                }
            } } }
        } finally { open.clear(); client.close() }
    }
    private fun note(server:String,text:String) { if(log.size<200) log+="$server ${text.take(200)}" }
    private fun take(server:String,text:String,hear:(String)->Unit) {
        val row=runCatching { Json.parseToJsonElement(text).jsonArray }.getOrNull() ?: return
        fun word(at:Int)=(row.getOrNull(at) as? JsonPrimitive)?.contentOrNull.orEmpty()
        if(word(0)!="EVENT") { if(word(0)!="EOSE") note(server,text); return }
        val event=row.getOrNull(2) as? JsonObject ?: return
        val id=(event["id"] as? JsonPrimitive)?.contentOrNull ?: return
        // Ta sama wiadomość przychodzi z kilku przekaźników. Własne też wracają.
        if(!known.add(id)) return
        if(known.size>600) known.remove(known.first())
        if((event["pubkey"] as? JsonPrimitive)?.contentOrNull==public) return
        (event["content"] as? JsonPrimitive)?.contentOrNull?.let(hear)
    }
}
