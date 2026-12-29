import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*

/** Sekundy do ciszy. Przy końcu utworu liczy się to, co z niego zostało. */
private fun sleepTime(player:Player)=if(player.sleepFor==0) (player.total-player.time).coerceAtLeast(0.0) else player.sleepLeft.toDouble()
/** Krótki opis dla Ustawień i pilota. */
internal fun sleepName(player:Player)=when(player.sleepFor) { null -> t("Wyłączony"); 0 -> t("Koniec utworu"); else -> clock(player.sleepLeft.toDouble()) }

@Composable
internal fun BoxScope.SleepPage(player:Player,nav:Nav,rail:Dp)=GlassPage(player,nav,nav.dozing,rail,{ nav.dozing=false }) {
    val chosen=player.sleepFor
    Head(t("Wyłącznik czasowy"),when {
        chosen==null -> t("Wybierz, kiedy muzyka ma się zatrzymać.")
        chosen==0 -> t("Muzyka zatrzyma się po tym utworze.")
        player.finishing -> t("Po tym czasie utwór dogra do końca i zapadnie cisza.")
        else -> t("Po tym czasie zapadnie cisza.")
    })
    Box(Modifier.arrive(2).fillMaxWidth().padding(vertical=10.dp).height(200.dp),contentAlignment=Alignment.Center) {
        AnimatedContent(chosen!=null,transitionSpec={ (scaleIn(spring(.62f,260f),.6f)+fadeIn(tween(240))) togetherWith (scaleOut(tween(180),.8f)+fadeOut(tween(160))) }) { on ->
            if(!on) Waves(Glyph.moon) else Ring(player)
        }
    }
    listOf(listOf(15,30,45),listOf(60,90,0)).forEachIndexed { i,row ->
        Row(Modifier.arrive(3+i).fillMaxWidth().padding(bottom=10.dp),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            row.forEach { minutes -> Choice(if(minutes==0) t("Po utworze") else "$minutes min",chosen==minutes,Modifier.weight(1f)) { if(chosen==minutes) player.wake() else player.sleep(minutes) } }
        }
    }
    Spacer(Modifier.height(6.dp))
    Option(t("Ściszaj powoli"),t("Przez ostatnie pół minuty"),player.fading,5) { player.fade(!player.fading) }
    Spacer(Modifier.height(12.dp))
    Option(t("Dokończ utwór"),t("Czas nie urwie piosenki w połowie"),player.finishing,6) { player.finish(!player.finishing) }
    AnimatedVisibility(chosen!=null) {
        Box(Modifier.padding(top=12.dp).fillMaxWidth().press { player.wake() }.glass(card,8.dp,Tone.clear).heightIn(min=56.dp),contentAlignment=Alignment.Center) {
            Text(t("Wyłącz"),fontSize=17.sp,color=Tone.accentSoft,fontWeight=FontWeight.SemiBold)
        }
    }
    if(nav.room!=null) Text(t("Gdy czas minie, wyjdziesz z pokoju, a inni posłuchają dalej."),Modifier.fillMaxWidth().padding(top=16.dp,start=8.dp,end=8.dp),color=Color.White.copy(.55f),fontSize=13.sp,lineHeight=18.sp,textAlign=TextAlign.Center)
}

/** Pierścień, który ubywa razem z czasem. */
@Composable
private fun Ring(player:Player) {
    val left=sleepTime(player)
    val whole=(player.sleepFor ?: 0).let { if(it==0) player.total else it*60.0 }
    val part by animateFloatAsState(if(whole>0) (left/whole).toFloat().coerceIn(0f,1f) else 0f,tween(400))
    Box(Modifier.size(186.dp).drawBehind {
        val line=7.dp.toPx()
        val edge=Offset(line/2,line/2)
        val round=Size(size.width-line,size.height-line)
        drawArc(Color.White.copy(.16f),0f,360f,false,edge,round,style=Stroke(line))
        drawArc(Tone.accent,-90f,360f*part,false,edge,round,style=Stroke(line,cap=StrokeCap.Round))
    },contentAlignment=Alignment.Center) {
        Column(horizontalAlignment=Alignment.CenterHorizontally) {
            Icon(Glyph.moon,null,Modifier.size(26.dp),tint=Color.White.copy(.8f))
            Text(clock(left),Modifier.padding(top=6.dp),fontSize=36.sp,lineHeight=42.sp,fontWeight=FontWeight.Bold,letterSpacing=(-1).sp)
        }
    }
}

/** Napis w odtwarzaczu, gdy wyłącznik odlicza. Dotknięty otwiera jego stronę. */
@Composable
internal fun SleepChip(player:Player,nav:Nav) {
    if(player.sleepFor==null) return
    Row(Modifier.padding(top=5.dp).press(label=t("Wyłącznik czasowy")) { nav.dozing=true }.clip(CircleShape).background(Color.White.copy(.16f)).padding(horizontal=13.dp,vertical=5.dp),verticalAlignment=Alignment.CenterVertically) {
        Icon(Glyph.moon,null,Modifier.size(15.dp),tint=Color.White)
        Text(sleepName(player),Modifier.padding(start=7.dp),fontSize=13.sp,lineHeight=17.sp,fontWeight=FontWeight.SemiBold,color=Color.White,maxLines=1)
    }
}
