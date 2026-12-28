import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.*
import java.awt.image.BufferedImage
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import javafx.application.Platform
import javafx.collections.MapChangeListener
import javafx.scene.image.Image
import javafx.scene.media.*
import javafx.util.Duration
import javax.swing.JFileChooser
import javax.swing.SwingUtilities
import javax.swing.filechooser.FileNameExtensionFilter

class DesktopAudio : Audio {
    @Volatile private var player:MediaPlayer? = null
    @Volatile override var ended = false
    @Volatile override var failed = false
    private var gain=1f
    override val playing get() = player?.status == MediaPlayer.Status.PLAYING
    override val time get() = player?.currentTime?.toSeconds() ?: 0.0
    override val duration get() = player?.totalDuration?.toSeconds() ?: 0.0

    override fun pick(add:(List<Track>)->Unit) {
        val chooser = JFileChooser().apply {
            isMultiSelectionEnabled = true
            fileFilter = FileNameExtensionFilter("Audio", "mp3","wav","m4a","aif","aiff")
        }
        if(chooser.showOpenDialog(null)!=JFileChooser.APPROVE_OPTION) return
        val files=chooser.selectedFiles.toList()
        Thread {
            val tracks=files.map { file ->
                val url=file.toURI().toASCIIString()
                val tags=tags(url,setOf("title","artist","album"))
                trackOf(file.name,url,tags["title"] as? String,tags["artist"] as? String,tags["album"] as? String)
            }
            SwingUtilities.invokeLater { add(tracks) }
        }.start()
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
        val chooser=JFileChooser().apply { fileFilter=FileNameExtensionFilter("Obrazy","jpg","jpeg","png") }
        if(chooser.showOpenDialog(null)!=JFileChooser.APPROVE_OPTION) return
        val source=chooser.selectedFile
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
        Platform.runLater {
            player?.dispose()
            player=null
            try {
                val p = MediaPlayer(Media(url))
                player=p
                p.setOnEndOfMedia { if(player===p) ended=true }
                p.setOnError { if(player===p) failed=true }
                p.volume=gain.toDouble(); p.play()
            } catch (_:Exception) { failed=true }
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

/** Dopisz --tv, żeby zobaczyć wersję na telewizor. Strzałki i Enter działają jak pilot. */
fun main(args:Array<String>) {
    val tv="--tv" in args
    Platform.startup { Platform.setImplicitExit(false) }
    val audio = DesktopAudio()
    val store = FileStore(File(System.getProperty("user.home"),".freewave/library.json"))
    application {
        Window({ Platform.exit(); exitApplication() },title="FreeWave",icon=rememberVectorPainter(Glyph.logo),state=if(tv) rememberWindowState(width=960.dp,height=580.dp) else rememberWindowState(width=430.dp,height=890.dp)) {
            App(audio,store,tv=tv,glass=::skiaGlass)
        }
    }
}
