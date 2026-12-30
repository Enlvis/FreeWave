import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToInt

/** Środki pasm korektora w hercach. Te same ma JavaFX na komputerze i Equalizer.swift na iPhonie. */
val tones=listOf(32,64,125,250,500,1000,2000,4000,8000,16000)
/** Największe podbicie i ściszenie w decybelach. */
internal const val ToneRange=12f
internal val flat=List(tones.size) { 0f }
internal class Tune(val label:String,vararg levels:Int) { val gains=levels.map { it.toFloat() } }
internal val presets=listOf(
    Tune("Płasko",0,0,0,0,0,0,0,0,0,0),
    Tune("Więcej basu",6,5,4,2,0,0,0,0,0,0),
    Tune("Mniej basu",-7,-6,-4,-2,0,0,0,0,0,0),
    Tune("Głos",-4,-3,-1,1,3,4,3,2,0,-1),
    Tune("Jasno",0,0,0,0,0,1,2,3,4,5),
    Tune("Miękko",1,1,1,0,0,-1,-2,-3,-4,-5),
    Tune("Rock",4,3,2,0,-1,-1,1,2,3,4),
    Tune("Elektronika",5,4,2,0,-1,1,0,2,3,4),
    Tune("Akustycznie",3,3,2,1,1,1,2,2,2,1))
internal fun tuneName(player:Player)=if(!player.tuned) t("Wyłączony") else presets.firstOrNull { it.gains==player.gains }?.let { t(it.label) } ?: t("Własny")

/** Poziom dla dowolnej częstotliwości. Korektor Androida ma własne pasma, więc dostaje wartości odczytane z krzywej. */
fun gainAt(gains:List<Float>,hertz:Double):Float {
    val next=tones.indexOfFirst { it>=hertz }
    if(next<0) return gains.last()
    if(next==0) return gains.first()
    val part=(ln(hertz/tones[next-1])/ln(tones[next].toDouble()/tones[next-1])).toFloat()
    return gains[next-1]+(gains[next]-gains[next-1])*part
}
private fun toneName(hertz:Int)=if(hertz<1000) "$hertz" else "${hertz/1000}k"
private fun levelName(gain:Float)=gain.roundToInt().let { if(it>0) "+$it" else "$it" }

@Composable
internal fun BoxScope.TunePage(player:Player,nav:Nav,rail:Dp)=GlassPage(player,nav,nav.tuning,rail,{ nav.tuning=false }) {
    Head(t("Korektor"),t("Przesuń suwaki albo wybierz gotowe ustawienie."))
    Spacer(Modifier.height(20.dp))
    Option(t("Włączony"),"",player.tuned,2) { player.tune(!player.tuned) }
    Spacer(Modifier.height(12.dp))
    val shade by animateFloatAsState(if(player.tuned) 1f else .5f)
    Row(Modifier.arrive(3).fillMaxWidth().glass(card,8.dp,Tone.clear).padding(horizontal=10.dp,vertical=16.dp).graphicsLayer { alpha=shade }) {
        tones.forEachIndexed { i,tone ->
            Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally) {
                Text(levelName(player.gains[i]),fontSize=12.sp,lineHeight=16.sp,fontWeight=FontWeight.SemiBold,maxLines=1)
                Slope(player.gains[i],"${toneName(tone)} Hz",Modifier.fillMaxWidth().height(190.dp).padding(vertical=8.dp),
                    { level,keep -> player.tune(player.gains.mapIndexed { at,old -> if(at==i) level else old },keep) })
                Text(toneName(tone),fontSize=12.sp,lineHeight=16.sp,color=Color.White.copy(.66f),maxLines=1)
            }
        }
    }
    Spacer(Modifier.height(16.dp))
    presets.chunked(3).forEachIndexed { i,row ->
        Row(Modifier.arrive(4+i).fillMaxWidth().padding(bottom=10.dp),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            row.forEach { preset -> Choice(t(preset.label),player.tuned && player.gains==preset.gains,Modifier.weight(1f)) { player.tune(preset.gains) } }
        }
    }
    Text(t("Podbite tony potrzebują zapasu, więc całość gra trochę ciszej. Korektor nie działa na filmach z YouTube, na telewizorze przez Chromecast, a na iPhonie także na muzyce z SoundCloud."),Modifier.fillMaxWidth().padding(top=8.dp,start=8.dp,end=8.dp),color=Color.White.copy(.55f),fontSize=13.sp,lineHeight=18.sp,textAlign=TextAlign.Center)
}

