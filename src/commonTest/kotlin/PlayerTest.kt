import kotlin.random.Random
import kotlin.test.*

internal class FakeAudio:Audio {
    val started=mutableListOf<String>()
    override var outputs:Outputs?=null
    override var tube:Tube?=null
    override var away=false
    override var files:Files?=null
    override var playing=false
    override var ended=false
    override var failed=false
    /** Udaje odtwarzacz JavaFX zamykany w chwili pytania o czas. */
    var closing=false
    override var time=0.0
        get() { check(!closing) { "zamykany" }; return field }
    override var duration=0.0
    var level=1f
    override fun volume(level:Float) { this.level=level }
    override val tunable=true
    var shaped=emptyList<Float>()
    override fun equalize(gains:List<Float>) { shaped=gains }
    override var stages=Rig.entries.toList()
    var space:Space?=null
    override fun surround(space:Space?) { this.space=space }
    var count=0
    override fun speakers(done:(Int)->Unit)=done(count)
    val images=mutableMapOf<String,ByteArray>()
    override fun imageFile(name:String)=images[name]
    override fun putImage(name:String,data:ByteArray) { images[name]=data }
    override fun pick(add:(List<Track>)->Unit) {}
    val dropped=mutableListOf<String>()
    override fun pickImage(done:(String)->Unit)=done("moja.jpg")
    override fun dropImage(name:String) { dropped+=name }
    override fun start(url:String) { started+=url; playing=true; ended=false; failed=false; time=0.0; duration=200.0 }
    override fun toggle() { playing=!playing }
    override fun stop() { playing=false }
    override fun seek(seconds:Double) { time=seconds }
}
internal class MemoryStore(var value:String?=null):Store {
    override fun read()=value
    override fun write(value:String) { this.value=value }
}

class PlayerTest {
    private val a=Track("A","a","Ola","Lato"); private val b=Track("B","b"); private val c=Track("C","c")
    private fun ready(audio:FakeAudio=FakeAudio(),store:Store=NoStore)=Player(audio,store).apply { add(listOf(a,b,c)) }
    private fun finish(player:Player,audio:FakeAudio) { audio.ended=true; audio.playing=false; player.poll() }

