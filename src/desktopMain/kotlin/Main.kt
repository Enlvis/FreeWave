import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.*
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.*
import java.awt.Dimension
import java.awt.FileDialog
import java.awt.Frame
import java.awt.GraphicsEnvironment
import java.awt.Robot
import java.awt.event.InputEvent
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import javafx.application.Platform
import javafx.collections.MapChangeListener
import javafx.scene.image.Image
import javafx.scene.media.*
import javafx.util.Duration
import javax.imageio.ImageIO
import javax.sound.sampled.*
import javax.swing.SwingUtilities
import kotlinx.coroutines.runBlocking

class DesktopAudio : Audio {
    @Volatile private var player:MediaPlayer? = null
    @Volatile private var over = false
    @Volatile override var failed = false
    /** Powód błędu dla --check. */
    @Volatile var problem=""
        private set
    private var gain=1f
    override val playing get() = room?.playing ?: (player?.status == MediaPlayer.Status.PLAYING)
    /** JavaFX rzuca błędem, gdy pytanie o czas trafi na właśnie zamykany odtwarzacz. */
    override val time get() = room?.time ?: runCatching { player?.currentTime?.toSeconds() }.getOrNull() ?: 0.0
    override val duration get() = room?.duration ?: player?.totalDuration?.toSeconds() ?: 0.0
    override val ended get() = over || room?.ended==true

