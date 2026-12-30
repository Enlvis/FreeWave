import java.io.BufferedInputStream
import java.io.DataInputStream
import java.io.File
import java.io.InputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.sound.sampled.*

// JavaFX gra tylko stereo i nie oddaje próbek, więc dźwięk przestrzenny na komputerze ma własny odtwarzacz.

/** Rozpakowany utwór w pliku tymczasowym. Jeden wątek go zapisuje, a drugi już z niego gra. */
internal class Tape(folder:File):AutoCloseable {
    private val file=folder.mkdirs().let { File.createTempFile("przestrzen",".pcm",folder) }
    private val data=RandomAccessFile(file,"rw")
    @Volatile var channels=0; private set
    @Volatile var rate=0; private set
    @Volatile private var length=0.0
    @Volatile var whole=false; private set
    @Volatile var frames=0L; private set
    private var size=0L
    val seconds get()=if(rate==0) 0.0 else if(whole) frames.toDouble()/rate else length
    fun begin(channels:Int,rate:Int,seconds:Double) { check(channels in 1..8 && rate in 4000..768000) { "$channels kanałów, $rate Hz" }; length=seconds; this.channels=channels; this.rate=rate }
    @Synchronized fun write(part:ByteArray) { data.seek(size); data.write(part); size+=part.size; frames=size/(channels*2) }
    fun finish() { check(frames>0) { "brak dźwięku" }; whole=true }
    /** Oddaje liczbę ramek. Zero znaczy, że trzeba chwilę poczekać, a -1, że to już koniec. */
    @Synchronized fun read(from:Long,into:ByteArray):Int {
        val frame=channels*2
        val ready=minOf(frames-from,(into.size/frame).toLong()).toInt()
        // Przed końcem zapisu bierzemy tylko pełne kawałki.
        if(ready<=0 || !whole && ready<into.size/frame) return if(whole) -1 else 0
        data.seek(from*frame); data.readFully(into,0,ready*frame)
        return ready
    }
    @Synchronized override fun close() { data.close(); file.delete() }
}

/** Rozpakowuje plik tym, co ma dany system. Fałsz oznacza, że utwór przestał być potrzebny. */
internal fun unpack(source:File,wanted:()->Boolean,begin:(Int,Int,Double)->Unit,write:(ByteArray)->Unit):Boolean {
    if(source.extension.lowercase() in listOf("wav","aif","aiff")) try { return unpackPlain(source,wanted,begin,write) } catch(_:UnsupportedAudioFileException) {}
    return when { windows -> unpackWindows(source,wanted,begin,write); mac -> unpackMac(source,wanted,begin,write); else -> unpackLinux(source,wanted,begin,write) }
}
private fun unpackPlain(source:File,wanted:()->Boolean,begin:(Int,Int,Double)->Unit,write:(ByteArray)->Unit):Boolean=AudioSystem.getAudioInputStream(source).use { raw ->
    val old=raw.format
    val plain=AudioFormat(AudioFormat.Encoding.PCM_SIGNED,old.sampleRate,16,old.channels,old.channels*2,old.sampleRate,false)
    val sound=if(old.matches(plain)) raw else try { AudioSystem.getAudioInputStream(plain,raw) } catch(e:IllegalArgumentException) { throw UnsupportedAudioFileException("${e.message}") }
    begin(old.channels,old.sampleRate.toInt(),if(raw.frameLength>0) raw.frameLength/old.sampleRate.toDouble() else 0.0)
    pour(sound,wanted,old.channels*2,write)
}
private fun pour(from:InputStream,wanted:()->Boolean,frame:Int,write:(ByteArray)->Unit):Boolean {
    while(wanted()) {
        val part=from.readNBytes(8192*frame)
        if(part.size>=frame) write(if(part.size%frame==0) part else part.copyOf(part.size/frame*frame))
        if(part.size<8192*frame) return true
    }
    return false
}
/** Linux nie ma jednego dekodera dla wszystkich, ale prawie każdy ma w paczkach program ffmpeg. */
private fun unpackLinux(source:File,wanted:()->Boolean,begin:(Int,Int,Double)->Unit,write:(ByteArray)->Unit):Boolean {
    val work=ProcessBuilder("ffmpeg","-v","error","-nostdin","-i",source.path,"-map","0:a:0","-c:a","pcm_s16le","-f","wav","-").redirectError(ProcessBuilder.Redirect.DISCARD).start()
    try {
        val out=DataInputStream(BufferedInputStream(work.inputStream,65536))
        val head=ByteArray(12)
        try { out.readFully(head) } catch(_:java.io.EOFException) { error("ffmpeg nie otworzył pliku") }
        var channels=0
        while(true) {
            val name=String(out.readNBytes(4),Charsets.ISO_8859_1); val size=Integer.reverseBytes(out.readInt())
            if(name=="data") break
            val part=ByteBuffer.wrap(out.readNBytes(size+size%2)).order(ByteOrder.LITTLE_ENDIAN)
            if(name=="fmt ") { channels=part.getShort(2).toInt(); begin(channels,part.getInt(4),0.0) }
        }
        return pour(out,wanted,channels*2,write)
    } finally { work.destroyForcibly() }
}