    @Test fun nextFollowsVisibleOrder() {
        val p=ready()
        p.play(p.newest,c)
        p.next(); assertEquals(b,p.current)
        p.next(); assertEquals(a,p.current)
        p.next(); assertEquals(a,p.current)
    }
    @Test fun queueAdvancesAndStopsAtTheEnd() {
        val audio=FakeAudio(); val p=ready(audio)
        p.play(p.newest,b)
        finish(p,audio); assertEquals(a,p.current)
        finish(p,audio); p.poll(); assertEquals(listOf("b","a"),audio.started)
    }
    @Test fun closingPlayerDoesNotStopTheApp() {
        val audio=FakeAudio(); val p=ready(audio)
        p.play(p.newest,b)
        audio.closing=true; p.poll()
        audio.closing=false; audio.time=5.0; p.poll(); assertEquals(5.0,p.time)
        finish(p,audio); assertEquals(a,p.current)
    }
    @Test fun repeatModes() {
        val audio=FakeAudio(); val p=ready(audio)
        p.play(p.newest,a)
        p.cycle(); finish(p,audio); assertEquals(c,p.current)
        p.cycle(); finish(p,audio); assertEquals(c,p.current)
    }
    @Test fun shuffleKeepsCurrentAndRestoresOrder() {
        val p=ready()
        p.play(p.newest,b)
        p.shuffle(Random(4)); assertEquals(b,p.current); assertEquals(3,p.queue.toSet().size)
        p.shuffle(); assertEquals(p.newest,p.queue); assertEquals(b,p.current)
    }
    @Test fun previousRestartsLongerPlayback() {
        val audio=FakeAudio(); val p=ready(audio)
        p.play(p.newest,b)
        audio.time=30.0; p.poll(); p.previous(); assertEquals(b,p.current); assertEquals(0.0,audio.time)
        p.previous(); assertEquals(c,p.current)
    }
    @Test fun queueEditing() {
        val p=ready()
        p.play(p.newest,b)
        p.playNext(c); assertEquals(listOf(c,b,c,a),p.queue)
        p.dequeue(0); assertEquals(b,p.current)
        p.remove(c); assertEquals(listOf(b,a),p.queue); assertEquals(b,p.current)
        p.remove(b); assertEquals(a,p.current)
        p.remove(a); assertNull(p.current)
    }
    @Test fun libraryComesBackAfterRestart() {
        val store=MemoryStore(); val p=ready(store=store)
        p.like(a); p.create("Trasa"); p.put("Trasa",a); p.write(b,"[00:01.00] Tak"); p.server("https://x.pl"); p.play(p.newest,b)
        val audio=FakeAudio(); val again=Player(audio,store)
        assertEquals(p.songs,again.songs); assertTrue(again.liked(a)); assertEquals(p.playlists,again.playlists)
        assertEquals("[00:01.00] Tak",again.lyrics["b"]); assertEquals("https://x.pl",again.host)
        assertEquals(b,again.current); assertTrue(audio.started.isEmpty())
        again.toggle(); assertEquals(listOf("b"),audio.started)
    }
    @Test fun playlistCovers() {
        val audio=FakeAudio(); val store=MemoryStore(); val p=ready(audio,store)
        p.create("X"); assertEquals("set:0",p.playlists.single().cover)
        p.dress("X","own:moja.jpg"); assertEquals("own:moja.jpg",Player(audio,store).playlists.single().cover)
        p.dress("X","set:4"); assertEquals(listOf("moja.jpg"),audio.dropped)
    }
    @Test fun lyricsMatchTheRecording() {
        val body="""[{"duration":300,"syncedLyrics":"[00:01.00] zla wersja"},{"duration":201.0,"plainLyrics":"zwykly","syncedLyrics":null},{"duration":203,"syncedLyrics":"[00:01.00] dobra"}]"""
        assertEquals("[00:01.00] dobra",pickLyrics(body,200.0))
        assertEquals("zwykly",pickLyrics(body,197.5))
        assertEquals("",pickLyrics(body,100.0))
    }
    @Test fun networkTracksPlayAndSurviveRestart() {
        val store=MemoryStore(); val audio=FakeAudio(); val p=ready(audio,store)
        val web=Track("Sieć","audius:x5dg3","ATTLAS",art="https://a/b.jpg",link="https://audius.co/x")
        p.play(listOf(web)); assertEquals("https://api.audius.co/v1/tracks/x5dg3/stream?app_name=FreeWave",audio.started.last())
        assertFalse(p.owns(web)); assertEquals(web,Player(FakeAudio(),store).current)
        p.like(web); assertTrue(p.owns(web)); assertEquals(web,Player(FakeAudio(),store).songs.last())
    }
    @Test fun jamendoNeedsKey() {
        val audio=FakeAudio(); val p=ready(audio)
        p.play(listOf(Track("J","jamendo:12"))); p.poll(); assertTrue(audio.started.isEmpty()); assertTrue("Jamendo" in p.problem)
        p.key("abc12345"); p.toggle(); p.poll(); assertTrue("id=12" in audio.started.single()); assertEquals("",p.problem)
    }
    @Test fun readsOlderLibrary() =
        assertEquals(Track("A","a","Ola","Lato"),Player(FakeAudio(),MemoryStore("""{"songs":[["a","A","Ola","Lato"]]}""")).songs.single())
    @Test fun damagedStoreStartsEmpty() = assertTrue(Player(FakeAudio(),MemoryStore("{oops")).songs.isEmpty())
    @Test fun names() {
        assertEquals(Track("Tytuł","u","Ola"),trackOf("Ola - Tytuł.mp3","u"))
        assertEquals("Mr. Kos",trackOf("Mr. Kos","u").name)
        assertEquals(Track("T","u","X","Y"),trackOf("plik.flac","u","T","X","Y"))
        assertEquals(listOf("1 utwór","3 utwory","12 utworów","22 utwory"),listOf(1,3,12,22).map(::songCount))
    }
}
