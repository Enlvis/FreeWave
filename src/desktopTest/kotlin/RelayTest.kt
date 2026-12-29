import kotlinx.coroutines.*
import kotlin.test.*

/** Dwa pokoje przez prawdziwe przekaźniki. Potrzebuje internetu, więc działa tylko z RELAYS=1. */
class RelayTest {
    @Test fun twoPeopleMeetThroughRelays() {
        if(System.getenv("RELAYS")!="1") return
        val list=(relays+listOf("wss://relay.snort.social","wss://nostr.bitcoiner.social","wss://relay.nostr.net","wss://nostr.oxtr.dev","wss://relay.nostr.band","wss://purplerelay.com","wss://nostr-pub.wellorder.net","wss://relay.mostr.pub")).distinct()
        val keys=Keys(newCode())
        // Każdy przekaźnik osobno, żeby było widać, które podają dalej ulotne wiadomości.
        runBlocking {
            for(server in list) {
                val a=Nostr({ System.currentTimeMillis() },listOf(server)); val b=Nostr({ System.currentTimeMillis() },listOf(server))
                val heard=ArrayList<Pair<String,Long>>()
                val jobs=listOf(launch(Dispatchers.Default) { a.listen(keys.tag) {} },launch(Dispatchers.Default) { b.listen(keys.tag) { text -> heard+=keys.open(text).orEmpty() to System.currentTimeMillis() } })
                withTimeoutOrNull(9000) { while(a.links==0 || b.links==0) delay(50) }
                delay(700)
                val times=(1..5).map { i -> val at=System.currentTimeMillis(); a.send(keys.tag,keys.lock("$i")); delay(700); heard.firstOrNull { it.first=="$i" }?.let { it.second-at } }
                delay(800)
                println("::notice::PRZEKAŹNIK $server połączone ${a.links}/${b.links}, doszło ${heard.map { it.first }.distinct().size}/5, ms $times ${(a.log+b.log).filter { "true" !in it }.take(2)}")
                jobs.forEach { it.cancelAndJoin() }
            }
        }
        // Cały pokój: gość ma usłyszeć ten sam utwór co prowadzący.
        val song=Track("Test","audius:abc1","Ola")
        val hostAudio=FakeAudio(); val guestAudio=FakeAudio()
        val code=newCode()
        runBlocking {
            val host=Player(hostAudio); val guest=Player(guestAudio)
            host.play(listOf(song)); hostAudio.time=42.0
            val first=Room(host,code,true,Nostr(host.now)); val second=Room(guest,code,false,Nostr(guest.now))
            val jobs=listOf(launch { first.live() },launch { delay(1500); second.live() },launch { var last=System.nanoTime(); while(true) { host.poll(); guest.poll(); val now=System.nanoTime(); val step=(now-last)/1e9; last=now; if(hostAudio.playing) hostAudio.time+=step; if(guestAudio.playing) guestAudio.time+=step; delay(50) } })
            withTimeoutOrNull(25000) { while(guest.current?.url!=song.url || !guestAudio.playing) delay(100) }
            delay(12000)
            println("::notice::POKÓJ gość gra ${guest.current?.name}, różnica ${"%.2f".format(hostAudio.time-guestAudio.time)} s, osoby ${first.people.size}/${second.people.size}, łącza ${first.links}, zegar ${second.clock}")
            jobs.forEach { it.cancelAndJoin() }
            assertEquals(song.url,guest.current?.url); assertTrue(kotlin.math.abs(hostAudio.time-guestAudio.time)<.6)
        }
    }
}