/** Wyjście dźwięku. Kanały idą w kolejności z plików WAV: przód, środek, bas, tył, boki. */
internal interface Speakers:AutoCloseable {
    val channels:Int
    /** Ile ramek czeka jeszcze na zagranie. */
    val waiting:Int
    fun write(data:ByteArray,size:Int)
    fun pause(on:Boolean)
    fun flush()
}
private class JavaSpeakers(override val channels:Int,rate:Int,block:Int):Speakers {
    private val frame=channels*2
    private val line=(AudioSystem.getLine(DataLine.Info(SourceDataLine::class.java,null)) as SourceDataLine).apply { open(AudioFormat(rate.toFloat(),16,channels,true,false),block*8*frame); start() }
    /** ALSA w Linuksie stawia tylne głośniki przed środkiem i basem. */
    private val places=if(windows || mac || channels<6) null else intArrayOf(0,1,4,5,2,3,6,7)
    private val moved=ByteArray(block*frame)
    override val waiting get()=(line.bufferSize-line.available())/frame
    override fun write(data:ByteArray,size:Int) {
        if(places==null) { line.write(data,0,size); return }
        for(i in 0 until size step frame) for(c in 0 until channels) { moved[i+c*2]=data[i+places[c]*2]; moved[i+c*2+1]=data[i+places[c]*2+1] }
        line.write(moved,0,size)
    }
    override fun pause(on:Boolean) { if(on) line.stop() else line.start() }
    override fun flush() { line.flush() }
    override fun close() { line.stop(); line.close() }
}
/** Ile głośników ma domyślne wyjście. Zero oznacza, że system tego nie mówi. */
internal fun countSpeakers():Int = if(windows) windowsSpeakers() else runCatching {
    val formats=(AudioSystem.getLine(DataLine.Info(SourceDataLine::class.java,null)).lineInfo as DataLine.Info).formats
    if(formats.any { it.channels<1 }) 0 else formats.maxOf { it.channels }
}.getOrDefault(0)
/** Otwiera wyjście o podanej liczbie kanałów, a gdy system go nie da, zwykłe stereo. */
internal fun openSpeakers(channels:Int,rate:Int,block:Int):Speakers {
    fun make(count:Int)=if(windows) WindowsSpeakers(count,rate,block) else JavaSpeakers(count,rate,block)
    // Na dwóch głośnikach sami składamy 5.1 do stereo, bo system gubi przy tym część dźwięku.
    val real=if(channels>2) countSpeakers() else channels
    if(real in 1 until channels && real<6) return make(2)
    return if(channels==2) make(2) else runCatching { make(if(real==6 && channels==8) 6 else channels) }.getOrElse { make(2) }
}

