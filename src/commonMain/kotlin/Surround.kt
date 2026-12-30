import kotlin.math.*

/** Gdzie słychać muzykę. [speakers] to liczba głośników, a zero oznacza słuchawki. */
enum class Rig(val label:String,val speakers:Int) { Headphones("Słuchawki",0), Five("Głośniki 5.1",6), Seven("Głośniki 7.1",8) }
/** Ustawienie dźwięku przestrzennego. [depth] to siła: 0, 1 albo 2. */
data class Space(val stage:Rig,val depth:Int)

// Miejsca głośników. Taką kolejność mają pliki WAV, Windows i Android.
private const val FL=0
private const val FR=1
private const val FC=2
private const val LFE=3
private const val BL=4
private const val BR=5
private const val SL=6
private const val SR=7

/** Ile kanałów wychodzi z [Surround], gdy wchodzi [input]. Plik, który ma ich więcej niż wybrany zestaw, gra tak, jak go nagrano. */
fun wide(space:Space?,input:Int)=when { space==null -> input; space.stage==Rig.Headphones -> 2; else -> maxOf(space.stage.speakers,input) }

/** Dla każdej liczby kanałów mówi, który kanał jest którym głośnikiem. */
private fun order(channels:Int)=when(channels) {
    3 -> intArrayOf(FL,FR,FC)
    4 -> intArrayOf(FL,FR,BL,BR)
    5 -> intArrayOf(FL,FR,FC,BL,BR)
    else -> IntArray(minOf(channels,8)) { it }
}

private class Delay(length:Int) {
    private val line=FloatArray(length+1)
    private var at=0
    fun clear() { line.fill(0f); at=0 }
    /** Oddaje to, co weszło [line].size-1 próbek temu. */
    fun step(x:Float):Float { line[at]=x; at=if(at+1==line.size) 0 else at+1; return line[at] }
}
/** Filtr, który przepuszcza tony poniżej [hertz]. */
private class Low(hertz:Double,rate:Int) {
    private val part=(1-exp(-2*PI*hertz/rate)).toFloat()
    private var last=0f
    fun clear() { last=0f }
    fun step(x:Float):Float { last+=part*(x-last); return last }
}
/** Rozmywa dźwięk w czasie, nie zmieniając jego barwy. */
private class Blur(length:Int) {
    private val line=Delay(length)
    private var back=0f
    fun clear() { line.clear(); back=0f }
    fun step(x:Float):Float { val y=back-.5f*x; back=line.step(x+.5f*y); return y }
}