    override fun pick(add:(List<Track>)->Unit)=read(choose(t("Dodaj muzykę"),sounds,true),add)
    override val files:Files=DesktopFiles(::describe)
    private fun describe(files:List<File>)=files.flatMap { it.walkTopDown().filter { file -> file.isFile && file.extension.lowercase() in sounds }.sorted().toList() }.distinct().map { file ->
        val url=file.toURI().toASCIIString()
        val tags=tags(url,setOf("title","artist","album"))
        trackOf(file.name,url,tags["title"] as? String,tags["artist"] as? String,tags["album"] as? String)
    }
    /** Czyta pliki i całe foldery w tle, żeby okno się nie zacinało. */
    fun read(files:List<File>,add:(List<Track>)->Unit) {
        if(files.isEmpty()) return
        Thread {
            val tracks=describe(files)
            SwingUtilities.invokeLater { if(tracks.isNotEmpty()) add(tracks) }
        }.apply { isDaemon=true }.start()
    }
    /** JavaFX podaje tagi z opóźnieniem, a dla plików bez nich nie podaje nic, stąd limit czasu. */
    private fun tags(url:String,wanted:Set<String>):Map<String,Any> {
        val found=java.util.concurrent.ConcurrentHashMap<String,Any>()
        val done=CountDownLatch(1)
        Platform.runLater {
            try {
                val media=Media(url)
                fun note(key:String,value:Any?) { if(value!=null) found[key]=value; if(found.keys.containsAll(wanted)) done.countDown() }
                media.metadata.addListener(MapChangeListener { note(it.key,it.valueAdded) })
                media.metadata.forEach { (key,value) -> note(key,value) }
                val probe=MediaPlayer(media)
                probe.setOnReady { note("",null); Thread { Thread.sleep(150); done.countDown(); Platform.runLater { probe.dispose() } }.start() }
                probe.setOnError { done.countDown(); probe.dispose() }
            } catch(_:Exception) { done.countDown() }
        }
        done.await(2,TimeUnit.SECONDS)
        return found
    }
    override fun cover(url:String):ImageBitmap? {
        val image=tags(url,setOf("image"))["image"] as? Image ?: return null
        val w=image.width.toInt(); val h=image.height.toInt()
        if(w<=0 || h<=0) return null
        val copy=BufferedImage(w,h,BufferedImage.TYPE_INT_ARGB)
        for(y in 0 until h) for(x in 0 until w) copy.setRGB(x,y,image.pixelReader.getArgb(x,y))
        return copy.toComposeImageBitmap()
    }
    private val pictures=File(System.getProperty("user.home"),".freewave/covers")
    override fun pickImage(done:(String)->Unit) {
        val source=choose(t("Wybierz okładkę"),listOf("jpg","jpeg","png"),false).firstOrNull() ?: return
        val name="${java.util.UUID.randomUUID()}.${source.extension}"
        if(runCatching { source.copyTo(File(pictures,name)) }.isSuccess) done(name)
    }
    override fun image(name:String):ImageBitmap?=javax.imageio.ImageIO.read(File(pictures,name))?.toComposeImageBitmap()
    override fun decode(data:ByteArray):ImageBitmap?=skiaImage(data)
    override val loading get()=(finding || room?.started==false || player?.status==MediaPlayer.Status.UNKNOWN) && !failed
    override fun dropImage(name:String) { File(pictures,name).delete() }
    override fun imageFile(name:String):ByteArray?=runCatching { File(pictures,name).readBytes() }.getOrNull()
    override fun putImage(name:String,data:ByteArray) { runCatching { pictures.mkdirs(); File(pictures,name).writeBytes(data) } }
    override fun saveFile(name:String,text:String,done:(Boolean)->Unit) {
        val dialog=FileDialog(null as Frame?,t("Zapisz kopię"),FileDialog.SAVE)
        dialog.file=name
        dialog.isVisible=true
        val folder=dialog.directory ?: return
        val file=dialog.file ?: return
        done(runCatching { File(folder,file).writeText(text) }.isSuccess)
    }
    override fun openFile(done:(Picked)->Unit) {
        val file=choose(t("Wybierz plik"),listOf("json","csv","m3u","m3u8","txt"),false).firstOrNull() ?: return
        done(Picked(file.name,runCatching { check(file.length()<=FileLimit); file.readBytes() }.getOrNull(),file.parent.orEmpty()))
    }
    override val tunable=true
    @Volatile private var levels=emptyList<Float>()
    override fun equalize(gains:List<Float>) { levels=gains; room?.gains=gains; Platform.runLater { player?.let(::shape) } }
    /** JavaFX ma od razu dziesięć pasm z tymi samymi środkami co [tones]. */
    private fun shape(p:MediaPlayer) {
        p.audioEqualizer.bands.forEachIndexed { i,band -> band.gain=(levels.getOrNull(i) ?: 0f).toDouble().coerceIn(EqualizerBand.MIN_GAIN,EqualizerBand.MAX_GAIN) }
        p.audioEqualizer.isEnabled=levels.isNotEmpty()
    }
    override val stages=Rig.entries
    override fun speakers(done:(Int)->Unit) { Thread { val count=countSpeakers(); SwingUtilities.invokeLater { done(count) } }.apply { isDaemon=true }.start() }
    /** Odtwarzacz dźwięku przestrzennego. Gdy gra, [player] jest pusty. */
    @Volatile private var room:SpaceSound?=null
    @Volatile private var space:Space?=null
    /** Adres, z którego gra bieżący utwór, już po przekierowaniach i złożeniu. */
    @Volatile private var opened:String?=null
    /** Miejsce i stan, do których wraca utwór po zmianie odtwarzacza. Szybkie przełączanie go nie gubi. */
    @Volatile private var resume:Pair<Double,Boolean>?=null
    override fun surround(space:Space?) {
        val old=this.space
        this.space=space
        if((old==null)==(space==null)) { if(space!=null) room?.space=space; return }
        val address=opened ?: return
        if(ended || failed) return
        // Zmiana odtwarzacza w trakcie utworu: ten sam moment i ten sam stan.
        val (at,go)=resume ?: (time to (playing || loading))
        resume=at to go
        val mine=turn.incrementAndGet()
        finding=true
        room?.close(); room=null
        Platform.runLater { player?.dispose(); player=null }
        work(mine) { enter(address,mine,at,go) }
    }
    /** Numer ostatniego polecenia. Spóźniona odpowiedź sieci na starsze niczego już nie włączy. */
    private val turn=AtomicInteger()
    @Volatile private var finding=false
    private fun work(mine:Int,job:()->Unit) {
        Thread { try { job() } catch(e:Exception) { if(turn.get()==mine) { problem="$e"; failed=true; finding=false } } }.apply { isDaemon=true }.start()
    }
    override fun start(url:String) {
        val mine=turn.incrementAndGet()
        over=false
        failed=false
        problem=""
        finding=true
        opened=null
        resume=null
        room?.close(); room=null
        Platform.runLater { player?.dispose(); player=null }
        work(mine) {
            if(turn.get()==mine) sweep()
            val address=if(".m3u8" in url) gather(url,music) { turn.get()==mine }?.toURI()?.toASCIIString() ?: return@work
                else if(url.startsWith("https://")) follow(url) else url
            enter(address,mine)
        }
    }
    /** Wybiera odtwarzacz: własny dla dźwięku przestrzennego, a poza tym JavaFX. */
    private fun enter(address:String,mine:Int,at:Double=0.0,go:Boolean=true) {
        val space=space
        if(space==null) { Platform.runLater { open(address,mine,at,go) }; return }
        val file=if(address.startsWith("https://")) fetch(address,mine) ?: return else File(URI(address))
        synchronized(this) {
            if(turn.get()!=mine) return
            // Ktoś wyłączył dźwięk przestrzenny, zanim utwór się pobrał.
            val now=this.space ?: run { Platform.runLater { open(address,mine,at,go) }; return }
            opened=address
            resume=null
            room=SpaceSound(file,music,now,at,!go,{ why ->
                // Bez kodeka albo wolnego wyjścia lepiej zagrać zwyczajnie niż wcale.
                skipped=why
                Platform.runLater { val was=synchronized(this) { room }; if(turn.get()==mine && was!=null) { val then=was.time; room=null; open(address,mine,then,was.going) } }
            }).also { it.gains=levels; it.volume=gain }
            finding=false
        }
    }
    /** Powód, dla którego dźwięk przestrzenny nie zagrał. Widzi go --check. */
    @Volatile var skipped=""
        private set
    /** Własny odtwarzacz czyta tylko z dysku, więc utwór z sieci najpierw trafia do pliku. */
    private fun fetch(address:String,mine:Int):File? {
        music.mkdirs()
        val file=File.createTempFile("utwor",address.substringBefore('?').substringAfterLast('/').substringAfterLast('.',"mp3").filter(Char::isLetterOrDigit).take(5).let { ".${it.ifEmpty { "mp3" }}" },music)
        val link=URI(address).toURL().openConnection().apply { connectTimeout=10000; readTimeout=15000 }
        link.getInputStream().use { from -> file.outputStream().use { to ->
            val part=ByteArray(65536)
            while(true) {
                if(turn.get()!=mine) { to.close(); file.delete(); return null }
                val n=from.read(part)
                if(n<0) break
                to.write(part,0,n)
            }
        } }
        return file
    }
    private fun open(address:String,mine:Int,at:Double=0.0,go:Boolean=true) {
        if(turn.get()!=mine) return
        finding=false
        opened=address
        resume=null
        fun fail(why:String) { if(windows && address.startsWith("file:") && !address.endsWith(".wav")) decode(address,mine,why,at,go) else { problem=why; failed=true } }
        try {
            val p=MediaPlayer(Media(address))
            player=p
            p.setOnEndOfMedia { if(player===p) over=true }
            p.setOnError { if(player===p) { player=null; p.dispose(); fail("${p.error}") } }
            if(at>0) p.setOnReady { p.seek(Duration.seconds(at)) }
            p.volume=gain.toDouble(); shape(p); if(go) p.play()
        } catch(e:Exception) { fail("$e") }
    }
    /** Druga próba na Windows bez dekodera AAC, z którego korzysta JavaFX. */
    private fun decode(address:String,mine:Int,why:String,at:Double,go:Boolean) {
        finding=true
        Thread {
            val file=runCatching { music.mkdirs(); toWav(File(URI(address)),File.createTempFile("utwor",".wav",music)) { turn.get()==mine } }
            Platform.runLater {
                if(turn.get()!=mine) return@runLater
                file.getOrNull()?.let { open(it.toURI().toASCIIString(),mine,at,go) } ?: run { finding=false; problem="$why, ${file.exceptionOrNull()}"; failed=true }
            }
        }.apply { isDaemon=true }.start()
    }
    /** Złożone utwory z SoundCloud. Potrzebny jest tylko bieżący. */
    private val music=File(System.getProperty("java.io.tmpdir"),"freewave-music")
    fun sweep() { music.listFiles()?.forEach { it.delete() } }
    /** Audius i Internet Archive przekierowują na inny serwer, a JavaFX w Windows milknie na przekierowaniu. */
    private fun follow(url:String):String = runCatching {
        val link=URI(url).toURL().openConnection() as HttpURLConnection
        link.connectTimeout=10000; link.readTimeout=15000
        link.inputStream.use { }
        "${link.url}"
    }.getOrDefault(url)
    override fun volume(level:Float) { gain=level; room?.volume=level; Platform.runLater { player?.volume=level.toDouble() } }
    override fun toggle() { room?.toggle() ?: Platform.runLater { if(playing) player?.pause() else player?.play() } }
    override fun stop() { turn.incrementAndGet(); finding=false; over=false; opened=null; resume=null; room?.close(); room=null; Platform.runLater { player?.dispose(); player=null } }
    override fun seek(seconds:Double) { room?.seek(seconds) ?: Platform.runLater { over=false; player?.seek(Duration.seconds(seconds)) } }
}

