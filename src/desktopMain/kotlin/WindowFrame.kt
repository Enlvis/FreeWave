import androidx.compose.ui.awt.ComposeWindow
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import com.sun.jna.ptr.IntByReference
import java.awt.Color

private val system=System.getProperty("os.name").lowercase()
internal val windows=system.startsWith("windows")
internal val mac=system.startsWith("mac")

/** Wtapia okno w aplikację: na Macu chowa belkę, a w Windows wyłącza systemową obwódkę, bo rogi rysuje [Rounded]. */
internal fun dress(window:ComposeWindow) {
    if(mac) window.background=Color(0x0D0C13)
    if(mac) for(name in listOf("apple.awt.fullWindowContent","apple.awt.transparentTitleBar")) window.rootPane.putClientProperty(name,true)
    if(mac) window.rootPane.putClientProperty("apple.awt.windowTitleVisible",false)
    if(windows) runCatching {
        val set=NativeLibrary.getInstance("dwmapi").getFunction("DwmSetWindowAttribute")
        // 20 to ciemna ramka, 33 zaokrąglenie (1 wyłącza), a 34 obwódka (-2 ją chowa). Starsze systemy to pomijają.
        for((kind,value) in listOf(20 to 1,33 to 1,34 to -2)) set.invokeInt(arrayOf(Pointer(window.windowHandle),kind,IntByReference(value),4))
    }
}