/** Pionowy suwak, który wypełnia się od środka. Drugi argument [change] mówi, że palec już puścił. */
@Composable
private fun Slope(value:Float,label:String,modifier:Modifier,change:(Float,Boolean)->Unit) {
    val move by rememberUpdatedState(change)
    val now by rememberUpdatedState(value)
    Canvas(modifier.semantics {
        contentDescription=label
        stateDescription="${levelName(value)} dB"
        progressBarRangeInfo=ProgressBarRangeInfo(value,-ToneRange..ToneRange,23)
        setProgress { move(it.roundToInt().toFloat(),true); true }
    }.pointerInput(Unit) {
        fun level(y:Float)=((.5f-y/size.height)*2*ToneRange).coerceIn(-ToneRange,ToneRange).roundToInt().toFloat()
        detectTapGestures { move(level(it.y),true) }
    }.pointerInput(Unit) {
        var at=0f
        var last=0f
        detectVerticalDragGestures(onDragStart={ at=now; last=now },onDragEnd={ move(last,true) },onDragCancel={ move(last,true) }) { touch,by ->
            touch.consume()
            at=(at-by/size.height*2*ToneRange).coerceIn(-ToneRange,ToneRange)
            // Przy zerze suwak lekko się zatrzymuje.
            val level=if(abs(at)<.8f) 0f else at.roundToInt().toFloat()
            if(level!=last) { last=level; move(level,false) }
        }
    }) {
        val wide=8.dp.toPx()
        val knob=9.dp.toPx()
        val left=(size.width-wide)/2
        val run=size.height-2*knob
        val y=knob+run*(.5f-value/ToneRange/2)
        val middle=size.height/2
        drawRoundRect(Color.White.copy(.22f),Offset(left,0f),Size(wide,size.height),CornerRadius(wide/2))
        drawRect(Tone.accent,Offset(left,minOf(y,middle)),Size(wide,abs(y-middle)))
        drawCircle(Color.White,knob,Offset(size.width/2,y))
    }
}

/** Szklany wiersz z przełącznikiem. */
@Composable
internal fun Option(title:String,under:String,on:Boolean,turn:Int,action:()->Unit) {
    Row(Modifier.arrive(turn).fillMaxWidth().press(action=action).glass(card,8.dp,Tone.clear).padding(horizontal=20.dp,vertical=12.dp).heightIn(min=34.dp),verticalAlignment=Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end=14.dp)) {
            Text(title,fontSize=17.sp,lineHeight=22.sp,fontWeight=FontWeight.SemiBold)
            if(under.isNotEmpty()) Text(under,fontSize=14.sp,lineHeight=19.sp,color=Color.White.copy(.68f))
        }
        Toggle(on)
    }
}
/** Szklany kafelek z krótkim napisem. Wybrany wypełnia się kolorem. */
@Composable
internal fun Choice(label:String,on:Boolean,modifier:Modifier,action:()->Unit) {
    val fill by animateColorAsState(if(on) Tone.accent else Color.Transparent)
    Box(modifier.height(50.dp).semantics { selected=on }.press(action=action).glass(CircleShape,6.dp,Tone.clear).background(fill).padding(horizontal=6.dp),contentAlignment=Alignment.Center) {
        Text(label,fontSize=15.sp,fontWeight=FontWeight.SemiBold,color=Color.White,maxLines=1,softWrap=false)
    }
}
