import java.io.ByteArrayInputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.sound.sampled.*
import kotlin.math.*
import kotlin.test.*

/** Odtwarzacz dźwięku przestrzennego z komputera, na udawanych głośnikach. Z SPACE=1 także na prawdziwych. */
class SpaceSoundTest {
    private val rate=44100
    private val folder=File(System.getProperty("java.io.tmpdir"),"freewave-proba").apply { mkdirs() }
    /** Zapamiętuje, co zagrało, i gra tak szybko, jak dostaje. */
    private class Fake(override val channels:Int):Speakers {
        val heard=java.io.ByteArrayOutputStream()
        @Volatile var closed=false
        @Volatile var held=false
        override val waiting=0
        override fun write(data:ByteArray,size:Int) { synchronized(heard) { heard.write(data,0,size) }; Thread.sleep(1) }
        override fun pause(on:Boolean) { held=on }
        override fun flush() { synchronized(heard) { heard.reset() } }
        override fun close() { closed=true }
        fun levels():List<Double> { val all=ByteBuffer.wrap(synchronized(heard) { heard.toByteArray() }).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer(); return List(channels) { c -> var sum=0.0; var n=0; var i=c; while(i<all.limit()) { sum+=(all.get(i)/32768.0).pow(2); n++; i+=channels }; sqrt(sum/maxOf(n,1)) } }
    }
    /** Plik WAV z tonem na wybranych kanałach. */
    private fun wav(name:String,channels:Int,seconds:Int,tone:(Int)->Double):File {
        val data=ByteBuffer.allocate(rate*seconds*channels*2).order(ByteOrder.LITTLE_ENDIAN)
        for(i in 0 until rate*seconds) for(c in 0 until channels) data.putShort((tone(c).let { if(it==0.0) 0.0 else sin(2*PI*it*i/rate) }*8000).toInt().toShort())
        return File(folder,name).also { AudioSystem.write(AudioInputStream(ByteArrayInputStream(data.array()),AudioFormat(rate.toFloat(),16,channels,true,false),(rate*seconds).toLong()),AudioFileFormat.Type.WAVE,it) }
    }
    private fun wait(what:String,seconds:Int=10,ready:()->Boolean) { val end=System.nanoTime()+seconds*1_000_000_000L; while(!ready()) { if(System.nanoTime()>end) fail("nie doczekałem się: $what"); Thread.sleep(5) } }

    @Test fun playsSeeksAndEnds() {
        val made=ArrayList<Fake>(); var broken=""
        val sound=SpaceSound(wav("stereo.wav",2,6) { 440.0 },folder,Space(Rig.Five,1),0.0,false,{ broken=it }) { channels,_,_ -> Fake(channels).also { made+=it } }
        wait("początek") { sound.playing && sound.time>1 }
        assertEquals(6,made.single().channels); assertEquals(6.0,sound.duration,.01)
        sound.toggle(); wait("pauza") { made[0].held }; val at=sound.time; Thread.sleep(60); assertEquals(at,sound.time); assertFalse(sound.playing)
        sound.space=Space(Rig.Headphones,2); sound.toggle(); wait("zmiana na słuchawki") { made.size==2 && sound.time>at }
        assertTrue(made[0].closed); assertEquals(2,made[1].channels)
        sound.seek(5.5); assertEquals(5.5,sound.time); wait("koniec") { sound.ended }; assertEquals(6.0,sound.time,.05); assertFalse(sound.playing)
        sound.seek(1.0); wait("granie po końcu") { sound.playing && sound.time in 1.0..5.0 }
        sound.close(); wait("sprzątanie") { made[1].closed && folder.listFiles()!!.none { it.extension=="pcm" } }
        assertEquals("",broken)
    }
    @Test fun surroundFileReachesItsSpeakers() {
        val file=wav("tyl.wav",6,2) { if(it==4) 3000.0 else 0.0 }
        lateinit var out:Fake
        var sound=SpaceSound(file,folder,Space(Rig.Five,1),0.0,false,{}) { channels,_,_ -> Fake(channels).also { out=it } }
        wait("koniec") { sound.ended }; sound.close()
        val five=out.levels(); assertTrue(five[4]>.1); assertTrue(five.filterIndexed { i,_ -> i!=4 }.all { it<1e-4 },"$five")
        sound=SpaceSound(file,folder,Space(Rig.Headphones,1),0.0,false,{}) { channels,_,_ -> Fake(channels).also { out=it } }
        wait("koniec") { sound.ended }; sound.close()
        val ears=out.levels(); assertTrue(ears[0]>ears[1]*1.2,"$ears")
    }
    @Test fun brokenFileAndMissingSpeakersAreReported() {
        var why=""
        SpaceSound(File(folder,"nic.mp3").apply { writeText("to nie jest muzyka") },folder,Space(Rig.Headphones,1),0.0,false,{ why=it }) { channels,_,_ -> Fake(channels) }
        wait("błąd pliku",30) { why.isNotEmpty() }
        var other=""
        SpaceSound(wav("krotki.wav",2,1) { 300.0 },folder,Space(Rig.Headphones,1),0.0,false,{ other=it }) { _,_,_ -> error("brak głośników") }
        wait("błąd wyjścia") { "brak głośników" in other }
    }

