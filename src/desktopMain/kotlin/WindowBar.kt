import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.*
import java.awt.GraphicsConfiguration
import java.awt.MouseInfo
import java.awt.Point
import java.awt.Rectangle
import java.awt.Toolkit

internal val barHeight=40.dp
/** Promień panelu bocznego (30) i jego odstęp od krawędzi (12), więc oba łuki biegną równolegle. */
internal val windowRound=42.dp

/** Przezroczyste okno z własnymi rogami. Na cały ekran rogi są proste. */
@Composable
internal fun Rounded(full:Boolean,modifier:Modifier=Modifier,content:@Composable BoxScope.()->Unit) {
    val shape=RoundedCornerShape(if(full) 0.dp else windowRound)
    // Cienka linia oddziela ciemne okno od ciemnego pulpitu.
    Box(modifier.fillMaxSize().clip(shape).background(Tone.base).drawWithContent {
        drawContent()
        if(!full) { val pen=1.dp.toPx(); drawRoundRect(Color.White.copy(.13f),Offset(pen/2,pen/2),Size(size.width-pen,size.height-pen),CornerRadius(windowRound.toPx()-pen/2),Stroke(pen)) }
    },content=content)
}

/** Pulpit bez paska zadań. */
internal fun room(screen:GraphicsConfiguration):Rectangle {
    val all=screen.bounds
    val taken=Toolkit.getDefaultToolkit().getScreenInsets(screen)
    return Rectangle(all.x+taken.left,all.y+taken.top,all.width-taken.left-taken.right,all.height-taken.top-taken.bottom)
}
private fun pointer()=MouseInfo.getPointerInfo()

/**
 * Własny pasek okna na Windows i Linuksie: przeciąganie, podwójne kliknięcie i trzy przyciski.
 * Okno bez ramki systemowej nie przykleja się samo do krawędzi, więc robi to [drop].
 */
@Composable
internal fun WindowScope.WindowBar(state:WindowState,close:()->Unit) {
    val frame=window as androidx.compose.ui.awt.ComposeWindow
    val full=state.placement==WindowPlacement.Maximized
    fun flip() {
        // Bez tego okno bez ramki zasłania pasek zadań.
        frame.maximizedBounds=room(frame.graphicsConfiguration)
        state.placement=if(state.placement==WindowPlacement.Maximized) WindowPlacement.Floating else WindowPlacement.Maximized
    }
    fun drop() {
        val mouse=pointer() ?: return
        val area=room(mouse.device.defaultConfiguration)
        when {
            mouse.location.y<=area.y+2 -> flip()
            mouse.location.x<=area.x+2 -> frame.setBounds(area.x,area.y,area.width/2,area.height)
            mouse.location.x>=area.x+area.width-3 -> frame.setBounds(area.x+area.width/2,area.y,area.width/2,area.height)
        }
    }
    Row(Modifier.fillMaxWidth().height(barHeight)) {
        Box(Modifier.weight(1f).fillMaxHeight().pointerInput(Unit) { detectTapGestures(onDoubleTap={ flip() }) }.pointerInput(Unit) {
            var grab=Point()
            detectDragGestures(onDragStart={
                val mouse=pointer()?.location ?: return@detectDragGestures
                if(state.placement==WindowPlacement.Maximized) {
                    // Zmniejszone okno zostaje pod kursorem w tym samym miejscu paska.
                    val part=(mouse.x-frame.x).toFloat()/frame.width
                    state.placement=WindowPlacement.Floating
                    grab=Point((state.size.width.value*part).toInt(),mouse.y-frame.y)
                } else grab=Point(mouse.x-frame.x,mouse.y-frame.y)
            },onDragEnd=::drop) { change,_ ->
                change.consume()
                pointer()?.location?.let { frame.setLocation(it.x-grab.x,it.y-grab.y) }
            }
        })
        Controls(full,{ state.isMinimized=true },::flip,close)
        // Zaokrąglony róg nie może uciąć przycisku zamykania.
        if(!full) Spacer(Modifier.width(14.dp))
    }
}

@Composable
internal fun Controls(full:Boolean,minimize:()->Unit,flip:()->Unit,close:()->Unit) = Row {
    Control(t("Minimalizuj"),0,minimize)
    Control(t(if(full) "Przywróć" else "Maksymalizuj"),if(full) 2 else 1,flip)
    Control(t("Zamknij"),3,close)
}

/** 0 minimalizuje, 1 maksymalizuje, 2 przywraca, 3 zamyka. */
@Composable
private fun Control(label:String,kind:Int,action:()->Unit) {
    val touch=remember { MutableInteractionSource() }
    val over by touch.collectIsHoveredAsState()
    val fill by animateColorAsState(if(!over) Color.Transparent else if(kind==3) Tone.accent else Color.White.copy(.14f))
    Canvas(Modifier.size(48.dp,barHeight).semantics { contentDescription=label }.clickable(touch,null,role=Role.Button,onClick=action).background(fill)) {
        val r=5.dp.toPx()
        val pen=1.3.dp.toPx()
        val c=center
        val ink=Color.White.copy(if(over) 1f else .8f)
        when(kind) {
            0 -> drawLine(ink,Offset(c.x-r,c.y),Offset(c.x+r,c.y),pen,StrokeCap.Round)
            1 -> drawRoundRect(ink,Offset(c.x-r,c.y-r),Size(r*2,r*2),CornerRadius(2.dp.toPx()),Stroke(pen))
            2 -> {
                val d=2.4.dp.toPx()
                drawRoundRect(ink,Offset(c.x-r,c.y-r+d),Size(r*2-d,r*2-d),CornerRadius(2.dp.toPx()),Stroke(pen))
                drawPath(Path().apply { moveTo(c.x-r+d,c.y-r); lineTo(c.x+r,c.y-r); lineTo(c.x+r,c.y+r-d) },ink,style=Stroke(pen,cap=StrokeCap.Round,join=StrokeJoin.Round))
            }
            else -> { drawLine(ink,Offset(c.x-r,c.y-r),Offset(c.x+r,c.y+r),pen,StrokeCap.Round); drawLine(ink,Offset(c.x-r,c.y+r),Offset(c.x+r,c.y-r),pen,StrokeCap.Round) }
        }
    }
}