class FileStore(private val file:File) : Store {
    override fun read() = file.takeIf { it.exists() }?.readText()
    /** Najpierw plik obok, potem podmiana, żeby przerwany zapis nie zepsuł biblioteki. */
    override fun write(value:String) { runCatching {
        file.parentFile.mkdirs()
        val fresh=File(file.path+".nowy")
        fresh.writeText(value)
        java.nio.file.Files.move(fresh.toPath(),file.toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING)
    } }
}

internal val sounds=listOf("mp3","m4a","wav","aif","aiff")

/** Systemowe okno wyboru plików. Windows filtruje po nazwie, a Mac i Linux przez filtr. */
private fun choose(title:String,kinds:List<String>,many:Boolean):List<File> {
    val dialog=FileDialog(null as Frame?,title,FileDialog.LOAD)
    dialog.isMultipleMode=many
    if(windows) dialog.file=kinds.joinToString(";") { "*.$it" } else dialog.setFilenameFilter { _,name -> name.substringAfterLast('.').lowercase() in kinds }
    dialog.isVisible=true
    return dialog.files.toList()
}

/**
 * --tv pokazuje wersję na telewizor, a strzałki i Enter działają jak pilot.
 * --check-many plik włącza po kolei wiele utworów i pisze, czy każdy ruszył. Używa tego relaunch-test.yml.
 * --simple włącza prostszy tryb rysowania, w który aplikacja wchodzi sama po dwóch nieudanych startach.
 * --check plik sprawdza zbudowaną aplikację: okno, internet i dźwięk. Używa tego build.yml.
 */
