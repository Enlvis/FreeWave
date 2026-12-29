import kotlin.test.*

class RoomTest {
    /** Wspólny drut w pamięci z opóźnieniem jednego kroku. */
    private class Bus { val rooms=ArrayList<Room>(); val post=ArrayList<Pair<Bus.Tap,String>>(); val cut=HashSet<Tap>()
        inner class Tap:Wire { override val links=1; override suspend fun listen(room:String,hear:(String)->Unit) {}; override fun send(room:String,text:String) { if(this !in cut) post+=this to text } }
    }
    private inner class Seat(val bus:Bus,val name:String,founder:Boolean,skew:Long=0,code:String="4N3E-E5D9") {
        val audio=FakeAudio()
        val player=Player(audio) { time+skew }.also { it.rename(name) }
        val tap=bus.Tap()
        val room=Room(player,code,founder,tap).also { bus.rooms+=it; seats+=this }
        init { player.guide=room::guide }
    }
    private var time=1_000_000_000L
    private val seats=ArrayList<Seat>()
    private fun run(seconds:Double) = repeat((seconds*5).toInt()) {
        time+=200
        for(s in seats) { if(s.audio.playing) s.audio.time+=.2; s.player.poll(); if(s.tap !in s.bus.cut) s.room.tick() }
        val mail=seats.first().bus.post.toList(); seats.first().bus.post.clear()
        for((from,text) in mail) for(s in seats) if(s.tap!==from && s.tap !in s.bus.cut) s.room.hear(text)
    }
    private fun song(id:Int)=Track("Utwór $id","audius:abc$id","Artysta $id")
    private val songs=(1..5).map(::song)

