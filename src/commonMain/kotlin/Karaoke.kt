import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import kotlin.math.sin

/** Słowo i chwila, od której do której jest śpiewane, licząc w sekundach utworu. */
internal data class Sung(val text:String,val from:Double,val to:Double,val gap:Boolean=true)

private val inner=Regex("""<(\d+):(\d{2}(?:\.\d+)?)>""")
private fun MatchResult.seconds()=groupValues[1].toDouble()*60+groupValues[2].toDouble()
internal fun plainWords(line:String)=line.replace(inner," ").replace(Regex(" +")," ").trim()

/**
 * Rozkłada wers na słowa. Gdy tekst ma znaczniki słów, bierze czasy z nich.
 * Zwykle zna tylko początek wersu, więc szacuje tempo z liczby liter i czasu do następnego wersu.
 */
internal fun sung(line:String,from:Double,next:Double?):List<Sung> {
    val marks=inner.findAll(line).toList()
    if(marks.isNotEmpty()) {
        val parts=marks.mapIndexed { i,mark -> mark.seconds() to line.substring(mark.range.last+1,marks.getOrNull(i+1)?.range?.first ?: line.length).trim() }
        return parts.mapIndexedNotNull { i,(at,text) -> if(text.isEmpty()) null else Sung(text,at,(parts.getOrNull(i+1)?.first ?: next ?: (at+.6)).coerceIn(at+.05,at+4)) }
    }
    val words=line.split(' ').filter { it.isNotEmpty() }
    // Języki bez spacji, na przykład japoński, zapalają się znak po znaku.
    val signs=words.size==1 && line.length>5 && line.any { it.code in 0x3040..0x9FFF || it.code in 0xAC00..0xD7AF }
    val units=if(signs) line.map { it.toString() } else words
    val weight=units.sumOf { it.length+1.5 }
    val room=(next?.minus(from) ?: 6.0).coerceAtLeast(.4)
    val length=minOf(room*.94,weight*.115+.35)
    var at=from
    return units.map { word -> val step=length*(word.length+1.5)/weight; Sung(word,at,at+step,!signs).also { at+=step } }
}

/** Czas utworu odświeżany co klatkę, bo odtwarzacz podaje go tylko kilka razy na sekundę. */
@Composable
internal fun smoothTime(player:Player):State<Double> {
    val clock=remember { mutableDoubleStateOf(player.time) }
    LaunchedEffect(player.time,player.playing) {
        val base=player.time
        if(kotlin.math.abs(base-clock.doubleValue)>1) clock.doubleValue=base
        if(!player.playing) return@LaunchedEffect
        val start=withFrameNanos { it }
        while(true) withFrameNanos { now ->
            // Drobne cofnięcia zegara są pomijane, żeby światło nie drgało.
            clock.doubleValue=maxOf(clock.doubleValue,base+((now-start)/1e9).coerceAtMost(.6))
        }
    }
    return clock
}

private const val dim=.40f

/** Wers, w którym światło przechodzi przez litery. Śpiewane słowo unosi się, a na jego brzegu iskrzy. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SungLine(line:String,from:Double,next:Double?,active:Boolean,past:Boolean,style:TextStyle,player:Player,modifier:Modifier=Modifier) {
    val words=remember(line,from,next) { sung(line,from,next) }
    val time=if(active) smoothTime(player) else null
    val space=with(LocalDensity.current) { (style.fontSize*.25f).toDp() }
    FlowRow(modifier.semantics(mergeDescendants=true) { contentDescription=words.joinToString(" ") { it.text } }) {
        words.forEach { word ->
            val part={ if(time==null) (if(past) 1f else 0f) else ((time.value+.1-word.from)/(word.to-word.from)).toFloat().coerceIn(0f,1f) }
            Box(Modifier.clearAndSetSemantics { }.padding(end=if(word.gap) space else 0.dp).then(if(!active) Modifier else Modifier.drawBehind {
                val p=part()
                if(p<=0f || p>=1f) return@drawBehind
                val x=size.width*p
                repeat(5) { i ->
                    val life=((p*2.6f+i*.37f)%1f)
                    drawCircle(Color.White.copy(alpha=(1f-life)*.75f),(1.5f-life*.8f).dp.toPx(),Offset(x+sin(i*2.1f+p*6f)*9.dp.toPx(),size.height*.2f-life*13.dp.toPx()))
                }
            })) {
                Text(word.text,style=style,modifier=if(!active) Modifier else Modifier.graphicsLayer {
                    compositingStrategy=CompositingStrategy.Offscreen
                    val p=part()
                    translationY=(1f-p*(2f-p))*3.dp.toPx()
                }.drawWithContent {
                    drawContent()
                    val p=part()
                    if(p<1f) {
                        val soft=(14.dp.toPx()/size.width).coerceIn(.05f,.6f)
                        val edge=p*(1f+soft)
                        drawRect(if(p<=0f) SolidColor(Color.Black.copy(alpha=dim)) else Brush.horizontalGradient((edge-soft).coerceIn(0f,1f) to Color.Black,edge.coerceIn(0.001f,1f) to Color.Black.copy(alpha=if(edge>1f) dim+(edge-1f)/soft*(1f-dim) else dim)),blendMode=BlendMode.DstIn)
                    }
                })
            }
        }
    }
}