/** Droga dźwięku od głośnika do jednego ucha: opóźnienie i cień głowy. Model kuli z pracy Browna i Dudy (1998). */
private class Ear(degrees:Double,rate:Int) {
    private val b0:Float; private val b1:Float; private val a1:Float
    private val way:Delay
    private var x1=0f; private var y1=0f
    init {
        val travel=radius/343
        val angle=degrees*PI/180
        way=Delay(((travel+if(angle<PI/2) -travel*cos(angle) else travel*(angle-PI/2))*rate).roundToInt())
        // Dźwięk na wprost ma zostać bez zmian, więc jego cień jest punktem odniesienia.
        val k=rate/(343/radius)
        val own=shade(degrees)*k; val front=shade(90.0)*k
        b0=((1+own)/(1+front)).toFloat(); b1=((1-own)/(1+front)).toFloat(); a1=((1-front)/(1+front)).toFloat()
    }
    private fun shade(degrees:Double)=1.05+.95*cos(degrees/150*PI)
    fun clear() { way.clear(); x1=0f; y1=0f }
    fun step(input:Float):Float {
        val x=way.step(input)
        val y=b0*x+b1*x1-a1*y1
        x1=x; y1=y
        return y
    }
    companion object { const val radius=.0875 }
}
/** Głośnik ustawiony wokół słuchacza. Zero stopni to przód, a dodatnie kąty są po prawej. */
private class Chair(degrees:Double,rate:Int) {
    private val left=Ear(abs(degrees+90).let { if(it>180) 360-it else it },rate)
    private val right=Ear(abs(degrees-90).let { if(it>180) 360-it else it },rate)
    /** Małżowina tłumi wysokie tony zza głowy. */
    private val hidden=if(abs(degrees)>90) Low(4500.0,rate) else null
    var l=0f; private set
    var r=0f; private set
    fun clear() { left.clear(); right.clear(); hidden?.clear() }
    fun step(input:Float) {
        val x=hidden?.step(input)?.let { it+.55f*(input-it) } ?: input
        l=left.step(x); r=right.step(x)
    }
}
/** Krótki pogłos małego pokoju. Bez niego głośniki słychać w środku głowy, a nie wokół niej. */
private class Hall(rate:Int) {
    private val times=doubleArrayOf(.0231,.0297,.0371,.0437)
    private val lines=Array(4) { Delay((times[it]*rate).roundToInt()) }
    private val keep=FloatArray(4) { 10.0.pow(-3*times[it]/.32).toFloat() }
    private val soft=Array(4) { Low(4200.0,rate) }
    private val bass=Array(2) { Low(220.0,rate) }
    private val out=FloatArray(4)
    var l=0f; private set
    var r=0f; private set
    fun clear() { lines.forEach { it.clear() }; soft.forEach { it.clear() }; bass.forEach { it.clear() }; out.fill(0f) }
    fun step(left:Float,right:Float) {
        val a=left-bass[0].step(left); val b=right-bass[1].step(right)
        val half=(out[0]+out[1]+out[2]+out[3])*.5f
        for(i in 0..3) out[i]=keep[i]*soft[i].step(lines[i].step((if(i%2==0) a else b)+half-out[i]))
        l=out[0]-out[2]; r=out[1]-out[3]
    }
}

/**
 * Dźwięk przestrzenny. Zwykłe stereo rozkłada na przód, środek i tył, a nagrania 5.1 i 7.1 bierze takie, jakie są.
 * Potem oddaje je głośnikom albo słuchawkom, w których słychać je tak, jakby stały wokół głowy.
 * [output] to liczba kanałów na wyjściu. Swoją kopię części słuchawkowej ma Surround.swift.
 */
class Surround(rate:Int,private val input:Int,private val stage:Rig,val output:Int) {
    private val order=order(input)
    private val bus=FloatArray(8)
    var depth=1

    // Rozkładanie stereo
    private val slow=(1-exp(-1/(.06*rate))).toFloat()
    private var ll=0f; private var rr=0f; private var lr=0f
    private val farLeft=Delay((.0119*rate).toInt()); private val farRight=Delay((.0147*rate).toInt())
    private val blurLeft=arrayOf(Blur((.0053*rate).toInt()),Blur((.0017*rate).toInt()))
    private val blurRight=arrayOf(Blur((.0047*rate).toInt()),Blur((.0021*rate).toInt()))
    private val roofLeft=Low(9000.0,rate); private val roofRight=Low(9000.0,rate)
    private val floorLeft=Low(120.0,rate); private val floorRight=Low(120.0,rate)
    private val backLeft=Delay((.0083*rate).toInt()); private val backRight=Delay((.0091*rate).toInt())
    private val deep=arrayOf(Low(80.0,rate),Low(80.0,rate))

    // Słuchawki
    private val spots=if(stage!=Rig.Headphones) emptyArray() else arrayOf(FL to -30.0,FR to 30.0,BL to if(input==8) -145.0 else -110.0,BR to if(input==8) 145.0 else 110.0,SL to -90.0,SR to 90.0)
        .filter { input>=7 || it.first<SL }.map { it.first to Chair(it.second,rate) }.toTypedArray()
    private val wait=Delay((Ear.radius/343*rate).roundToInt())
    private val hall=Hall(rate)

    private var peak=0f
    private val calm=exp(-1/(.12*rate)).toFloat()

