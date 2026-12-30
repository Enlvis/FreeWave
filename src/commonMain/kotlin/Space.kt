import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay

internal val depths=listOf("Lekko","Średnio","Mocno")
internal fun spaceName(player:Player)=if(!player.spacious) t("Wyłączony") else brief(player.stage)
/** Sama liczba głośników, bo cała nazwa nie mieści się w wąskim wierszu. */
private fun brief(stage:Rig)=if(stage==Rig.Headphones) t(stage.label) else stage.label.substringAfter(' ')

/** Podpowiedź, gdy wybrany zestaw jest większy niż to, co system ma teraz podłączone. */
@Composable
internal fun spaceNote(player:Player):String? {
    var real by remember { mutableStateOf(0) }
    val wanted=if(player.spacious) player.stage.speakers else 0
    // Głośniki można podłączyć przy otwartej stronie.
    LaunchedEffect(wanted) { while(wanted>0) { player.audio.speakers { real=it }; delay(3000) } }
    return if(real in 1 until wanted) t("To wyjście ma teraz mniej głośników i muzyka zagra na tych, które są. Zestaw 5.1 lub 7.1 włączysz w ustawieniach dźwięku systemu.") else null
}

@Composable
internal fun BoxScope.SpacePage(player:Player,nav:Nav,rail:Dp)=GlassPage(player,nav,nav.spacing,rail,{ nav.spacing=false }) {
    val stages=player.audio.stages
    Head(t("Dźwięk przestrzenny"),if(player.spacious && player.stage!=Rig.Headphones) t("Muzyka gra ze wszystkich głośników w pokoju.") else t("Muzyka otacza Cię także w zwykłych słuchawkach."))
    Seats(if(player.stage in stages) player.stage else Rig.Headphones,player.spacious,player.spacious && player.playing,Modifier.arrive(2).fillMaxWidth().padding(vertical=14.dp).height(230.dp))
    Option(t("Włączony"),"",player.spacious,3) { player.space(!player.spacious) }
    Spacer(Modifier.height(16.dp))
    if(stages.size>1) Row(Modifier.arrive(4).fillMaxWidth().padding(bottom=10.dp),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
        stages.forEach { stage -> Choice(brief(stage),player.spacious && player.stage==stage,Modifier.weight(1f)) { player.space(stage) } }
    }
    Row(Modifier.arrive(5).fillMaxWidth().padding(bottom=10.dp),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
        depths.forEachIndexed { i,name -> Choice(t(name),player.spacious && player.depth==i,Modifier.weight(1f)) { player.space(i) } }
    }
    val note=spaceNote(player)
    AnimatedVisibility(note!=null) { Under(note.orEmpty(),Color.White.copy(.86f)) }
    Under(t("Nagrania 5.1 i 7.1 grają tak, jak je zmiksowano, a zwykłe stereo FreeWave sam rozkłada na przód, środek i tył."),Color.White.copy(.55f))
    Under(if(stages.size>1) t("Nie działa na filmach z YouTube ani na telewizorze przez Chromecast.") else t("Nie działa na filmach z YouTube. Muzyka z SoundCloud brzmi przestrzennie tylko w słuchawkach, które obsługują dźwięk przestrzenny Apple."),Color.White.copy(.55f))
}
@Composable
private fun Under(text:String,color:Color)=Text(text,Modifier.fillMaxWidth().padding(top=8.dp,start=8.dp,end=8.dp),color=color,fontSize=13.sp,lineHeight=18.sp,textAlign=TextAlign.Center)

/** Kąt od przodu i czy głośnik istnieje w danym zestawie. */
private fun seats(stage:Rig)=if(stage==Rig.Seven) listOf(-30f,0f,30f,-90f,90f,-145f,145f) else listOf(-30f,0f,30f,-110f,110f)

/** Pokój widziany z góry: słuchacz w środku, a wokół niego głośniki, które wysyłają fale. */
@Composable
private fun Seats(stage:Rig,on:Boolean,moving:Boolean,modifier:Modifier) {
    val lit by animateFloatAsState(if(on) 1f else 0f,tween(420))
    val deep by animateFloatAsState(if(stage==Rig.Headphones) 0f else 1f,spring(.8f,220f))
    val beat=rememberInfiniteTransition()
    val at by beat.animateFloat(0f,1f,infiniteRepeatable(tween(2600,easing=LinearEasing)))
    val wave by animateFloatAsState(if(moving) 1f else 0f,tween(600))
    Box(modifier.semantics { contentDescription=t("Rozstawienie głośników") },contentAlignment=Alignment.Center) {
        Canvas(Modifier.size(230.dp)) {
            val far=size.minDimension/2-18.dp.toPx()
            for(i in 1..3) drawCircle(Color.White.copy(.10f),far*i/3f,style=Stroke(1.dp.toPx()))
            seats(stage).forEach { angle ->
                val turn=(angle-90)*PI.toFloat()/180
                val spot=center+Offset(cos(turn),sin(turn))*far
                // Fala biegnie od głośnika do słuchacza i po drodze gaśnie.
                if(wave>0f) for(i in 0..1) {
                    val p=(at+i/2f)%1f
                    drawArc(Tone.accentSoft.copy(.55f*(1f-p)*wave),angle+90-32,64f,false,spot-Offset(1f,1f)*(far*.62f*p),Size(2f,2f)*(far*.62f*p),style=Stroke(2.dp.toPx(),cap=StrokeCap.Round))
                }
                drawCircle(Tone.accent.copy(.28f*lit),17.dp.toPx(),spot)
                drawCircle(lerp(Color.White.copy(.42f),Tone.accent,lit),9.dp.toPx(),spot)
                drawCircle(Color.White.copy(.35f+.65f*lit),3.5.dp.toPx(),spot)
            }
            // Bas jest tylko w prawdziwym zestawie i nie ma kierunku, więc stoi z boku.
            if(deep>.01f) {
                val side=15.dp.toPx()*deep
                drawRoundRect(lerp(Color.White.copy(.42f),Tone.accent,lit).copy(alpha=deep),center+Offset(far*.866f,-far*.5f)-Offset(side,side)/2f,Size(side,side),CornerRadius(4.dp.toPx()))
            }
            // Głowa z nosem i słuchawkami albo samymi uszami.
            val head=19.dp.toPx()
            drawCircle(Color.White,5.dp.toPx(),center-Offset(0f,head))
            drawCircle(Color.White,head,center)
            val ear=Size(8.dp.toPx(),18.dp.toPx())
            for(way in listOf(-1f,1f)) drawRoundRect(lerp(Tone.accent,Color.White,deep),center+Offset(way*(head+2.dp.toPx())-ear.width/2,-ear.height/2),ear,CornerRadius(4.dp.toPx()))
        }
    }
}