@OptIn(ExperimentalFoundationApi::class,ExperimentalComposeUiApi::class)
fun main(args:Array<String>) {
    val tv="--tv" in args
    // Gdy poprzednie okno się nie pokazało, na przykład przez sterownik karty graficznej, rysujemy prostszą drogą.
    val careful=start.begin() || "--simple" in args
    if(careful) System.setProperty("skiko.renderApi","SOFTWARE")
    Thread.setDefaultUncaughtExceptionHandler { _,e -> start.note(e) }
    // Mac ma jedną pętlę okien, więc JavaFX musi wiedzieć, że dzieli ją z AWT.
    if(mac) System.setProperty("macosx.embedded","true")
    Platform.startup { Platform.setImplicitExit(false) }
    val audio=DesktopAudio().apply { sweep() }
    val store=FileStore(File(System.getProperty("user.home"),".freewave/library.json"))
    val desk=Desk()
    val icon=ImageIO.read(DesktopAudio::class.java.getResource("/icon.png")).toComposeImageBitmap()
    if("--check" in args) check(audio,File(args.last()))
    if("--check-many" in args) checkMany(audio,File(args.last()))
    // Na małym ekranie okno musi się zmieścić razem z paskiem, bo inaczej nie da się go złapać.
    val area=room(GraphicsEnvironment.getLocalGraphicsEnvironment().defaultScreenDevice.defaultConfiguration)
    val fit=DpSize(minOf(1240,area.width-32).dp,minOf(820,area.height-32).dp)
    application {
        val state=rememberWindowState(size=if(tv) DpSize(960.dp,580.dp) else fit,position=WindowPosition(Alignment.Center))
        val discord=remember { Discord() }
        val close={ start.done(); discord.close(); Platform.exit(); exitApplication() }
        // Na Macu polecenie Zakończ (Cmd+Q, Dock) trafia do JavaFX, które bez własnych okien je odrzuca.
        if(mac) remember { Platform.runLater { runCatching {
            com.sun.glass.ui.Application.GetApplication().setEventHandler(object:com.sun.glass.ui.Application.EventHandler() {
                override fun handleQuitAction(app:com.sun.glass.ui.Application?,time:Long) { discord.close(); Runtime.getRuntime().halt(0) }
            })
        } } }
        // Mac zostawia swoje trzy kropki na tle aplikacji, a Windows i Linux dostają pasek z WindowBar.kt.
        val own=!tv && !mac
        Window(close,state,title="FreeWave",icon=BitmapPainter(icon),undecorated=own,transparent=own && !careful,onPreviewKeyEvent={ if(tv) false else desk.key(it) }) {
            LaunchedEffect(Unit) { window.minimumSize=Dimension(400,minOf(640,area.height)); dress(window); if(own && careful) cut(window); frame=window; opened.countDown(); kotlinx.coroutines.delay(3000); start.done() }
            val target=remember { object:DragAndDropTarget {
                override fun onDrop(event:DragAndDropEvent):Boolean {
                    val files=(event.dragData() as? DragData.FilesList)?.readFiles() ?: return false
                    audio.read(files.mapNotNull { runCatching { File(URI(it)) }.getOrNull() }) { desk.drop(it) }
                    return true
                }
            } }
            val body:@Composable androidx.compose.foundation.layout.BoxScope.()->Unit={
                App(audio,store,tv=tv,glass=::skiaGlass,desk=desk,updater=remember { DesktopUpdater(close) },presence=discord,bar=if(tv) 0.dp else barHeight,lights=mac && !tv)
                if(own) WindowBar(state,close)
            }
            val drops=Modifier.dragAndDropTarget({ it.dragData() is DragData.FilesList },target)
            if(own) Rounded(state.placement==WindowPlacement.Maximized,drops,body) else Box(drops,content=body)
        }
    }
    // JavaFX potrafi zostawić proces bez okna. Mac uznaje wtedy aplikację za włączoną i kliknięcie ikony nic nie robi.
    Runtime.getRuntime().halt(0)
}

