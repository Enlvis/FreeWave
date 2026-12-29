import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlinx.coroutines.launch

/** Łączy okno na komputerze z aplikacją: skróty klawiszowe i pliki upuszczone na okno. */
class Desk {
    var key:(KeyEvent)->Boolean={ false }
        internal set
    var drop:(List<Track>)->Unit={}
        internal set
}

/** Spacja i strzałki sterują muzyką tylko wtedy, gdy nikt nie pisze w polu tekstowym. */
internal fun shortcut(player:Player,nav:Nav,press:KeyEvent):Boolean {
    if(press.type!=KeyEventType.KeyDown) return false
    val command=press.isCtrlPressed || press.isMetaPressed
    val free=!nav.writing.value && player.current!=null
    when {
        press.key==Key.Escape && nav.canGoBack -> nav.back()
        command && press.key==Key.F -> { nav.player=false; nav.search() }
        press.key==Key.MediaPlayPause || press.key==Key.Spacebar && free && !command -> player.toggle()
        press.key==Key.MediaNext || command && press.key==Key.DirectionRight && free -> player.next()
        press.key==Key.MediaPrevious || command && press.key==Key.DirectionLeft && free -> player.previous()
        else -> return false
    }
    return true
}

/** Pokazuje znajomym, czego słuchasz. Na razie robi to Discord na komputerze. */
/** Co widać w Discordzie. [people] to liczba osób w pokoju, a zero znaczy, że słuchasz bez innych. */
class Status(val song:Track?,val playing:Boolean,val time:Double,val total:Double,val people:Int=0)
interface Presence {
    /** Brak utworu czyści status. */
    fun show(status:Status?)
    fun close() {}
}
internal val LocalPresence=staticCompositionLocalOf<Presence?> { null }

/** Wysyła zmianę utworu, pauzę i przewinięcie, a zwykły upływ czasu liczy już sam Discord. Bez muzyki też widać, że aplikacja jest włączona. */
@Composable
internal fun Share(player:Player,nav:Nav,presence:Presence) {
    val song=player.current?.takeIf { player.active }
    val people=nav.room?.people?.size ?: 0
    // Początek utworu na osi czasu. Zmienia się tylko przy przewijaniu, a zaokrąglenie gubi drgania zegara.
    var origin by remember { mutableStateOf(0L) }
    val clock=remember { kotlin.time.TimeSource.Monotonic.markNow() }
    val now=clock.elapsedNow().inWholeMilliseconds-(player.time*1000).toLong()
    if(player.playing && abs(now-origin)>2500) SideEffect { origin=now }
    LaunchedEffect(player.sharing,song?.url,player.playing,player.total>0,origin,people,english) { presence.show(if(player.sharing) Status(song,player.playing,player.time,player.total,people) else null) }
}

internal val LocalWriting=staticCompositionLocalOf { mutableStateOf(false) }

/** Oznacza pole tekstowe, żeby skróty nie zabierały mu klawiszy. */
@Composable
internal fun Modifier.writing():Modifier {
    val state=LocalWriting.current
    DisposableEffect(state) { onDispose { state.value=false } }
    return onFocusChanged { state.value=it.isFocused }
}

/** Przesuwanie rzędu myszą. Palec obsługuje sam rząd. */
@Composable
internal fun Modifier.grab(state:ScrollableState,begin:()->Unit={},end:suspend (Float)->Unit={}):Modifier {
    val scope=rememberCoroutineScope()
    return pointerInput(state) {
        awaitEachGesture {
            val down=awaitFirstDown(requireUnconsumed=false)
            if(down.type!=PointerType.Mouse) return@awaitEachGesture
            var total=0f
            var going=false
            while(true) {
                val change=awaitPointerEvent().changes.firstOrNull { it.id==down.id } ?: break
                if(!change.pressed) { if(going) change.consume(); break }
                val step=change.positionChange().x
                total+=step
                if(!going && abs(total)>6.dp.toPx()) { going=true; begin() }
                if(going) { state.dispatchRawDelta(-step); change.consume() }
            }
            if(going) scope.launch { end(total) }
        }
    }
}

/** Prawy przycisk myszy. */
internal fun Modifier.second(key:Any?,action:()->Unit):Modifier=pointerInput(key) {
    awaitPointerEventScope {
        while(true) {
            val event=awaitPointerEvent()
            if(event.type==PointerEventType.Press && event.buttons.isSecondaryPressed) { event.changes.forEach { it.consume() }; action() }
        }
    }
}
