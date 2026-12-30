import kotlin.math.*
import kotlin.test.*

/** Mierzy, co wychodzi z dźwięku przestrzennego: głośność, strony, opóźnienie i zapas przed trzaskami. */
class SurroundTest {
    private val rate=48000
    /** Puszcza sekundę dźwięku kawałkami, jak odtwarzacz, i oddaje kanały z drugiej połowy. */
    private fun play(input:Int,stage:Rig,output:Int,depth:Int=1,sound:(Int,Int)->Double):List<FloatArray> {
        val surround=Surround(rate,input,stage,output).also { it.depth=depth }
        val out=List(output) { FloatArray(rate/2) }
        val piece=441
        var at=0
        while(at<rate) {
            val n=minOf(piece,rate-at)
            val from=FloatArray(piece*input) { i -> sound(at+i/input,i%input).toFloat() }
            val to=FloatArray(piece*output)
            surround.run(from,to,n)
            for(i in 0 until n) if(at+i>=rate/2) for(c in 0 until output) out[c][at+i-rate/2]=to[i*output+c]
            at+=n
        }
        return out
    }
    private fun FloatArray.level()=sqrt(sumOf { it.toDouble()*it }/size)
    private fun decibels(a:Double,b:Double)=20*log10((a+1e-12)/(b+1e-12))
    private fun tone(hertz:Double,at:Int,level:Double=.2)=level*sin(2*PI*hertz*at/rate)
    /** Szum bez powtórzeń, osobny dla każdego kanału. */
    private fun noise(at:Int,seed:Int):Double { var x=at*374761393+seed*668265263; x=(x xor (x ushr 13))*1274126177; return ((x xor (x ushr 16)) and 0xFFFF)/65535.0*.4-.2 }

    @Test fun widthOfTheOutput() {
        assertEquals(6,wide(null,6)); assertEquals(2,wide(Space(Rig.Headphones,1),6)); assertEquals(6,wide(Space(Rig.Five,1),2))
        assertEquals(8,wide(Space(Rig.Five,1),8)); assertEquals(8,wide(Space(Rig.Seven,0),6)); assertEquals(2,wide(Space(Rig.Headphones,1),1))
    }
    @Test fun matchedFilesStayUntouched() {
        for((channels,stage) in listOf(2 to Rig.Five,6 to Rig.Five,8 to Rig.Seven)) {
            val out=play(channels,stage,channels) { at,c -> noise(at,c) }
            out.forEachIndexed { c,data -> for(i in data.indices) assertEquals(noise(rate/2+i,c).toFloat(),data[i]) }
        }
    }
    @Test fun voiceStaysInTheMiddleAndKeepsItsLevel() {
        for(depth in 0..2) for(hertz in listOf(100.0,440.0,1000.0,3000.0,8000.0)) {
            val (l,r)=play(2,Rig.Headphones,2,depth) { at,_ -> tone(hertz,at) }
            assertEquals(0.0,decibels(l.level(),r.level()),1.0,"$hertz Hz")
            assertEquals(0.0,decibels(l.level(),.2/sqrt(2.0)),4.0,"$hertz Hz, siła $depth")
        }
        // Na głośnikach wspólny dźwięk idzie na środek, a tył milczy.
        val out=play(2,Rig.Five,6) { at,_ -> tone(1000.0,at) }
        assertTrue(out[2].level()>out[0].level()); assertTrue(decibels(out[4].level(),out[2].level()) < -40)
    }
    @Test fun sidesReachTheRightEar() {
        // Dźwięk po lewej: lewe ucho słyszy go głośniej, szczególnie wysokie tony, a prawe trochę później.
        for(speaker in listOf(0,4)) {
            val (l,r)=play(6,Rig.Headphones,2,0) { at,c -> if(c==speaker) noise(at,1) else 0.0 }
            assertTrue(decibels(l.level(),r.level())>5,"głośnik $speaker: ${decibels(l.level(),r.level())} dB")
            val shift=(0..60).maxBy { d -> var sum=0.0; for(i in 0 until l.size-60) sum+=l[i]*r[i+d]; sum }
            assertTrue(shift in 8..45,"głośnik $speaker: $shift próbek")
        }
        val right=play(6,Rig.Headphones,2) { at,c -> if(c==5) noise(at,1) else 0.0 }
        assertTrue(right[1].level()>right[0].level())
    }
    @Test fun everySpeakerOfASurroundFileIsHeard() {
        for(channels in listOf(3,4,5,6,7,8)) for(speaker in 0 until channels) for((stage,output) in listOf(Rig.Headphones to 2,Rig.Five to 2,Rig.Five to maxOf(6,channels),Rig.Seven to 8)) {
            // Bas na stereo z głośników pomijamy, tak jak robią to amplitunery.
            if(output==2 && stage!=Rig.Headphones && channels>=6 && speaker==3) continue
            val out=play(channels,stage,output) { at,c -> if(c==speaker) tone(60.0,at) else 0.0 }
            assertTrue(out.maxOf { it.level() }>.03,"$channels kanałów, głośnik $speaker, ${stage.name} na $output")
        }
    }
    @Test fun stereoFillsTheRoom() {
        for((stage,output) in listOf(Rig.Five to 6,Rig.Seven to 8)) {
            val out=play(2,stage,output) { at,c -> noise(at,c)+tone(50.0,at,.1) }
            out.forEachIndexed { c,data -> assertTrue(data.level()>.01,"${stage.name}, głośnik $c: ${data.level()}") }
        }
    }
    @Test fun loudMusicDoesNotClip() {
        for(channels in listOf(1,2,6,8)) for((stage,output) in listOf(Rig.Headphones to 2,Rig.Five to 6,Rig.Seven to 8)) {
            if(stage!=Rig.Headphones && channels>=output) continue
            val out=play(channels,stage,output,2) { at,c -> if(sin(2*PI*(70.0+c)*at/rate)>0) 1.0 else -1.0 }
            assertTrue(out.all { data -> data.all { abs(it)<=.981f } },"$channels na $output")
        }
    }
    @Test fun loudnessStaysClose() {
        for(depth in 0..2) {
            val (l,r)=play(2,Rig.Headphones,2,depth) { at,c -> noise(at,0)+.7*noise(at,1+c) }
            var before=0.0; for(i in rate/2 until rate) { val x=noise(i,0)+.7*noise(i,1); before+=x*x }
            assertEquals(0.0,decibels((l.level()+r.level())/2,sqrt(before/(rate/2))),3.0,"siła $depth")
        }
    }
    @Test fun silenceStaysSilentAndClearForgets() {
        val surround=Surround(rate,2,Rig.Headphones,2)
        val to=FloatArray(2000)
        surround.run(FloatArray(2000) { .5f },to,1000); surround.clear()
        surround.run(FloatArray(2000),to,1000); assertTrue(to.all { abs(it)<1e-6f })
    }
    @Test fun shaperMatchesTheCurve() {
        val shaper=Shaper(rate,2)
        fun change(hertz:Double,gains:List<Float>):Double {
            val data=FloatArray(rate*2) { tone(hertz,it/2).toFloat() }
            shaper.run(data,rate,gains)
            return decibels(data.copyOfRange(rate,rate*2).level(),.2/sqrt(2.0))
        }
        val gains=listOf(0f,6f,0f,0f,0f,-12f,0f,0f,0f,0f)
        assertEquals(6.0,change(64.0,gains),.4); assertEquals(-12.0,change(1000.0,gains),.4); assertEquals(0.0,change(8000.0,gains),.2)
        assertEquals(0.0,change(1000.0,emptyList()),.01)
    }
}
