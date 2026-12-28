import androidx.compose.ui.awt.ComposeWindow
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import com.sun.jna.ptr.IntByReference
import java.awt.Color

private val system=System.getProperty("os.name").lowercase()
internal val windows=system.startsWith("windows")
internal val mac=system.startsWith("mac")

/** Belka okna w kolorze aplikacji. Bez tego Windows rysuje białą nad ciemnym ekranem. */
internal fun darken(window:ComposeWindow) {
    window.background=Color(0x0D0C13)
    if(mac) window.rootPane.putClientProperty("apple.awt.transparentTitleBar",true)
    if(windows) runCatching {
        val set=NativeLibrary.getInstance("dwmapi").getFunction("DwmSetWindowAttribute")
        // 20 włącza ciemną belkę, a 35 ustawia jej kolor (BGR) w Windows 11. Starsze systemy to pomijają.
        for((kind,value) in listOf(20 to 1,35 to 0x130C0D)) set.invokeInt(arrayOf(Pointer(window.windowHandle),kind,IntByReference(value),4))
    }
}
