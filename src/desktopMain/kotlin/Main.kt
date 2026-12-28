import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.layout.Box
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
import java.net.URI
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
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
    @Volatile override var ended = false
    @Volatile override var failed = false
    /** Powód błędu dla --check. */
    @Volatile var problem=""
        private set
    private var gain=1f
    override val playing get() = player?.status == MediaPlayer.Status.PLAYING
    val state get()="${player?.status}/${player?.bufferProgressTime?.toSeconds()}"
    override val time get() = player?.currentTime?.toSeconds() ?: 0.0
    override val duration get() = player?.totalDuration?.toSeconds() ?: 0.0

    override fun pick(add:(List<Track>)->Unit)=read(choose(t("Dodaj muzykę"),sounds,true),add)
    /** Czyta pliki i całe foldery w tle, żeby okno się nie zacinało. */
    fun read(files:List<File>,add:(List<Track>)->Unit) {
        if(files.isEmpty()) return
        Thread {
            val tracks=files.flatMap { it.walkTopDown().filter { file -> file.isFile && file.extension.lowercase() in sounds }.sorted().toList() }.map { file ->
                val url=file.toURI().toASCIIString()
                val tags=tags(url,setOf("title","artist","album"))
                trackOf(file.name,url,tags["title"] as? String,tags["artist"] as? String,tags["album"] as? String)
            }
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
    override val loading get()=player?.status==MediaPlayer.Status.UNKNOWN && !failed
    override fun dropImage(name:String) { File(pictures,name).delete() }
    override fun start(url:String) {
        ended=false
        failed=false
        problem=""
        Platform.runLater {
            player?.dispose()
            player=null
            try {
                val p = MediaPlayer(Media(url))
                player=p
                p.setOnEndOfMedia { if(player===p) ended=true }
                p.setOnError { if(player===p) { problem="${p.error}"; failed=true } }
                p.volume=gain.toDouble(); p.play()
            } catch(e:Exception) { problem="$e"; failed=true }
        }
    }
    override fun volume(level:Float) { gain=level; Platform.runLater { player?.volume=level.toDouble() } }
    override fun toggle() = Platform.runLater { if(playing) player?.pause() else player?.play() }
    override fun stop() { ended=false; Platform.runLater { player?.dispose(); player=null } }
    override fun seek(seconds:Double) = Platform.runLater { ended=false; player?.seek(Duration.seconds(seconds)) }
}

class FileStore(private val file:File) : Store {
    override fun read() = file.takeIf { it.exists() }?.readText()
    override fun write(value:String) { runCatching { file.parentFile.mkdirs(); file.writeText(value) } }
}

private val sounds=listOf("mp3","m4a","wav","aif","aiff")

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
 * --check plik sprawdza zbudowaną aplikację: okno, internet i dźwięk. Używa tego build.yml.
 */
@OptIn(ExperimentalFoundationApi::class,ExperimentalComposeUiApi::class)
fun main(args:Array<String>) {
    val tv="--tv" in args
    // Mac ma jedną pętlę okien, więc JavaFX musi wiedzieć, że dzieli ją z AWT.
    if(mac) System.setProperty("macosx.embedded","true")
    Platform.startup { Platform.setImplicitExit(false) }
    val audio=DesktopAudio()
    val store=FileStore(File(System.getProperty("user.home"),".freewave/library.json"))
    val desk=Desk()
    val icon=ImageIO.read(DesktopAudio::class.java.getResource("/icon.png")).toComposeImageBitmap()
    if("--check" in args) check(audio,File(args.last()))
    // Na małym ekranie okno musi się zmieścić razem z paskiem, bo inaczej nie da się go złapać.
    val area=room(GraphicsEnvironment.getLocalGraphicsEnvironment().defaultScreenDevice.defaultConfiguration)
    val fit=DpSize(minOf(1240,area.width-32).dp,minOf(820,area.height-32).dp)
    application {
        val state=rememberWindowState(size=if(tv) DpSize(960.dp,580.dp) else fit,position=WindowPosition(Alignment.Center))
        val close={ Platform.exit(); exitApplication() }
        // Mac zostawia swoje trzy kropki na tle aplikacji, a Windows i Linux dostają pasek z WindowBar.kt.
        val own=!tv && !mac
        Window(close,state,title="FreeWave",icon=BitmapPainter(icon),undecorated=own,onPreviewKeyEvent={ if(tv) false else desk.key(it) }) {
            LaunchedEffect(Unit) { window.minimumSize=Dimension(400,minOf(640,area.height)); dress(window); frame=window; opened.countDown() }
            val target=remember { object:DragAndDropTarget {
                override fun onDrop(event:DragAndDropEvent):Boolean {
                    val files=(event.dragData() as? DragData.FilesList)?.readFiles() ?: return false
                    audio.read(files.mapNotNull { runCatching { File(URI(it)) }.getOrNull() }) { desk.drop(it) }
                    return true
                }
            } }
            Box(Modifier.dragAndDropTarget({ it.dragData() is DragData.FilesList },target)) {
                App(audio,store,tv=tv,glass=::skiaGlass,desk=desk,bar=if(tv) 0.dp else barHeight)
                if(own) WindowBar(state,close)
            }
        }
    }
}

private val opened=CountDownLatch(1)
private var frame:Frame?=null

/** Przeciąga okno za pasek i klika maksymalizację jak użytkownik. */
private fun tryBar():String = runCatching {
    val window=frame ?: return "brak okna"
    Thread.sleep(3000)
    val robot=Robot().apply { autoDelay=60 }
    val before=window.bounds
    fun at(x:Int,y:Int)=robot.mouseMove(x,y)
    at(before.x+before.width/2,before.y+18); robot.mousePress(InputEvent.BUTTON1_DOWN_MASK)
    for(i in 1..10) at(before.x+before.width/2-i*4,before.y+18+i*3)
    robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK); Thread.sleep(800)
    val moved=window.bounds
    at(moved.x+moved.width-72,moved.y+18); robot.mousePress(InputEvent.BUTTON1_DOWN_MASK); robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK); Thread.sleep(1500)
    val full=window.bounds
    "przesunięcie ${moved.x-before.x}, ${moved.y-before.y}, maksymalizacja z ${moved.width}x${moved.height} do ${full.width}x${full.height} w punkcie ${full.x}, ${full.y}"
}.getOrElse { "$it" }