private val opened=CountDownLatch(1)
private val start=Start(File(System.getProperty("user.home"),".freewave"),System.getProperty("freewave.build").orEmpty())
private var frame:Frame?=null

/** Przeciąga okno za pasek i klika maksymalizację jak użytkownik. */
private fun tryBar():String = runCatching {
    val window=frame ?: return "brak okna"
    Thread.sleep(3000)
    val robot=Robot().apply { autoDelay=60 }
    val before=window.bounds
    fun at(x:Int,y:Int)=robot.mouseMove(x,y)
    fun color(x:Int,y:Int)=robot.getPixelColor(x,y).let { "${it.red},${it.green},${it.blue}" }
    // Róg ma pokazywać to, co jest za oknem.
    val corner="róg ${color(before.x+3,before.y+3)}, obok okna ${color(before.x-6,before.y+3)}, w oknie ${color(before.x+60,before.y+60)}"
    at(before.x+before.width/2,before.y+18); robot.mousePress(InputEvent.BUTTON1_DOWN_MASK)
    for(i in 1..10) at(before.x+before.width/2-i*4,before.y+18+i*3)
    robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK); Thread.sleep(800)
    val moved=window.bounds
    at(moved.x+moved.width-86,moved.y+18); robot.mousePress(InputEvent.BUTTON1_DOWN_MASK); robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK); Thread.sleep(1500)
    val full=window.bounds
    "$corner, przesunięcie ${moved.x-before.x}, ${moved.y-before.y}, maksymalizacja z ${moved.width}x${moved.height} do ${full.width}x${full.height} w punkcie ${full.x}, ${full.y}"
}.getOrElse { "$it" }