/** Gra jeden utwór z dźwiękiem przestrzennym. Ustawienia można zmieniać w trakcie. */
internal class SpaceSound(private val source:File,folder:File,space:Space,at:Double,paused:Boolean,private val broken:(String)->Unit,private val speakers:(Int,Int,Int)->Speakers=::openSpeakers) {
    private companion object { const val block=1024 }
    private val tape=Tape(folder)
    @Volatile var space=space
    @Volatile var gains=emptyList<Float>()
    @Volatile var volume=1f
    @Volatile private var closed=false
    @Volatile private var held=paused
    @Volatile private var jump=at
    @Volatile var ended=false; private set
    @Volatile var started=false; private set
    @Volatile private var place=at
    /** Czy ma grać, nawet jeśli jeszcze nie zaczął. */
    val going get()=!held
    val playing get()=started && !held && !ended
    val time get()=jump.takeIf { it>=0 } ?: place
    val duration get()=tape.seconds
    private val lock=Object()
    private fun wake()=synchronized(lock) { lock.notifyAll() }
    private fun rest(time:Long)=synchronized(lock) { if(!closed) lock.wait(time) }

    init {
        Thread({ write() },"FreeWave rozpakowywanie").apply { isDaemon=true; start() }
        Thread({ play() },"FreeWave przestrzeń").apply { isDaemon=true; priority=Thread.MAX_PRIORITY; start() }
    }
    fun toggle() { held=!held; wake() }
    fun seek(seconds:Double) { ended=false; jump=seconds.coerceAtLeast(0.0); wake() }
    fun close() { closed=true; wake() }

    private fun fail(e:Throwable) { if(closed) return; closed=true; wake(); broken("$e") }
    private fun write() {
        try { if(unpack(source,{ !closed },tape::begin,tape::write)) tape.finish() } catch(e:Throwable) { fail(e) }
        wake()
    }
    private fun play() {
        var out:Speakers?=null
        try {
            while(!closed && tape.frames==0L) rest(20)
            if(closed) return
            val input=tape.channels; val rate=tape.rate
            val bytes=ByteArray(block*input*2)
            val sound=FloatArray(block*input)
            var room=FloatArray(0)
            var ready=ByteArray(0)
            val shaper=Shaper(rate,input)
            var surround:Surround?=null
            var stage:Rig?=null
            var frame=0L
            var still=false
            var last=0L
            while(!closed) {
                val wish=space
                if(wish.stage!=stage) {
                    out?.close(); out=null
                    val fresh=speakers(wide(wish,input),rate,block); out=fresh
                    stage=wish.stage; still=false
                    surround=Surround(rate,input,wish.stage,fresh.channels)
                    room=FloatArray(block*fresh.channels); ready=ByteArray(block*fresh.channels*2)
                }
                val now=out!!
                val target=jump
                if(target>=0) {
                    val aim=(target*rate).toLong()
                    // Przewijanie dalej, niż sięga rozpakowana część, czeka na resztę.
                    if(!tape.whole && aim+block>tape.frames) { if(started && !still) { now.pause(true); still=true }; rest(20); continue }
                    frame=aim.coerceIn(0,maxOf(0,tape.frames-1)); now.flush(); surround!!.clear(); shaper.clear()
                    place=frame.toDouble()/rate
                    if(jump==target) jump=-1.0
                }
                if(held!=still) { still=held; now.pause(still) }
                started=true
                if(still || ended) { rest(200); continue }
                val count=tape.read(frame,bytes)
                if(count==0) { rest(10); continue }
                if(count<0) {
                    // Niektóre wyjścia nie przyznają się, że skończyły, więc nie czekamy dłużej, niż mieści ich pamięć.
                    if(last==0L) last=System.nanoTime()
                    if(now.waiting>0 && System.nanoTime()-last<(block*8.0/rate+.3)*1e9) rest(10) else ended=true
                    place=(frame-now.waiting).coerceAtLeast(0).toDouble()/rate
                    continue
                }
                last=0
                val whole=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                for(i in 0 until count*input) sound[i]=whole.get(i)/32768f
                shaper.run(sound,count,gains)
                surround!!.run { depth=wish.depth; run(sound,room,count) }
                val level=volume*32767f
                for(i in 0 until count*now.channels) { val x=(room[i]*level).toInt().coerceIn(-32768,32767); ready[i*2]=x.toByte(); ready[i*2+1]=(x shr 8).toByte() }
                now.write(ready,count*now.channels*2)
                frame+=count
                place=(frame-now.waiting).coerceAtLeast(0).toDouble()/rate
            }
        } catch(e:Throwable) { fail(e) }
        finally { runCatching { out?.close() }; closed=true; runCatching { tape.close() } }
    }
}
