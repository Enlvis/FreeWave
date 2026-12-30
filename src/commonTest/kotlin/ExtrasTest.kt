import kotlinx.coroutines.runBlocking
import kotlin.math.abs
import kotlin.test.*

/** Wyłącznik czasowy, kopia zapasowa, import playlist i korektor. */
class ExtrasTest {
    private var clock=1_000_000L
    private val a=Track("A","a","Ola","Lato"); private val b=Track("B","b"); private val c=Track("C","c")
    private inner class Set(val audio:FakeAudio=FakeAudio(),val store:MemoryStore=MemoryStore()) {
        val player=Player(audio,store) { clock }.apply { add(listOf(a,b,c)) }
        /** To, co robi App: pyta odtwarzacz i zatrzymuje go, gdy przyszła pora. */
        fun tick(seconds:Int=0) { clock+=seconds*1000L; if(audio.playing) audio.time+=seconds; player.poll(); if(player.tired) player.rest() }
    }

    @Test fun timerFadesAndPauses() {
        val s=Set(); s.player.play(listOf(a,b,c)); s.audio.duration=9000.0; s.player.gain(.8f)
        s.player.sleep(15); assertEquals(900,s.player.sleepLeft)
        s.tick(800); assertEquals(.8f,s.audio.level)
        s.tick(85); assertEquals(.4f,s.audio.level,.001f)
        s.tick(15); assertFalse(s.audio.playing); assertNull(s.player.sleepFor); assertEquals(.8f,s.audio.level); assertEquals(a,s.player.current)
        s.tick(5); s.player.toggle(); assertTrue(s.audio.playing); assertEquals(listOf("a"),s.audio.started)
    }
    @Test fun timerCanFinishTheSong() {
        val s=Set(); s.player.finish(true); s.player.play(listOf(a,b,c))
        s.player.sleep(1); s.tick(61); assertTrue(s.audio.playing); assertEquals(0,s.player.sleepFor); assertEquals(1f,s.audio.level)
        s.tick(124); assertEquals(.5f,s.audio.level,.001f)
        s.audio.ended=true; s.audio.playing=false; s.tick(); s.tick(); s.tick()
        assertEquals(listOf("a"),s.audio.started); assertNull(s.player.sleepFor); assertEquals(1f,s.audio.level)
        // Rano gra już następny.
        s.player.toggle(); assertEquals(listOf("a","b"),s.audio.started)
    }
    @Test fun endOfSongFollowsTheNextOne() {
        val s=Set(); s.player.fade(false); s.player.play(listOf(a,b,c)); s.player.sleep(0); s.player.next()
        s.audio.time=199.0; s.tick(); assertEquals(1f,s.audio.level)
        s.audio.ended=true; s.audio.playing=false; s.tick(); s.tick(); assertEquals(listOf("a","b"),s.audio.started); assertEquals(c,s.player.current)
    }
    @Test fun timerIgnoresSilenceAndCanBeCancelled() {
        val s=Set(); s.player.sleep(15); s.tick(901); assertNull(s.player.sleepFor); assertTrue(s.audio.started.isEmpty())
        s.player.play(listOf(a)); s.player.sleep(15); s.tick(890); assertTrue(s.audio.level<1f); s.player.wake(); assertEquals(1f,s.audio.level); s.tick(60); assertTrue(s.audio.playing)
        val seen=(1..5).map { s.player.nap(); s.player.sleepFor }; assertEquals(listOf(15,30,60,0,null),seen)
    }
    @Test fun televisionKeepsItsVolume() {
        val s=Set(); s.audio.outputs=object:Outputs { override val devices=emptyList<Output>(); override val active="Salon"; override fun open() {} }
        s.player.play(listOf(a)); s.player.gain(.3f); s.player.tune(presets[1].gains); s.player.sleep(15); s.tick(890); assertEquals(.3f,s.audio.level)
        s.tick(11); assertFalse(s.audio.playing); assertEquals(.3f,s.audio.level)
        s.audio.outputs=null; s.tick(); assertTrue(s.audio.level<.3f)
    }