    /** Zapomina poprzednie dźwięki, na przykład po przewinięciu. */
    fun clear() {
        ll=0f; rr=0f; lr=0f; peak=0f
        listOf(farLeft,farRight,backLeft,backRight,wait).forEach { it.clear() }
        (blurLeft+blurRight).forEach { it.clear() }
        listOf(roofLeft,roofRight,floorLeft,floorRight,deep[0],deep[1]).forEach { it.clear() }
        spots.forEach { it.second.clear() }; hall.clear()
    }

    /** Przelicza [frames] ramek. Próbki kanałów leżą na zmianę, a [from] i [to] to osobne tablice. */
    fun run(from:FloatArray,to:FloatArray,frames:Int) {
        var i=0; var o=0
        // Nic do rozłożenia: zwykłe stereo na dwóch głośnikach albo nagranie, które już pasuje do zestawu.
        val plain=stage!=Rig.Headphones && (input==output || input==1 && output==2)
        repeat(frames) {
            if(plain) for(c in 0 until output) to[o+c]=from[i+minOf(c,input-1)]
            else {
                bus.fill(0f)
                if(input<=2) spread(from[i],from[i+input-1]) else unpack(from,i)
                if(stage==Rig.Headphones) wear(to,o) else place(to,o)
                limit(to,o)
            }
            i+=input; o+=output
        }
    }

    private fun unpack(from:FloatArray,i:Int) {
        if(input==7) {
            // Systemy różnie układają trzy tylne kanały 6.1, więc każdy trafia po równo na obie strony.
            for(c in 0..3) bus[c]=from[i+c]
            val back=(from[i+4]+from[i+5]+from[i+6])*.5f
            bus[BL]=back; bus[BR]=back
        } else for(c in order.indices) bus[order[c]]=from[i+c]
    }

    /** To, co wspólne dla obu kanałów, idzie na środek, a to, co w nich różne, także do tyłu. */
    private fun spread(l:Float,r:Float) {
        ll+=slow*(l*l-ll); rr+=slow*(r*r-rr); lr+=slow*(l*r-lr)
        val same=(2*lr/(ll+rr+tiny)).coerceIn(0f,1f)
        // W słuchawkach to, co wspólne, omija cienie głowy, bo dwa głośniki naraz wycinałyby z głosu część tonów.
        val mid=(l+r)*.5f*same*(if(stage==Rig.Headphones) .95f else middle[depth])
        val rear=behind[depth]*(if(stage==Rig.Headphones) .65f else 1f)
        val a=(l-(lr/(rr+tiny)).coerceIn(-1f,1f)*r)*rear
        val b=(r-(lr/(ll+tiny)).coerceIn(-1f,1f)*l)*rear
        bus[FL]=l-mid; bus[FR]=r-mid; bus[FC]=mid*root
        val x=blurLeft[1].step(blurLeft[0].step(farLeft.step(roofLeft.step(a-floorLeft.step(a)))))
        val y=blurRight[1].step(blurRight[0].step(farRight.step(roofRight.step(b-floorRight.step(b)))))
        bus[BL]=x; bus[BR]=y
        if(output==8) {
            bus[SL]=x*.8f; bus[SR]=y*.8f
            bus[BL]=backLeft.step(x)*.8f; bus[BR]=backRight.step(y)*.8f
        }
        if(stage!=Rig.Headphones) bus[LFE]=deep[1].step(deep[0].step((l+r)*.5f))*.35f
    }

    private fun wear(to:FloatArray,o:Int) {
        // Dźwięk ze środka dociera do obu uszu tak samo, więc zostaje czysty. Stereo ma go już na poziomie jednego kanału.
        val middle=wait.step(bus[FC]*(if(input<=2) 1/root else .7f)+bus[LFE])
        var l=middle; var r=middle
        for((at,spot) in spots) { spot.step(bus[at]+quiet); l+=spot.l*.5f; r+=spot.r*.5f }
        hall.step(bus[FL]+bus[FC]*.5f+bus[BL]+bus[SL]+quiet,bus[FR]+bus[FC]*.5f+bus[BR]+bus[SR]-quiet)
        val room=echo[depth]
        to[o]=l+hall.l*room; to[o+1]=r+hall.r*room
    }