    @Test fun codes() {
        repeat(200) { val c=newCode(); assertTrue(Regex("[A-Z2-9]{4}-[A-Z2-9]{4}").matches(c),c); assertTrue(validCode(c)) }
        assertTrue(validCode("4N3E-E5D9"))
        assertEquals("4N3E-E5D9",tidyCode(" 4n3e e5d9xx")); assertEquals("4N3",tidyCode("4n3"))
        assertFalse(validCode("4N3E")); assertEquals(300,(1..300).map { newCode() }.toSet().size)
    }
    @Test fun messagesNeedTheCode() {
        val a=Keys("4N3E-E5D9"); val locked=a.lock("cześć")
        assertEquals("cześć",Keys("4N3E-E5D9").open(locked)); assertNull(Keys("4N3E-E5D8").open(locked))
        assertNull(a.open(locked.replaceFirst(locked[20],if(locked[20]=='A') 'B' else 'A'))); assertNull(a.open("bzdury"))
        assertNotEquals(a.lock("x"),a.lock("x")); assertNotEquals(a.tag,Keys("4N3E-E5D8").tag)
    }
    @Test fun signatureMatchesTheStandard() {
        val key=ByteArray(32).also { it[31]=3 }
        assertEquals("f9308a019258c31049344f85f89d5229b531c845836f99b08601f113bce036f9",Schnorr.public(key).hex())
        assertEquals("e907831f80848d1069a5371b402410364bdf1c5f8307b0084c55f1ce2dca821525f66a4a85ea8b71e482a74f382d2ce5ebeee8fdb2172f477df4900d310536c0",Schnorr.sign(key,ByteArray(32),ByteArray(32)).hex())
    }
    @Test fun guestHearsTheSameSecond() {
        // Zegar gościa spieszy się o 40 sekund, a mimo to grają równo.
        val bus=Bus(); val host=Seat(bus,"Ola",true); val guest=Seat(bus,"Jan",false,40_000)
        host.player.play(songs); run(30.0)
        assertEquals("Utwór 1",guest.player.current?.name); assertTrue(guest.audio.playing)
        assertTrue(kotlin.math.abs(host.audio.time-guest.audio.time)<1,"${host.audio.time} i ${guest.audio.time}")
        assertEquals(listOf("Ola","Jan"),host.room.people.map { it.name }); assertEquals(songs.map { it.name },guest.player.queue.map { it.name })
        host.player.seek(120.0); run(5.0); assertTrue(kotlin.math.abs(host.audio.time-guest.audio.time)<1)
        host.player.toggle(); run(3.0); assertFalse(guest.audio.playing)
        host.player.toggle(); host.player.next(); run(6.0); assertEquals("Utwór 2",guest.player.current?.name); assertTrue(guest.audio.playing)
    }
    /** Zgłoszone przez test na żywo: gość dołączał w środku utworu i wyprzedzał prowadzącego o ponad sekundę. */
    @Test fun joiningMidSongIsExact() {
        for(at in listOf(1.5,3.0,100.0)) {
            seats.clear(); val bus=Bus(); val host=Seat(bus,"Ola",true); host.player.play(songs); run(1.0); host.audio.time=at
            val guest=Seat(bus,"Jan",false,-7_000); run(12.0)
            assertTrue(kotlin.math.abs(host.audio.time-guest.audio.time)<.7,"$at: ${host.audio.time} i ${guest.audio.time}")
        }
    }
    /** Wiadomości wysłane przed połączeniem docierają późno i nie mogą zepsuć pomiaru zegara. */
    @Test fun slowStartDoesNotSpoilTheClock() {
        val bus=Bus(); val host=Seat(bus,"Ola",true); host.player.play(songs); run(1.0); host.audio.time=50.0
        val guest=Seat(bus,"Jan",false,90_000); run(1.0)
        repeat(13) { val held=bus.post.filter { it.first===guest.tap }; bus.post.removeAll(held.toSet()); run(.2); late+=held }
        bus.post+=late; run(15.0)
        assertTrue(kotlin.math.abs(host.audio.time-guest.audio.time)<.5,"${host.audio.time} i ${guest.audio.time}, ${guest.room.clock}")
    }
    private val late=ArrayList<Pair<Bus.Tap,String>>()
    /** Prawdziwy odtwarzacz po przewinięciu milknie na chwilę, więc pokój musi celować trochę dalej. */
    @Test fun slowBufferingIsLearned() {
        val bus=Bus(); val host=Seat(bus,"Ola",true); host.player.play(songs); run(1.0); host.audio.time=60.0
        val guest=Seat(bus,"Jan",false); var before=0.0; var stuck=0.0
        repeat(200) {
            val old=guest.audio.time; run(.2)
            if(kotlin.math.abs(guest.audio.time-old)>.5) stuck=1.1
            if(stuck>0) { guest.audio.time-=.2; stuck-=.2 }
            before=host.audio.time-guest.audio.time
        }
        assertTrue(kotlin.math.abs(before)<.75,"różnica $before")
    }
    @Test fun guestButtonsReachTheHost() {
        val bus=Bus(); val host=Seat(bus,"Ola",true); val guest=Seat(bus,"Jan",false)
        host.player.play(songs); run(6.0)
        guest.player.next(); run(3.0); assertEquals("Utwór 2",host.player.current?.name); assertEquals("Utwór 2",guest.player.current?.name)
        guest.player.enqueue(song(9)); run(3.0); assertEquals("Utwór 9",host.player.queue.last().name); assertEquals("Utwór 9",guest.player.queue.last().name)
        guest.player.play(listOf(Track("Plik","plik.mp3"))); run(2.0); assertEquals("Utwór 2",host.player.current?.name); assertTrue(guest.room.note.isNotEmpty())
        host.room.share(false); run(3.0); guest.player.next(); run(3.0); assertEquals("Utwór 2",host.player.current?.name)
        guest.player.enqueue(song(8)); run(3.0); assertEquals("Utwór 8",host.player.queue.last().name)
        guest.room.react(1); run(.6); assertEquals(1,host.room.sparks.single().kind)
    }
    @Test fun roomOutlivesItsHost() {
        val bus=Bus(); val host=Seat(bus,"Ola",true); host.player.play(songs); run(1.0)
        val first=Seat(bus,"Jan",false); run(2.0); val second=Seat(bus,"Ewa",false); run(8.0)
        bus.cut+=host.tap; run(40.0)
        assertTrue(first.room.leading); assertFalse(second.room.leading); assertEquals(2,first.room.people.size)
        first.player.next(); run(4.0); assertEquals(first.player.current,second.player.current)
        // Powrót pierwszego prowadzącego nie zostawia dwóch.
        bus.cut-=host.tap; run(12.0)
        assertEquals(1,seats.count { it.room.leading }); assertEquals(1,seats.map { it.player.current?.name }.toSet().size)
    }
    @Test fun localFileStaysWithTheHost() {
        val bus=Bus(); val host=Seat(bus,"Ola",true); val guest=Seat(bus,"Jan",false)
        host.player.play(listOf(Track("Tajny plik","plik.mp3"),songs[0])); run(6.0)
        assertEquals("Tajny plik",guest.room.foreign); assertFalse(guest.audio.playing); assertTrue(guest.audio.started.isEmpty())
        host.player.next(); run(5.0); assertEquals("",guest.room.foreign); assertTrue(guest.audio.playing)
    }
    /** Adres utworu przychodzi od obcej osoby, więc nie może przemycić niczego do odtwarzacza. */
    @Test fun foreignAddressesAreChecked() {
        fun row(url:String)=kotlinx.serialization.json.buildJsonArray { listOf(url,"a","b","c","javascript:x","https://x.example","").forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } }
        assertNotNull(safeTrack(row("audius:x5dg3"))); assertNotNull(safeTrack(row("yt:abcdEFG-123"))); assertNotNull(safeTrack(row("ia:musopen-chopin/Ballade%20no.%201.mp3")))
        assertEquals("",safeTrack(row("audius:x5dg3"))!!.art)
        for(bad in listOf("yt:');alert(1);//","file:///etc/passwd","plik.mp3","ia:a/../../b","audius:x?y=1","jamendo:abc","ia:a/b?c")) assertNull(safeTrack(row(bad)),bad)
    }
    @Test fun oldMessagesAreIgnored() {
        val bus=Bus(); val host=Seat(bus,"Ola",true); val guest=Seat(bus,"Jan",false); host.player.play(songs); run(3.0)
        guest.player.next(); val order=bus.post.last().second
        host.room.hear(order); host.room.hear(order); assertEquals("Utwór 2",host.player.current?.name)
    }
}
