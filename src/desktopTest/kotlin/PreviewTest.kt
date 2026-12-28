import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.unit.Density
import java.io.File
import kotlin.test.*

class PreviewTest {
    @Test fun timing() {
        assertEquals(listOf(Verse(72.5,"A"),Verse(null,"B")),verses("[01:12.50] A\nB"))
    }
    @Test fun links() {
        assertEquals("abcdEFG-123",youtubeId("https://youtu.be/abcdEFG-123?si=test"))
        assertEquals("abcdEFG-123",youtubeId("https://music.youtube.com/watch?v=abcdEFG-123&list=test"))
        assertNull(youtubeId("https://example.com/watch?v=abcdEFG-123"))
    }
    private val library=listOf("Low Tide" to "Mira Sol","Szkło" to "Ada Nurt","Amber Sky" to "Mira Sol","Miasto nocą" to "Kolej Północ","Afterglow" to "Vela","Błękit" to "Ada Nurt","Neon Coast" to "Vela","Ostatni tramwaj" to "Kolej Północ")
        .mapIndexed { i,(name,artist) -> Track(name,"$i",artist,listOf("Fala","Sól","Peron 4","Zorza","Kwiaty")[i%5]) }

    @OptIn(ExperimentalComposeUiApi::class)
    private fun shot(name:String,full:Boolean=true,setup:(Player,Nav,FakeAudio)->Unit={_,_,_->}) {
        val audio=FakeAudio()
        val player=Player(audio)
        val nav=Nav()
        if(full) {
            player.add(library)
            listOf(1,4,6).forEach { player.like(library[it]) }
            player.create("Trening"); player.create("Na wieczór"); listOf(6,4,1,3).forEach { player.put("Na wieczór",library[it]) }
            listOf(3,1,4).forEach { player.play(player.newest,library[it]) }
            player.play(player.newest,library[6])
            audio.time=74.0; player.poll()
        }
        setup(player,nav,audio)
        val dir=File("screenshots/redesign").apply { mkdirs() }
        val scene=ImageComposeScene(824,1740,Density(2f)) { Shell(player,nav) }
        try {
            var frame=scene.render(0)
            for(i in 1..60) { Thread.sleep(4); frame=scene.render(i*32_000_000L) }
            File(dir,"$name.png").writeBytes(frame.encodeToData()!!.bytes)
        } finally { scene.close() }
    }
    @Test fun screens() {
        shot("01-start")
        shot("02-pusta",false)
        shot("03-biblioteka") { _,n,_ -> n.tab=Tab.Library }
        shot("04-zwinieta") { _,n,_ -> n.tab=Tab.Library; n.compact=true }
        shot("05-utwory") { _,n,_ -> n.tab=Tab.Library; n.open(Kind.Songs) }
        shot("06-album") { _,n,_ -> n.tab=Tab.Library; n.open(Kind.Album,"Fala") }
        shot("07-playlista") { _,n,_ -> n.tab=Tab.Library; n.open(Kind.List,"Na wieczór") }
        shot("08-szukaj") { _,n,_ -> n.tab=Tab.Search }
        shot("09-wyniki") { _,n,_ -> n.tab=Tab.Search; n.query="ve" }
        shot("10-youtube") { _,n,_ -> n.tab=Tab.Search; n.query="https://youtu.be/abcdEFG-123" }
        shot("11-konto") { _,n,_ -> n.open(Kind.Account) }
        shot("12-odtwarzacz") { _,n,_ -> n.player=true }
        shot("13-pauza") { p,n,a -> n.player=true; a.playing=false; p.poll() }
        shot("14-tekst") { p,n,_ -> n.player=true; n.view=View.Lyrics; p.write(library[6],"[00:50.00] Pierwszy wers piosenki\n[01:02.00] Drugi wers jest trochę dłuższy od pierwszego\n[01:12.50] Teraz śpiewamy ten\n[01:20.00] A ten dopiero nadejdzie\n[01:31.00] I jeszcze jeden na koniec") }
        shot("15-kolejka") { p,n,_ -> n.player=true; n.view=View.Queue; p.shuffle(kotlin.random.Random(2)) }
        shot("17-okladki") { _,n,_ -> n.tab=Tab.Library; n.open(Kind.List,"Na wieczór"); n.dressing="Na wieczór" }
        shot("18-playlisty") { p,n,_ -> n.tab=Tab.Library; n.open(Kind.Playlists); (2..8).forEach { p.create("Playlista $it") } }
        shot("19-prywatnosc") { _,n,_ -> n.open(Kind.Privacy) }
        shot("16-menu") { p,n,_ -> n.menu=Menu(p.current!!) }
    }
}
