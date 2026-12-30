import androidx.compose.ui.awt.ComposeWindow
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import com.sun.jna.ptr.IntByReference
import java.awt.Color
import java.awt.Frame
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.awt.geom.RoundRectangle2D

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

/** Zaokrągla okno bez przezroczystości: system wycina rogi z gotowego okna. Brzeg jest mniej gładki niż w [Rounded], ale działa zawsze. */
internal fun cut(window:ComposeWindow) {
    window.background=Color(0x0D0C13)
    fun trim() { runCatching {
        val round=windowRound.value.toDouble()*2
        window.shape=if(window.extendedState and Frame.MAXIMIZED_BOTH==Frame.MAXIMIZED_BOTH) null
            else RoundRectangle2D.Double(0.0,0.0,window.width.toDouble(),window.height.toDouble(),round,round)
    } }
    window.addComponentListener(object:ComponentAdapter() { override fun componentResized(e:ComponentEvent) = trim() })
    window.addWindowStateListener { trim() }
    trim()
}