    /** Prawdziwy dekoder i prawdziwe wyjście. Pliki 5.1 w AAC i MP3 robi wcześniej ffmpeg, z tonem tylko w lewym tylnym głośniku. */
    @Test fun realSystem() {
        if(System.getenv("SPACE")!="1") return
        fun note(text:String)=println("::notice title=${System.getProperty("os.name")}::$text")
        note("głośniki według systemu: ${countSpeakers()}")
        val bad=ArrayList<String>()
        for(name in listOf("tyl51.m4a","tyl51.wav","tyl71.wav","lewy.mp3","lewy.m4a")) {
            val file=File("proba",name)
            val out=java.io.ByteArrayOutputStream(); var channels=0; var hertz=0; var seconds=0.0
            val from=System.nanoTime()
            val result=runCatching { unpack(file,{ true },{ c,r,s -> channels=c; hertz=r; seconds=s },out::write) }
            val took=(System.nanoTime()-from)/1_000_000
            val all=ByteBuffer.wrap(out.toByteArray()).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
            val levels=List(channels) { c -> (0 until minOf(all.limit()/channels,hertz*3)).sumOf { (all.get(it*channels+c)/32768.0).pow(2) }.let { sqrt(it/(hertz*3)) } }
            val loud=levels.indices.maxByOrNull { levels[it] }
            val fine=result.isSuccess && loud==(if("tyl" in name) 4 else 0) && channels==(if("51" in name) 6 else if("71" in name) 8 else 2)
            if(!fine) bad+=name
            note("$name: ${if(fine) "OK" else "ŹLE"}, $channels kanałów, $hertz Hz, $seconds s, rozpakowany w $took ms, najgłośniejszy $loud, ${levels.map { "%.3f".format(it) }} ${result.exceptionOrNull() ?: ""}")
        }
        for(stage in Rig.entries) for(name in listOf("tyl51.m4a","lewy.mp3")) {
            var why=""; var got=0
            val sound=SpaceSound(File("proba",name),folder,Space(stage,1),0.0,false,{ why=it }) { c,r,b -> openSpeakers(c,r,b).also { got=it.channels } }
            Thread.sleep(3000); val a=sound.time; Thread.sleep(2000); val b=sound.time
            sound.toggle(); Thread.sleep(500); val c=sound.time; Thread.sleep(700); val d=sound.time
            sound.seek(sound.duration-1); sound.toggle(); Thread.sleep(3000)
            val fine=why.isEmpty() && b-a in 1.7..2.3 && abs(d-c)<.05 && sound.ended
            if(!fine) bad+="$stage $name"
            note("${stage.name} $name: ${if(fine) "OK" else "ŹLE"}, kanałów $got, w 2 s zagrało ${"%.2f".format(b-a)} s, pauza ${"%.2f".format(d-c)} s, koniec ${sound.ended} $why")
            sound.close()
        }
        // PulseAudio oddaje to, co dostał, więc widać, czy tył naprawdę trafił do tyłu.
        if(!windows && !mac) {
            val names="front-left,front-right,front-center,lfe,rear-left,rear-right"
            val sound=SpaceSound(File("proba","tyl51.m4a"),folder,Space(Rig.Five,1),0.0,false,{ })
            Thread.sleep(1500)
            val ear=ProcessBuilder("parec","-d","kino.monitor","--format=s16le","--rate=44100","--channels=6","--channel-map=$names").start()
            val data=ByteBuffer.wrap(ear.inputStream.readNBytes(44100*2*6*2)).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer(); ear.destroy(); sound.close()
            val levels=List(6) { c -> var sum=0.0; for(i in c until data.limit() step 6) sum+=(data.get(i)/32768.0).pow(2); sqrt(sum/(data.limit()/6)) }
            if(levels[4]<.03 || levels.filterIndexed { i,_ -> i!=4 }.any { it>.003 }) bad+="kolejność w Linuksie"
            note("nagrane z wyjścia: ${names.split(',').zip(levels).joinToString { (n,l) -> "$n ${"%.3f".format(l)}" }}")
        }
        // Prosto do systemu, bez sprawdzania liczby głośników.
        for(count in listOf(6,8)) note("otwarcie $count kanałów: "+runCatching { if(windows) WindowsSpeakers(count,44100,1024).use { w -> repeat(40) { w.write(ByteArray(1024*count*2),1024*count*2) }; "OK, czeka ${w.waiting}" } else openSpeakers(count,44100,1024).use { "dostałem ${it.channels}" } }.getOrElse { "$it" })
        assertEquals(emptyList(),bad)
    }
}
