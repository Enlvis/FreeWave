import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import java.io.File
import kotlin.test.Test

/**
 * Rysuje tła instalatorów tym samym kodem co aplikację.
 * Po zmianie wyglądu uruchom z INSTALLER=desktop/installer i dodaj nowe obrazy do repo.
 * Położenie przycisków musi się zgadzać z FreeWave.iss, a ikon z dmg.py.
 */
class InstallerArt {
    private val song=Track("Neon Coast","6","Vela","Sól")
    private val pile=listOf(song,Track("Afterglow","4","Vela","Zorza"),Track("Błękit","5","Ada Nurt","Kwiaty"),Track("Amber Sky","2","Mira Sol","Peron 4"))

    @Test fun draw() {
        val dir=File(System.getenv("INSTALLER") ?: return).apply { mkdirs() }
        fun save(name:String,width:Int,height:Int,content:@Composable ()->Unit) {
            val scene=ImageComposeScene(width*2,height*2,Density(2f)) { FreeWaveTheme(content) }
            try {
                var frame=scene.render(0)
                for(i in 1..30) { Thread.sleep(10); frame=scene.render(i*32_000_000L) }
                File(dir,"$name.png").writeBytes(frame.encodeToData()!!.bytes)
            } finally { scene.close() }
        }
        save("start",760,440) { Pane("FreeWave","Twoja muzyka i otwarte serwisy.\nBez reklam.") { Action("Zainstaluj"); Tick(true) } }
        save("start-off",760,440) { Pane("FreeWave","Twoja muzyka i otwarte serwisy.\nBez reklam.") { Action("Zainstaluj"); Tick(false) } }
        save("busy",760,440) { Pane("Instaluję","To potrwa kilka sekund.") { Track(0f) } }
        save("busy-full",760,440) { Pane("Instaluję","To potrwa kilka sekund.") { Track(1f) } }
        save("done",760,440) { Pane("Gotowe","FreeWave czeka w menu Start.") { Action("Otwórz FreeWave") } }
        save("dmg",660,420) { Disk() }
    }

    @Composable private fun Back() {
        Mood(Player(FakeAudio()),song,Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Tone.base.copy(.88f),Tone.base.copy(.35f)))))
    }

    @Composable private fun Pane(title:String,about:String,below:@Composable BoxScope.()->Unit) {
        val player=Player(FakeAudio())
        Box(Modifier.fillMaxSize().background(Tone.base).clipToBounds()) {
            Back()
            Icon(Glyph.logo,null,Modifier.offset(300.dp,(-70).dp).requiredSize(560.dp),tint=Color.White.copy(.09f))
            pile.asReversed().forEachIndexed { i,item ->
                val deep=pile.lastIndex-i
                Cover(player,item,Modifier.offset((424+42*deep).dp,(168-32*deep).dp).size(212.dp).graphicsLayer { rotationZ=1.8f*deep; shadowElevation=22.dp.toPx(); shape=RoundedCornerShape(24.dp); clip=true })
            }
            Icon(Glyph.logo,null,Modifier.offset(36.dp,40.dp).size(68.dp),tint=Tone.accent)
            Text(title,Modifier.offset(44.dp,118.dp),fontSize=46.sp,lineHeight=52.sp,letterSpacing=(-1.6).sp,fontWeight=FontWeight.Bold,color=Color.White)
            Text(about,Modifier.offset(45.dp,178.dp),fontSize=17.sp,lineHeight=24.sp,color=Color.White.copy(.78f))
            below()
            Text("Instalator FreeWave",Modifier.align(Alignment.TopCenter).padding(top=12.dp),fontSize=13.sp,color=Color.White.copy(.6f))
            for((x,close) in listOf(664 to false,712 to true)) Canvas(Modifier.offset(x.dp,0.dp).size(48.dp,40.dp)) {
                val r=5.dp.toPx()
                val pen=1.3.dp.toPx()
                val ink=Color.White.copy(.85f)
                if(close) { drawLine(ink,center.minus(Offset(r,r)),center.plus(Offset(r,r)),pen,StrokeCap.Round); drawLine(ink,center.plus(Offset(-r,r)),center.plus(Offset(r,-r)),pen,StrokeCap.Round) }
                else drawLine(ink,center.minus(Offset(r,0f)),center.plus(Offset(r,0f)),pen,StrokeCap.Round)
            }
        }
    }
    @Composable private fun Action(label:String) {
        Box(Modifier.offset(44.dp,250.dp).size(196.dp,50.dp).clip(CircleShape).background(Tone.accent),contentAlignment=Alignment.Center) {
            Text(label,fontSize=17.sp,fontWeight=FontWeight.SemiBold,color=Color.White)
        }
    }
    @Composable private fun Tick(on:Boolean) {
        Row(Modifier.offset(44.dp,322.dp).height(24.dp),verticalAlignment=Alignment.CenterVertically) {
            val shape=RoundedCornerShape(7.dp)
            Box(Modifier.size(22.dp).clip(shape).background(if(on) Tone.accent else Color.White.copy(.08f)).border(1.dp,if(on) Tone.accent else Color.White.copy(.4f),shape),contentAlignment=Alignment.Center) {
                if(on) Icon(Glyph.check,null,Modifier.size(16.dp),tint=Color.White)
            }
            Text("Dodaj skrót na pulpicie",Modifier.padding(start=10.dp),fontSize=15.sp,color=Color.White)
        }
    }
    @Composable private fun Track(part:Float) {
        Box(Modifier.offset(44.dp,262.dp).size(320.dp,8.dp).clip(CircleShape).background(Color.White.copy(.16f))) {
            Box(Modifier.fillMaxWidth(part).fillMaxHeight().background(Tone.accent))
        }
    }

    /** Tło okna DMG. Ikony aplikacji i folderu Programy rysuje na nim Finder. */
    @Composable private fun Disk() {
        Box(Modifier.fillMaxSize().background(Tone.base).clipToBounds()) {
            Mood(Player(FakeAudio()),song,Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Tone.base.copy(.35f)))
            Icon(Glyph.logo,null,Modifier.offset(150.dp,(-20).dp).requiredSize(480.dp),tint=Color.White.copy(.06f))
            Column(Modifier.align(Alignment.TopCenter).padding(top=42.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                Text("FreeWave",fontSize=34.sp,letterSpacing=(-1.1).sp,fontWeight=FontWeight.Bold,color=Color.White)
                Text("Przeciągnij ikonę do folderu Programy",Modifier.padding(top=8.dp),fontSize=16.sp,color=Color.White.copy(.8f))
            }
            // Jasne pola pod podpisami ikon, bo Finder pisze je na czarno albo biało zależnie od motywu.
            for(x in listOf(170,490)) Box(Modifier.offset((x-74).dp,300.dp).size(148.dp,30.dp).clip(CircleShape).background(Color.White.copy(.5f)))
            Canvas(Modifier.offset(286.dp,216.dp).size(88.dp,48.dp)) {
                val pen=Stroke(5.dp.toPx(),cap=StrokeCap.Round,join=StrokeJoin.Round)
                drawPath(Path().apply { moveTo(4.dp.toPx(),24.dp.toPx()); lineTo(80.dp.toPx(),24.dp.toPx()); moveTo(62.dp.toPx(),7.dp.toPx()); lineTo(80.dp.toPx(),24.dp.toPx()); lineTo(62.dp.toPx(),41.dp.toPx()) },Tone.accent,style=pen)
            }
        }
    }
}