    private fun place(to:FloatArray,o:Int) {
        when(output) {
            2 -> {
                to[o]=.7f*(bus[FL]+half*(bus[FC]+bus[BL]+bus[SL])); to[o+1]=.7f*(bus[FR]+half*(bus[FC]+bus[BR]+bus[SR]))
            }
            6 -> { for(c in 0..3) to[o+c]=bus[c]; to[o+4]=bus[BL]+bus[SL]*half; to[o+5]=bus[BR]+bus[SR]*half }
            else -> {
                for(c in 0 until output) to[o+c]=if(c<8) bus[c] else 0f
                // W 7.1 głośniki boczne grają to, co w 5.1 jest z tyłu.
                if(output==8 && input in 3..7) for(c in 0..1) { to[o+SL+c]=bus[BL+c]*half; to[o+BL+c]=bus[BL+c]*half }
            }
        }
    }

    /** Pilnuje, żeby zsumowane kanały nie trzeszczały. Ścisza wszystkie naraz, więc dźwięk nie zmienia miejsca. */
    private fun limit(to:FloatArray,o:Int) {
        peak*=calm
        for(c in o until o+output) { val level=abs(to[c]); if(level>peak) peak=level }
        if(peak>.98f) { val less=.98f/peak; for(c in o until o+output) to[c]*=less }
    }

    private companion object {
        val middle=floatArrayOf(.45f,.65f,.8f)
        val behind=floatArrayOf(.45f,.8f,1.15f)
        val echo=floatArrayOf(.10f,.18f,.28f)
        const val root=1.4142135f
        const val half=.70710677f
        const val tiny=1e-9f
        /** Niesłyszalny szum, bez którego filtry w ciszy bardzo zwalniają procesor. */
        const val quiet=1e-15f
    }
}

/** Korektor dla odtwarzaczy, które nie mają własnego. Te same filtry ma Equalizer.swift. */
class Shaper(rate:Int,private val channels:Int) {
    private val rate=rate.toDouble()
    private val shape=Array(tones.size) { FloatArray(5) }
    private val used=BooleanArray(tones.size)
    private val memory=Array(tones.size) { FloatArray(channels*2) }
    private var now:List<Float>?=null
    fun clear() { memory.forEach { it.fill(0f) } }
    private fun build(gains:List<Float>) {
        now=gains
        tones.forEachIndexed { i,tone ->
            val gain=gains.getOrElse(i) { 0f }
            used[i]=gain!=0f && tone<rate*.49
            if(!used[i]) { memory[i].fill(0f); return@forEachIndexed }
            val a=10.0.pow(gain/40.0); val w=2*PI*tone/rate; val alpha=sin(w)/(2*1.41); val a0=1+alpha/a
            shape[i][0]=((1+alpha*a)/a0).toFloat(); shape[i][1]=(-2*cos(w)/a0).toFloat(); shape[i][2]=((1-alpha*a)/a0).toFloat()
            shape[i][3]=shape[i][1]; shape[i][4]=((1-alpha/a)/a0).toFloat()
        }
    }
    /** Pusta lista niczego nie zmienia. */
    fun run(data:FloatArray,frames:Int,gains:List<Float>) {
        if(gains!==now) build(gains)
        for(band in shape.indices) if(used[band]) {
            val s=shape[band]; val m=memory[band]
            for(c in 0 until channels) {
                var one=m[c*2]; var two=m[c*2+1]
                var i=c
                repeat(frames) {
                    val x=data[i]; val y=s[0]*x+one
                    one=s[1]*x-s[3]*y+two; two=s[2]*x-s[4]*y
                    data[i]=y; i+=channels
                }
                m[c*2]=one; m[c*2+1]=two
            }
        }
    }
}