/** Kończy z kodem 0, gdy okno się otworzyło i serwis z muzyką odpowiedział. Serwery budujące nie mają głośników, więc dźwięk tylko opisuje. */
private fun check(audio:DesktopAudio,report:File) {
    Thread {
        val window=opened.await(60,TimeUnit.SECONDS)
        val bar=tryBar()
        val songs=runCatching { runBlocking { Catalog(Internet).trending() } }
        val all=songs.getOrNull().orEmpty()
        val song=all.firstOrNull()
        /** Gra i zapisuje, co się działo co kilka sekund. */
        fun listen(url:String,seconds:Int):String {
            val began=System.nanoTime()
            val seen=StringBuilder()
            audio.start(url)
            for(i in 1..seconds*2) {
                Thread.sleep(500)
                if(i%6==0) seen.append(" ${i/2}s:${audio.state}")
                if(audio.time>=.5 || audio.failed) break
            }
            return "${audio.time} s z ${audio.duration} po ${(System.nanoTime()-began)/1000000} ms, ${audio.problem.ifEmpty { "bez błędu" }}$seen"
        }
        val lines=ArrayList<String>()
        val relay=Relay()
        for(one in all.drop(1).take(2)+listOfNotNull(song)) {
            val url=streamUrl(one.url,"")!!
            lines+=runCatching {
                val at=System.nanoTime()
                val link=URI(url).toURL().openConnection() as java.net.HttpURLConnection
                val size=link.contentLengthLong
                val kind=link.contentType
                val head=link.inputStream.use { it.readNBytes(3_000_000) }
                val took=(System.nanoTime()-at)/1000000
                val copy=File.createTempFile("freewave",".mp3").apply { writeBytes(head) }
                "sieć: $size B, $kind, 3 MB w $took ms | plik mp3: "+listen(copy.toURI().toASCIIString(),15)
            }.getOrElse { "$it" }
            lines+="pośrednik: "+listen(relay.link(url),25)
            lines+="adres końcowy: "+runCatching {
                val link=URI(url).toURL().openConnection() as java.net.HttpURLConnection
                link.inputStream.use { }
                listen(link.url.toString(),12)
            }.getOrElse { "$it" }
        }
        val online=lines.joinToString("\n")
        // Cichy plik WAV odróżnia brak karty dźwiękowej od kłopotu z siecią albo z MP3.
        val quiet=File.createTempFile("freewave",".wav")
        AudioSystem.write(AudioInputStream(ByteArrayInputStream(ByteArray(44100*4*5)),AudioFormat(44100f,16,2,true,false),44100L*5),AudioFileFormat.Type.WAVE,quiet)
        audio.start(quiet.toURI().toASCIIString())
        for(i in 1..20) if(audio.time<.5 && !audio.failed) Thread.sleep(500)
        report.writeText("okno: $window\npasek: $bar\nutwory: ${songs.getOrNull()?.size ?: songs.exceptionOrNull()}\n$online\ndźwięk z pliku: ${audio.time} s z ${audio.duration}, ${audio.problem.ifEmpty { "bez błędu" }}\n")
        Runtime.getRuntime().halt(if(window && song!=null) 0 else 1)
    }.start()
}
