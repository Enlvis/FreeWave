import androidx.compose.animation.core.*
import androidx.compose.foundation.gestures.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** Tyle milisekund stoi jedna plansza baneru. */
private const val pause=5000L

/**
 * Położenie karuzeli, która nie ma końca: po ostatniej planszy jest znowu pierwsza.
 * Plansze stoją w tym samym miejscu i przenikają się, więc [at] mówi tylko, która jest widoczna i jak daleko do następnej.
 */
@Stable
internal class Reel {
    var at by mutableFloatStateOf(0f)
    var goal by mutableIntStateOf(0); private set
    var held by mutableStateOf(false); private set
    private var alone=false
    private var base=0

    fun current(count:Int)=if(count==0) 0 else at.roundToInt().mod(count)
    /** Odległość planszy od widocznej, krótszą drogą: ujemna z lewej, dodatnia z prawej. */
    fun away(page:Int,count:Int):Float { val d=(page-at).mod(count.toFloat()); return if(d>=count/2f && d>=1f) d-count else d }
    /** Widoczność tła. Zanika tylko wierzchnie z pary, dzięki czemu obraz nie ciemnieje w połowie przejścia. */
    fun cover(page:Int,count:Int):Float {
        val d=away(page,count)
        if(abs(d)>=1f) return 0f
        val other=(if(d<=0f) page+1 else page-1).mod(count)
        return if(page>other) 1f-abs(d) else 1f
    }

    fun show(page:Int,count:Int) { alone=false; goal=(goal+away(page,count)).roundToInt() }
    fun take() { held=true; base=at.roundToInt() }
    fun pull(part:Float) { at=(at-part).coerceIn(base-1f,base+1f) }
    /** [speed] to szybkość palca w szerokościach baneru na sekundę. */
    fun drop(speed:Float) {
        val moved=at-base
        goal=base+if(moved>.12f || moved>.02f && speed<-.8f) 1 else if(moved<-.12f || moved<-.02f && speed>.8f) -1 else 0
        alone=false; held=false
    }
    /** Dojeżdża do wybranej planszy, a potem czeka i rusza dalej. */
    suspend fun run(moving:Boolean) {
        if(at!=goal.toFloat()) animate(at,goal.toFloat(),animationSpec=if(alone) tween(950,easing=FastOutSlowInEasing) else spring(1f,170f)) { value,_ -> at=value }
        if(!moving) return
        delay(pause)
        alone=true; goal++
    }
}

/** Przeciąganie palcem i myszą oraz samoczynne przewijanie. [still] zatrzymuje je, gdy baneru nie widać. */
@Composable
internal fun Modifier.reel(reel:Reel,count:Int,still:Boolean):Modifier {
    LaunchedEffect(reel,reel.goal,reel.held,count,still) { if(!reel.held) reel.run(count>1 && !still) }
    if(count<2) return this
    var wide by remember { mutableIntStateOf(1) }
    return onSizeChanged { wide=it.width.coerceAtLeast(1) }.draggable(rememberDraggableState { reel.pull(it/wide) },Orientation.Horizontal,
        onDragStarted={ reel.take() },onDragStopped={ reel.drop(it/wide) })
}