    @Test fun backupRestoresOnAFreshInstall() {
        val s=Set(); val web=Track("Sieć","audius:x5dg3","ATTLAS",art="https://a/b.jpg")
        s.audio.images["moja.jpg"]=byteArrayOf(1,2,3)
        s.player.like(a); s.player.like(web); s.player.create("Trasa"); s.player.put("Trasa",a); s.player.put("Trasa",web); s.player.dress("Trasa","own:moja.jpg"); s.player.write(a,"słowa"); s.player.rename("Ola")
        val copy=Saved.read(decodeText(s.player.backup().encodeToByteArray()),true)!!
        val audio=FakeAudio(); val fresh=Player(audio,MemoryStore()); fresh.adopt(copy)
        assertEquals(s.player.songs,fresh.songs); assertEquals(s.player.likes,fresh.likes); assertEquals(s.player.playlists,fresh.playlists); assertEquals("Ola",fresh.nick)
        assertContentEquals(byteArrayOf(1,2,3),audio.images["moja.jpg"])
        // Ten sam plik ma po reinstalacji inny adres.
        fresh.add(listOf(Track("a","nowy","OLA","Lato")))
        assertEquals(4,fresh.songs.size); assertEquals(listOf("nowy","audius:x5dg3"),fresh.playlists.single().urls); assertTrue("nowy" in fresh.likes); assertEquals("słowa",fresh.lyrics["nowy"]); assertFalse("a" in fresh.lost)
    }
    @Test fun restoringAddsAndKeeps() {
        val s=Set(); s.player.create("Moja"); s.player.put("Moja",a)
        val text=s.player.backup()
        val other=Player(FakeAudio(),MemoryStore()); val d=Track("D","d"); other.add(listOf(d,a)); other.create("Moja"); other.put("Moja",d); other.create("Inna")
        other.adopt(Saved.read(text,true)!!)
        assertEquals(setOf("a","b","c","d"),other.songs.map { it.url }.toSet()); assertEquals(listOf("d","a"),other.playlists.first().urls); assertEquals(listOf("Moja","Inna"),other.playlists.map { it.name })
        assertEquals(setOf("b","c"),other.lost)
    }
    @Test fun foreignFilesAreNotTrusted() {
        assertNull(Saved.read("[1]",true)); assertNull(Saved.read("""{"a":1}""",true)); assertNull(Saved.read("zepsute",true))
        val bad=Saved.read("""{"songs":[["http://zly.pl/x.mp3","X","",""],["audius:../../x","Y","",""],["content://m/1","Z","",""],["audius:ab1","W","","","http://zly.pl/a.png"]],"playlists":[{"name":"P","cover":"own:../../library.json","urls":[]}],"pictures":{"../x.jpg":"AAAA"},"gains":[1,2]}""",true)!!
        assertEquals(listOf("content://m/1"),bad.songs.map { it.url }); assertEquals("",bad.playlists.single().cover); assertTrue(bad.pictures.isEmpty()); assertEquals(flat,bad.gains)
    }