/** Przełącza utwory tak, jak robi to człowiek: gra, przeskakuje w trakcie ładowania, pauzuje i wznawia. */
private fun checkMany(audio:DesktopAudio,report:File) {
    Thread {
        opened.await(60,TimeUnit.SECONDS)
        report.writeText("")
        fun note(text:String) { report.appendText(text+"\n") }
        /** Ile ms czeka się na wątek, przez który idą wszystkie polecenia. */
        fun answer():Long { val from=System.nanoTime(); val done=CountDownLatch(1); Platform.runLater { done.countDown() }; return if(done.await(20,TimeUnit.SECONDS)) (System.nanoTime()-from)/1_000_000 else -1 }
        val songs=runCatching { runBlocking { Catalog(Internet).trending() } }.getOrDefault(emptyList()).take(24)
        note("utwory: ${songs.size}")
        var bad=0
        songs.forEachIndexed { i,song ->
            // Co trzeci raz szybkie przeskakiwanie, zanim poprzedni utwór zdąży ruszyć.
            if(i%3==2) for(k in 1..3) { audio.start(streamUrl(songs[(i+k)%songs.size].url,"")!!); Thread.sleep(150L*k*k) }
            val from=System.nanoTime()
            audio.start(streamUrl(song.url,"")!!)
            for(n in 1..150) if(audio.time<.5 && !audio.failed) Thread.sleep(200) else break
            val ok=audio.time>=.5
            val took=(System.nanoTime()-from)/1_000_000
            var again=true
            if(ok && i%4==1) {
                audio.toggle(); Thread.sleep(1500); val held=audio.time; audio.toggle(); Thread.sleep(3000); again=audio.time>held+.5
            }
            if(!ok || !again) bad++
            note("${i+1} ${if(ok && again) "OK" else "BŁĄD"} po $took ms, ${audio.time} s, wznowienie $again, wątek ${answer()} ms, ${audio.problem.ifEmpty { "bez błędu" }} ${song.url}")
        }
        note("złych: $bad")
        Runtime.getRuntime().halt(if(bad==0 && songs.isNotEmpty()) 0 else 1)
    }.start()
}

/** Kończy z kodem 0, gdy okno się otworzyło i zagrał utwór z internetu. Dźwięk z pliku tylko opisuje. */
private fun check(audio:DesktopAudio,report:File) {
    Thread {
        val window=opened.await(60,TimeUnit.SECONDS)
        val bar=tryBar()
        val songs=runCatching { runBlocking { Catalog(Internet).trending() } }
        val song=songs.getOrNull()?.firstOrNull()
        // Z włączonym korektorem, bo ma nie przeszkadzać w graniu.
        audio.equalize(presets.last().gains)
        if(song!=null) {
            audio.start(streamUrl(song.url,"")!!)
            for(i in 1..60) if(audio.time<.5 && !audio.failed) Thread.sleep(500)
        }
        val first=audio.time>0
        // Drugi serwis, żeby awaria jednego nie wyglądała jak błąd aplikacji. Sprawdza też składanie strumienia SoundCloud.
        val stream=runCatching { runBlocking { val cloud=Cloud(Internet); cloud.search("lofi").take(5).firstNotNullOf { song -> runCatchingNetwork { cloud.stream(song.url.removePrefix(Source.SoundCloud.prefix)) } } } }
        val net="${audio.time} s z ${audio.duration}, ${audio.problem.ifEmpty { "bez błędu" }}"
        stream.getOrNull()?.let { audio.start(it); for(i in 1..80) if(audio.time<.5 && !audio.failed) Thread.sleep(500) else break }
        val second=stream.isSuccess && audio.time>0
        val heard=first || second
        val cloudy=stream.exceptionOrNull()?.toString() ?: "${audio.time} s z ${audio.duration}, ${audio.problem.ifEmpty { "bez błędu" }}"
        // Cichy plik WAV odróżnia brak karty dźwiękowej od kłopotu z siecią albo z MP3.
        val quiet=File.createTempFile("freewave",".wav")
        AudioSystem.write(AudioInputStream(ByteArrayInputStream(ByteArray(44100*4*5)),AudioFormat(44100f,16,2,true,false),44100L*5),AudioFileFormat.Type.WAVE,quiet)
        audio.start(quiet.toURI().toASCIIString())
        Thread.sleep(1000)
        for(i in 1..20) if(audio.time<.5 && !audio.failed) Thread.sleep(500)
        val plain="${audio.time} s z ${audio.duration}, ${audio.problem.ifEmpty { "bez błędu" }}"
        audio.surround(Space(Rig.Headphones,1)); audio.start(quiet.toURI().toASCIIString())
        for(i in 1..20) if(audio.time<.5 && !audio.failed) Thread.sleep(500)
        val wide="${audio.time} s z ${audio.duration}, głośniki ${countSpeakers()}, ${audio.skipped.ifEmpty { "bez błędu" }}"
        report.writeText("okno: $window\npasek: $bar\nutwory: ${songs.getOrNull()?.size ?: songs.exceptionOrNull()}\ndźwięk z Audius: $net\ndźwięk z SoundCloud: $cloudy\ndźwięk z pliku: $plain\ndźwięk przestrzenny: $wide\n")
        Runtime.getRuntime().halt(if(window && heard) 0 else 1)
    }.start()
}
