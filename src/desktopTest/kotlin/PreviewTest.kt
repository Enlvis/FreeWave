import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import java.io.File
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Runnable
import kotlin.test.*

/** Zastępuje główny wątek: zadania czekają w kolejce i wykonują się między klatkami. */
internal class FrameQueue:CoroutineDispatcher() {
    private val jobs=ConcurrentLinkedQueue<Runnable>()
    override fun dispatch(context:CoroutineContext,block:Runnable) { jobs.add(block) }
    fun drain() { while(true) (jobs.poll() ?: return).run() }
}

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
    private fun shot(name:String,full:Boolean=true,glass:Boolean=true,tv:Boolean=false,outputs:Boolean=false,update:Boolean=false,size:Pair<Int,Int> =if(tv) 1920 to 1080 else 824 to 1740,view:(@androidx.compose.runtime.Composable (Player)->Unit)?=null,setup:(Player,Nav,FakeAudio)->Unit={_,_,_->}) {
        // SHOTS ogranicza zrzuty do pasujących nazw, na przykład SHOTS=tv.
        System.getenv("SHOTS")?.let { if(!Regex(it).containsMatchIn(name)) return }
        val audio=FakeAudio()
        if(outputs) audio.outputs=object:Outputs {
            override val devices=listOf(Output("1","Telewizor w salonie"),Output("2","Głośnik w kuchni"))
            override val active=""
            override fun open() {}
        }
        val player=Player(audio)
        val nav=Nav()
        if(full) {
            player.add(library)
            listOf(1,4,6).forEach { player.like(library[it]) }
            player.create("Trening"); player.create("Na wieczór"); listOf(6,4,1,3).forEach { player.put("Na wieczór",library[it]) }
            listOf(3,1,4).forEach { player.play(player.newest,library[it]) }
            player.play(player.newest,library[6],from="Biblioteka")
            audio.time=74.0; player.poll()
        }
        setup(player,nav,audio)
        val dir=File("screenshots/redesign").apply { mkdirs() }
        val queue=FrameQueue()
        val fresh=if(!update) null else Updates(object:Updater { override val build=1; override val kind="windows"; override fun install(release:Release) {} },object:Web {
            override suspend fun text(url:String)="""{"build":2,"version":"0.3 beta","files":{"windows":{"url":"https://github.com/Enlvis/FreeWave/releases/x"}}}"""
            override suspend fun bytes(url:String)=ByteArray(0)
        }).also { kotlinx.coroutines.runBlocking { it.check() } }
        val scene=ImageComposeScene(size.first,size.second,Density(2f),queue) { CompositionLocalProvider(LocalGlass provides if(glass) ::skiaGlass else null,LocalBlur provides glass,LocalWeb provides FakeWeb,LocalUpdates provides fresh,LocalPresence provides if(size==2480 to 1580) object:Presence { override fun show(status:Status?) {} } else null) { if(view!=null) view(player) else if(tv) TvShell(player,nav) else if(size==2480 to 1580) CompositionLocalProvider(LocalBar provides barHeight) {
            Rounded(false) { Shell(player,nav); Box(Modifier.align(Alignment.TopEnd).padding(end=14.dp)) { Controls(false,{},{},{}) } }
        } else Shell(player,nav) } }
        try {
            var frame=scene.render(0)
            // Nazwa z „ruch” łapie klatkę w połowie przejścia na inną zakładkę.
            if("ruch" in name) { for(i in 1..60) { Thread.sleep(9); queue.drain(); scene.render(i*32_000_000L) }; nav.choose(Tab.Library); for(i in 1..7) { queue.drain(); frame=scene.render(60*32_000_000L+i*16_000_000L); Thread.sleep(9) } }
            else for(i in 1..90) { Thread.sleep(9); queue.drain(); frame=scene.render(i*32_000_000L) }
            File(dir,"$name.png").writeBytes(frame.encodeToData()!!.bytes)
        } finally { scene.close(); english=false; System.gc() }
    }
    @Test fun screens() {
        shot("01-start")
        shot("02-pusta",false)
        // Baner zatrzymany w trakcie przejścia, także między ostatnią a pierwszą planszą.
        listOf(.2f,.5f,.8f,-.5f).forEachIndexed { i,part -> shot("baner-${i+1}") { _,n,_ -> n.reel.take(); n.reel.pull(-part) } }
        shot("baner-5-tablet",size=2388 to 1668) { _,n,_ -> n.reel.take(); n.reel.pull(-.5f) }
        shot("03-biblioteka") { _,n,_ -> n.tab=Tab.Library }
        shot("04-zwinieta") { _,n,_ -> n.compact=true }
        shot("05-utwory") { _,n,_ -> n.tab=Tab.Library; n.open(Kind.Songs) }
        shot("06-album") { _,n,_ -> n.tab=Tab.Library; n.open(Kind.Album,"Fala") }
        shot("07-playlista") { _,n,_ -> n.tab=Tab.Library; n.open(Kind.List,"Na wieczór") }
        shot("08-szukaj") { _,n,_ -> n.tab=Tab.Search }
        shot("09-wyniki") { _,n,_ -> n.tab=Tab.Search; n.query="ve" }
        val song="[00:50.00] Pierwszy wers piosenki\n[01:02.00] Drugi wers jest trochę dłuższy od pierwszego\n[01:12.50] Teraz śpiewamy ten\n[01:20.00] A ten dopiero nadejdzie\n[01:31.00] I jeszcze jeden na koniec"
        val flat=2388 to 1668
        val tall=1668 to 2388
        shot("tab-1-start",size=flat,outputs=true)
        shot("tab-2-odtwarzacz",size=flat,outputs=true) { p,n,_ -> n.player=true; p.write(library[6],song) }
        shot("tab-3-przegladaj",size=flat) { _,n,_ -> n.tab=Tab.Search }
        shot("tab-4-biblioteka",size=flat) { _,n,_ -> n.tab=Tab.Library }
        shot("tab-5-playlista",size=flat) { _,n,_ -> n.tab=Tab.Library; n.open(Kind.List,"Na wieczór") }
        shot("tab-6-kolejka",size=flat) { _,n,_ -> n.player=true; n.view=View.Queue }
        shot("tab-7-start-pion",size=tall)
        shot("tab-8-odtwarzacz-pion",size=tall,outputs=true) { p,n,_ -> n.player=true; p.write(library[6],song) }
        val window=2480 to 1580
        shot("start-1-powitanie",full=false,view={ Welcome(it) { } })
        shot("start-2-jezyk",full=false,view={ Welcome(it,1) { } })
        shot("start-3-pc",full=false,size=window,view={ Welcome(it) { } })
        shot("start-4-pc-jezyk",full=false,size=window,view={ Welcome(it,1) { } })
        shot("start-5-tablet",full=false,size=tall,view={ Welcome(it,1) { } })
        shot("start-6-tv",full=false,size=1920 to 1080,view={ Welcome(it,1,true) { } })
        val asked:(Player,Nav,FakeAudio)->Unit={ p,_,_ -> p.prefer(setOf("Rock","Electronic","Lo-Fi","Jazz"),moods.map { it.audius }) }
        shot("gust-1-telefon",full=false,view={ Welcome(it,2) { } },setup=asked)
        shot("gust-2-pc",full=false,size=window,view={ Welcome(it,2) { } },setup=asked)
        shot("gust-3-tablet",full=false,size=tall,view={ Welcome(it,2) { } },setup=asked)
        shot("gust-4-tv",full=false,size=1920 to 1080,view={ Welcome(it,2,true) { } },setup=asked)
        shot("gust-5-maly",full=false,size=720 to 1280,view={ Welcome(it,2) { } })
        shot("en-1-start") { _,_,_ -> english=true }
        shot("en-2-konto") { _,n,_ -> english=true; n.open(Kind.Settings) }
        shot("en-3-pc",size=window) { _,n,_ -> english=true; n.tab=Tab.Search; n.query="night" }
        shot("en-4-tv",tv=true) { _,n,_ -> english=true; n.tab=Tab.Library }
        val words="[00:50.00] Pierwszy wers piosenki\n[01:02.00] Drugi wers jest trochę dłuższy od pierwszego\n[01:12.50] Teraz śpiewamy ten wers razem\n[01:20.00] A ten dopiero nadejdzie\n[01:31.00] I jeszcze jeden na koniec"
        val side=1740 to 824
        val sunset:(Player)->Unit={ it.play(it.newest,library[2],from="Biblioteka"); it.write(library[2],words); it.audio.seek(74.0); it.poll() }
        shot("gra-1-telefon",outputs=true) { p,n,_ -> n.player=true; p.write(library[6],words) }
        shot("gra-2-poziom",size=side,outputs=true) { p,n,_ -> n.player=true; sunset(p) }
        shot("gra-3-poziom-tekst",size=side,outputs=true) { p,n,_ -> n.player=true; n.view=View.Lyrics; sunset(p) }
        shot("gra-4-poziom-kolejka",size=side,outputs=true) { p,n,_ -> n.player=true; n.view=View.Queue; sunset(p) }
        shot("gra-5-pc",size=window) { p,n,_ -> n.player=true; sunset(p) }
        shot("gra-6-pc-tekst",size=window) { p,n,_ -> n.player=true; n.view=View.Lyrics; sunset(p) }
        shot("gra-7-tv",tv=true) { p,n,_ -> n.player=true; sunset(p) }
        shot("gra-8-telefon-tekst") { p,n,_ -> n.player=true; n.view=View.Lyrics; p.write(library[6],words) }
        shot("gra-9-telefon-kolejka") { p,n,_ -> n.player=true; n.view=View.Queue }
        shot("alb-1-wyniki") { _,n,_ -> n.tab=Tab.Search; n.query="night"; n.filter="Audius" }
        shot("alb-2-album") { _,n,_ -> n.tab=Tab.Search; n.open(Kind.Online,"audius:kpgMNk3") }
        shot("alb-3-pc",size=window) { p,n,_ -> p.key("0123abcd"); n.tab=Tab.Search; n.query="night" }
        shot("alb-4-tv",tv=true) { _,n,_ -> n.tab=Tab.Search; n.query="night" }
        val film:(Player,Nav,FakeAudio)->Unit={ p,_,a ->
            a.tube=Tube({ m -> androidx.compose.foundation.layout.Box(m.background(androidx.compose.ui.graphics.Color(0xFF203040))) { androidx.compose.material3.Text("film YouTube",androidx.compose.ui.Modifier.align(Alignment.Center),color=androidx.compose.ui.graphics.Color.White) } }) { code,done -> if("look" in code) done("1|1|74|199|0") }
            val song=tubeTrack("abcdEFG-123","Vela - Neon Coast (Official Video)","Vela"); p.play(listOf(song)+library,song,from="YouTube"); p.poll(); p.poll()
        }
        shot("yt-1-rog",setup=film)
        shot("yt-2-odtwarzacz") { p,n,a -> film(p,n,a); n.player=true }
        shot("yt-3-kolejka") { p,n,a -> film(p,n,a); n.player=true; n.view=View.Queue }
        shot("yt-4-menu") { p,n,a -> film(p,n,a); n.player=true; n.menu=Menu(p.current!!) }
        shot("yt-5-poziom",size=side) { p,n,a -> film(p,n,a); n.player=true }
        shot("yt-6-maly",size=720 to 1280) { p,n,a -> film(p,n,a); n.player=true }
        shot("yt-7-link") { p,n,a -> film(p,n,a); n.tab=Tab.Search; n.query="https://youtu.be/abcdEFG-123" }
        shot("yt-8-tablet",size=flat) { p,n,a -> film(p,n,a); n.player=true; n.view=View.Queue }
        shot("okno-1-telefon") { _,n,_ -> n.open(Kind.Settings); n.popup="jamendo" }
        shot("okno-4-soundcloud") { _,n,_ -> n.open(Kind.Settings); n.popup="soundcloud" }
        shot("okno-5-soundcloud",size=window) { p,n,_ -> p.joinCloud("2-123456-789-abcdefXYZ","Ada Fala"); n.open(Kind.Settings); n.popup="soundcloud" }
        shot("szukaj-1-soundcloud") { _,n,_ -> n.tab=Tab.Search; n.query="night" }
        shot("szukaj-2-link") { _,n,_ -> n.tab=Tab.Search; n.query="https://soundcloud.com/mira/101" }
        shot("okno-2-pc",size=window) { _,n,_ -> n.open(Kind.Settings); n.popup="youtube" }
        shot("sen-1-wybor") { _,n,_ -> n.dozing=true }
        shot("sen-2-odlicza",outputs=true) { p,n,_ -> n.player=true; p.sleep(30); n.dozing=true }
        shot("sen-3-odtwarzacz",outputs=true) { p,n,_ -> n.player=true; p.sleep(45) }
        shot("sen-4-pc",size=window) { p,n,_ -> n.open(Kind.Settings); p.sleep(0); n.dozing=true }
        shot("sen-5-tv",tv=true) { p,n,_ -> n.player=true; p.sleep(30) }
        shot("sen-6-ustawienia") { p,n,_ -> n.open(Kind.Settings); p.tune(presets[1].gains) }
        shot("sen-7-poziom",size=side,outputs=true) { p,n,_ -> n.player=true; sunset(p); p.sleep(30) }
        shot("sen-8-menu") { p,n,_ -> n.player=true; n.menu=Menu(p.current!!) }
        shot("kor-1-telefon") { p,n,_ -> n.player=true; p.tune(presets[6].gains); n.tuning=true }
        shot("kor-2-pc",size=window) { p,n,_ -> n.open(Kind.Settings); p.tune(presets[1].gains); n.tuning=true }
        shot("kor-3-tv",tv=true) { p,n,_ -> n.open(Kind.Settings); p.tune(presets[1].gains) }
        shot("kor-4-maly",size=720 to 1280) { _,n,_ -> n.tuning=true }
        shot("prz-1-telefon") { p,n,a -> n.player=true; a.playing=true; p.space(true); p.poll(); n.spacing=true }
        shot("prz-2-pc",size=window) { p,n,a -> n.open(Kind.Settings); a.count=2; a.playing=true; p.space(Rig.Seven); p.poll(); n.spacing=true }
        shot("prz-3-tv",tv=true) { p,n,_ -> n.open(Kind.Settings); p.space(Rig.Five) }
        shot("prz-4-maly",size=720 to 1280) { _,n,_ -> n.spacing=true }
        shot("prz-5-ustawienia") { p,n,_ -> n.open(Kind.Settings); p.space(Rig.Five) }
        shot("kopia-1-telefon") { _,n,_ -> n.open(Kind.Settings); n.popup="backup" }
        shot("import-1-telefon") { _,n,_ -> n.tab=Tab.Library; n.open(Kind.Playlists); n.popup="import" }
        shot("import-2-wynik",size=window) { p,n,_ ->
            val lists=listOf(Listing("Trasa",listOf(Wanted("Low Tide","Mira Sol"),Wanted("The Night Air Was Cool","ATTLAS"))+(1..9).map { Wanted("Nieznana piosenka $it","Znany zespół") }))
            n.importer=Importer(p,Catalog(FakeWeb),lists,"").also { kotlinx.coroutines.runBlocking { it.run() } }; n.open(Kind.Settings); n.popup="import"
        }
        shot("import-3-angielski") { _,n,_ -> english=true; n.open(Kind.Settings); n.popup="import" }
        shot("okno-3-reset",size=window) { _,n,_ -> n.popup="reset" }
        val disk=object:Files {
            override val places=listOf(FilePlace("Muzyka","/m"),FilePlace("Pobrane","/p"),FilePlace("Pulpit","/d"),FilePlace("Dokumenty","/x"))
            override suspend fun open(path:String)=listOf(FileItem("Albumy","/m/a",true),FileItem("Koncerty","/m/k",true))+library.map { FileItem(it.name+".mp3","/m/"+it.name,false,"MP3, 7,4 MB") }
            override fun above(path:String)=FilePlace("Dom","/")
            override suspend fun read(paths:List<String>)=emptyList<Track>()
        }
        shot("pliki-1-telefon") { _,n,a -> a.files=disk; n.picking=true }
        shot("pliki-2-pc",size=window) { _,n,a -> a.files=disk; n.picking=true }
        val quiet=object:Wire { override val links=4; override suspend fun listen(room:String,hear:(String)->Unit) {}; override fun send(room:String,text:String) {} }
        fun party(p:Player,n:Nav) {
            p.rename("Ola"); val room=Room(p,"4N3E-E5D9",true,quiet); n.room=room
            for((i,name) in listOf("Kuba","Zosia","Marek").withIndex()) room.hear(Keys("4N3E-E5D9").lock("""{"k":"here","m":"m$i","n":${p.now()+i},"d":${p.now()},"a":"$name","s":${p.now()+i*1000+5},"l":false}"""))
            room.tick()
        }
        shot("pokoj-1-drzwi") { _,n,_ -> n.rooming=true }
        shot("pokoj-2-wnetrze") { p,n,_ -> party(p,n); n.rooming=true }
        shot("pokoj-3-pc",size=window) { p,n,_ -> party(p,n); n.rooming=true }
        shot("pokoj-4-odtwarzacz") { p,n,_ -> party(p,n); n.player=true }
        shot("pokoj-5-nad-odtwarzaczem") { p,n,_ -> party(p,n); n.player=true; n.rooming=true }
        val calm:(Player,Nav)->Unit={ p,n -> party(p,n); n.room!!.let { room -> room.react(0); room.react(1); room.react(2) } }
        shot("ss-1-start",setup={ p,n,a -> parseAudius(AudiusSample).take(3).forEach(p::like); sunset(p) })
        shot("ss-2-odtwarzacz",outputs=true) { p,n,_ -> n.player=true; sunset(p); p.like(library[2]) }
        shot("ss-3-tekst") { p,n,_ -> n.player=true; n.view=View.Lyrics; sunset(p) }
        shot("ss-4-przegladaj") { p,n,_ -> n.tab=Tab.Search; sunset(p) }
        shot("ss-5-pokoj") { p,n,_ -> sunset(p); calm(p,n); n.rooming=true }
        shot("ss-7-pokoj-zakladanie") { p,n,_ -> sunset(p); p.rename("Ola"); n.rooming=true }
        shot("ss-8-pokoj-odtwarzacz") { p,n,_ -> sunset(p); calm(p,n); n.player=true }
        shot("ss-9-pokoj-komputer",size=window) { p,n,_ -> sunset(p); calm(p,n); n.rooming=true }
        shot("szklo-ruch") { p,_,_ -> sunset(p) }
        shot("ss-6-playlista") { p,n,_ -> n.tab=Tab.Library; n.open(Kind.List,"Na wieczór"); sunset(p) }
        val learned:(Player,Nav,FakeAudio)->Unit={ p,_,_ -> parseAudius(AudiusSample).take(3).forEach(p::like) }
        shot("pol-1-telefon",setup=learned)
        shot("pol-2-pc",size=window,setup=learned)
        shot("pol-3-tv",tv=true,setup=learned)
        shot("pol-4-pusta",full=false,setup=learned)
        shot("ust-1-telefon",update=true) { _,n,_ -> n.open(Kind.Settings) }
        shot("ust-2-pc",size=window,update=true) { _,n,_ -> n.open(Kind.Settings) }
        shot("nowa-1-telefon",update=true)
        shot("nowa-2-pc",size=window,update=true) { _,n,_ -> n.tab=Tab.Library }
        shot("nowa-3-tv",tv=true,update=true)
        shot("pc-1-start",size=window)
        shot("pc-5-mac",size=window,view={ CompositionLocalProvider(LocalBar provides barHeight,LocalLights provides true) { Shell(it,Nav()) } })
        shot("pc-2-odtwarzacz",size=window) { p,n,_ -> n.player=true; p.write(library[6],song) }
        shot("pc-3-utwory",size=window) { _,n,_ -> n.tab=Tab.Library; n.open(Kind.Songs) }
        shot("pc-4-wyniki",size=window) { _,n,_ -> n.tab=Tab.Search; n.query="night" }
        shot("tv-1-start",tv=true)
        shot("tv-2-odtwarzacz",tv=true) { p,n,_ -> n.player=true; p.write(library[6],song) }
        shot("tv-3-przegladaj",tv=true) { _,n,_ -> n.tab=Tab.Search }
        shot("tv-4-wyniki",tv=true) { _,n,_ -> n.tab=Tab.Search; n.query="night" }
        shot("tv-5-biblioteka",tv=true) { _,n,_ -> n.tab=Tab.Library }
        shot("tv-6-playlista",tv=true) { _,n,_ -> n.tab=Tab.Library; n.open(Kind.List,"Na wieczór") }
        shot("tv-7-nowy",full=false,tv=true)
        shot("tv-8-o-aplikacji",tv=true) { _,n,_ -> n.open(Kind.Settings) }
        shot("tv-1-polaczony",outputs=true) { p,n,a -> val near=a.outputs!!.devices; a.outputs=object:Outputs { override val devices=near; override val active="Telewizor w salonie"; override fun open() {} }; p.poll(); sunset(p); n.player=true; n.casting=true }
        shot("30-telewizory",outputs=true) { _,n,_ -> n.player=true; n.casting=true }
        shot("25-gatunek") { _,n,_ -> n.tab=Tab.Search; n.open(Kind.Genre,"Jazz") }
        shot("26-archive") { _,n,_ -> n.tab=Tab.Search; n.open(Kind.Online,"ia:rainbow") }
        shot("27-konto-serwisy") { _,n,_ -> n.open(Kind.Settings) }
        shot("28-brak-sieci") { _,n,_ -> n.tab=Tab.Search; n.open(Kind.Genre,"Rock") }
        shot("29-menu-sieci") { _,n,_ -> n.menu=Menu(parseAudius(AudiusSample).first()) }
        shot("10-youtube") { _,n,_ -> n.tab=Tab.Search; n.query="https://youtu.be/abcdEFG-123" }
        shot("11-konto") { _,n,_ -> n.open(Kind.Settings) }
        shot("12-odtwarzacz") { p,n,_ -> n.player=true; p.write(library[6],"[01:10.00] Teraz śpiewamy ten wers\n[01:20.00] A ten dopiero nadejdzie") }
        shot("13-pauza") { p,n,a -> n.player=true; a.playing=false; p.poll() }
        shot("14-tekst") { p,n,_ -> n.player=true; n.view=View.Lyrics; p.write(library[6],"[00:50.00] Pierwszy wers piosenki\n[01:02.00] Drugi wers jest trochę dłuższy od pierwszego\n[01:12.50] Teraz śpiewamy ten\n[01:20.00] A ten dopiero nadejdzie\n[01:31.00] I jeszcze jeden na koniec") }
        shot("15-kolejka") { p,n,_ -> n.player=true; n.view=View.Queue; p.shuffle(kotlin.random.Random(2)) }
        shot("17-okladki") { _,n,_ -> n.tab=Tab.Library; n.open(Kind.List,"Na wieczór"); n.dressing="Na wieczór" }
        shot("18-playlisty") { p,n,_ -> n.tab=Tab.Library; n.open(Kind.Playlists); (2..8).forEach { p.create("Playlista $it") } }
        shot("19-prywatnosc") { _,n,_ -> n.open(Kind.Privacy) }
        val bright=ImageBitmap(400,400).also { Canvas(it).apply {
            drawRect(0f,0f,400f,400f,Paint().apply { color=Color(0xFFF4F1E4) })
            for(i in 0..5) drawCircle(Offset(60f+56f*i,150f+18f*i),70f,Paint().apply { color=listOf(Color(0xFFFFD23F),Color(0xFF7FD8C4),Color(0xFFFFFFFF))[i%3] })
        } }
        shot("20-jasna") { p,n,_ -> library.forEach { p.covers[it.url]=bright }; n.player=true }
        shot("21-jasny-tekst") { p,n,_ -> library.forEach { p.covers[it.url]=bright }; n.player=true; n.view=View.Lyrics; p.write(library[6],(0..14).joinToString("\n") { "[01:${(it*3).toString().padStart(2,'0')}.00] Wers numer $it, trochę dłuższy" }) }
        shot("22-jasny-start") { p,_,_ -> library.forEach { p.covers[it.url]=bright } }
        shot("23-starszy-android",glass=false) { _,n,_ -> n.tab=Tab.Library }
        shot("24-starszy-odtwarzacz",glass=false) { p,n,_ -> n.player=true; n.view=View.Lyrics; p.write(library[6],(0..14).joinToString("\n") { "[01:${(it*3).toString().padStart(2,'0')}.00] Wers numer $it, trochę dłuższy" }) }
        shot("16-menu") { p,n,_ -> n.menu=Menu(p.current!!) }
    }
}