    @Test fun readsM3u() {
        val list=readPlaylists("Trasa.m3u8","#EXTM3U\r\n#PLAYLIST:Na drogę\r\n#EXTINF:123 tvg=\"a,b\",Ola - Lato, lato\r\nhttps://youtu.be/abcdEFG-123\r\n\r\n../Muzyka/03. Ada - Szk%C5%82o.mp3\r\nC:\\Muzyka\\Miasto.mp3\r\n").single()
        assertEquals("Na drogę",list.name)
        assertEquals(listOf(Wanted("Lato, lato","Ola",link="https://youtu.be/abcdEFG-123"),Wanted("Szkło","Ada",link="../Muzyka/03. Ada - Szk%C5%82o.mp3"),Wanted("Miasto","",link="C:\\Muzyka\\Miasto.mp3")),list.songs)
        assertTrue(readPlaylists("x.m3u8","#EXTM3U\n#EXT-X-TARGETDURATION:10\n#EXTINF:9,\na.ts").isEmpty())
    }
    @Test fun readsCsv() {
        val exportify="\"Track URI\",\"Track Name\",\"Artist URI(s)\",\"Artist Name(s)\",\"Album Name\"\n\"spotify:track:1\",\"Say \"\"Hi\"\", ok\",\"x\",\"Ola,Kuba\",\"Lato\"\n"
        assertEquals(listOf(Listing("moja",listOf(Wanted("Say \"Hi\", ok","Ola,Kuba","Lato")))),readPlaylists("moja.csv",exportify))
        val many="Track name;Artist name;Album;Playlist name\nA;Ola;;Pierwsza\nB;Ada;;Druga\nC;Ola;;Pierwsza\n"
        assertEquals(listOf("Pierwsza" to 2,"Druga" to 1),readPlaylists("x.csv",many).map { it.name to it.songs.size })
        assertEquals("Tytuł A",readPlaylists("x.csv","Tytuł\tWykonawca\nTytuł A\tOla").single().songs.single().name)
        assertEquals("abcdEFG-123",readPlaylists("x.csv","Video ID,Playlist Video Creation Timestamp\nabcdEFG-123,2024").single().songs.single().link)
        assertTrue(readPlaylists("x.csv","to nie jest playlista").isEmpty()); assertTrue(readPlaylists("x.csv","").isEmpty())
    }
    @Test fun readsOldEncodings() {
        assertEquals("Zażółć",decodeText(byteArrayOf(0x5A,0x61,0xBF.toByte(),0xF3.toByte(),0xB3.toByte(),0xE6.toByte())))
        assertEquals("ą",decodeText(byteArrayOf(0xFF.toByte(),0xFE.toByte(),0x05,0x01))); assertEquals("ą",decodeText("\uFEFFą".encodeToByteArray()))
    }
    @Test fun comparesTitles() {
        fun same(w:Wanted,name:String,artist:String,sure:Boolean=true)=matches(w,Track(name,"u",artist),sure)
        assertTrue(same(Wanted("Song (feat. Ada) - 2011 Remaster","Beyoncé, Jay"),"SONG","beyonce")); assertTrue(same(Wanted("Don't Stop","Ola"),"Dont Stop","Ola"))
        assertTrue(same(Wanted("Song","Ola"),"Ola - Song [Official Audio]","label")); assertFalse(same(Wanted("Song","Ola"),"Song (Kuba Remix)","Ola")); assertFalse(same(Wanted("Song","Ola"),"Song","Ada"))
        assertTrue(same(Wanted("Song"),"Song","Ada",false)); assertFalse(same(Wanted("Song"),"Song","Ada"))
    }
    @Test fun importFindsSongs()=runBlocking {
        val s=Set()
        val lists=listOf(Listing("Trasa",listOf(Wanted("a","ola"),Wanted("The Night Air Was Cool","ATTLAS"),Wanted("Nie ma","Nikt"),Wanted("Film","Ada",link="https://youtu.be/abcdEFG-123"))),Listing("Pusta",listOf(Wanted("Nie ma","Nikt"))))
        s.player.create("Trasa")
        val job=Importer(s.player,Catalog(FakeWeb),lists,""); job.run(); job.run()
        assertEquals(listOf("Trasa 2" to 2),job.made); assertEquals(listOf("a","audius:x5dg3"),s.player.playlists.last().urls); assertEquals(3,job.missing.size); assertFalse(job.offline); assertTrue(job.ready)
        s.audio.tube=Tube({ _ -> }) { _,_ -> }
        Importer(s.player,Catalog(FakeWeb),lists.take(1),"").run(); assertEquals(listOf("a","audius:x5dg3","yt:abcdEFG-123"),s.player.playlists.last().urls)
    }

    @Test fun equalizerIsRememberedAndLeavesHeadroom() {
        val s=Set(); s.player.play(listOf(a)); assertTrue(s.audio.shaped.isEmpty())
        s.player.tune(presets[1].gains); assertEquals(presets[1].gains,s.audio.shaped); assertTrue(abs(s.audio.level-.501f)<.01f)
        val audio=FakeAudio(); val again=Player(audio,s.store); assertTrue(again.tuned); assertEquals(presets[1].gains,audio.shaped)
        s.player.tune(false); assertTrue(s.audio.shaped.isEmpty()); assertEquals(1f,s.audio.level)
        s.player.tune(presets[2].gains); assertEquals(1f,s.audio.level)
    }
    @Test fun spatialSoundIsRememberedAndMovesWithTheBackup() {
        val s=Set(); assertNull(s.audio.space); assertFalse(s.player.spacious)
        s.player.space(Rig.Five); s.player.space(2); assertEquals(Space(Rig.Five,2),s.audio.space)
        val audio=FakeAudio(); assertTrue(Player(audio,s.store).spacious); assertEquals(Space(Rig.Five,2),audio.space)
        // Telefon Apple zna tylko słuchawki.
        val phone=FakeAudio().apply { stages=listOf(Rig.Headphones) }; Player(phone,MemoryStore()).adopt(Saved.read(s.player.backup(),true)!!)
        assertEquals(Space(Rig.Headphones,2),phone.space)
        s.player.space(false); assertNull(s.audio.space)
        val broken=Saved.read("""{"songs":[],"stage":"Nic","depth":9}""",true)!!; assertEquals(Rig.Headphones,broken.stage); assertEquals(1,broken.depth)
        assertTrue((Rig.entries.map { it.label }+depths).all { it in words })
    }
    @Test fun curveAndPresets() {
        val gains=presets[1].gains
        assertEquals(6f,gainAt(gains,20.0)); assertEquals(4f,gainAt(gains,125.0)); assertEquals(0f,gainAt(gains,20000.0)); assertEquals(4.5f,gainAt(gains,88.4),.05f)
        assertTrue(presets.all { it.gains.size==tones.size }); assertTrue(presets.all { it.label in words || it.label=="Rock" })
    }
}
