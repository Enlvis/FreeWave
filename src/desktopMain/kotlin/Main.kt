import androidx.compose.ui.window.*
import androidx.compose.ui.unit.dp
import javafx.application.Platform
import javafx.scene.media.*
import javafx.util.Duration
import javax.swing.JFileChooser
import javax.swing.filechooser.FileNameExtensionFilter

class DesktopAudio : Audio {
    @Volatile private var player:MediaPlayer? = null
    @Volatile override var ended = false
    @Volatile override var failed = false
    override val playing get() = player?.status == MediaPlayer.Status.PLAYING
    override val time get() = player?.currentTime?.toSeconds() ?: 0.0
    override val duration get() = player?.totalDuration?.toSeconds() ?: 0.0
    override fun pick(add:(List<Track>)->Unit) {
        val chooser = JFileChooser().apply {
            isMultiSelectionEnabled = true
            fileFilter = FileNameExtensionFilter("Audio", "mp3","wav","m4a","aif","aiff")
        }
        if(chooser.showOpenDialog(null)==JFileChooser.APPROVE_OPTION)
            add(chooser.selectedFiles.map { Track(it.nameWithoutExtension,it.toURI().toASCIIString()) })
    }
    override fun start(url:String) {
        ended=false
        Platform.runLater {
            player?.dispose()
            player=null
            failed=false
            try {
                val p = MediaPlayer(Media(url))
                player=p
                p.setOnEndOfMedia { if(player===p) ended=true }
                p.setOnError { if(player===p) failed=true }
                p.volume=gain.toDouble(); p.play()
            } catch (_:Exception) { failed=true }
        }
    }
    private var gain=1f
    override fun volume(level:Float) { gain=level; Platform.runLater { player?.volume=level.toDouble() } }
    override fun toggle() = Platform.runLater { if(playing) player?.pause() else player?.play() }
    override fun seek(seconds:Double) = Platform.runLater { ended=false; player?.seek(Duration.seconds(seconds)) }
}

fun main() {
    Platform.startup { Platform.setImplicitExit(false) }
    val audio = DesktopAudio()
    application {
        Window({ Platform.exit(); exitApplication() },title="FreeWave",state=rememberWindowState(width=430.dp,height=850.dp)) {
            App(audio)
        }
    }
}
