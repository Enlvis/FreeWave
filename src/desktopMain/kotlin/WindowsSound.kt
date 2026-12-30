import com.sun.jna.Function
import com.sun.jna.Memory
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import com.sun.jna.WString
import com.sun.jna.ptr.IntByReference
import com.sun.jna.ptr.LongByReference
import com.sun.jna.ptr.PointerByReference
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

// JavaFX bierze dekoder AAC z biblioteki msmpeg2adec.dll, której część systemów Windows nie ma. Media Foundation ma własny.

private fun guid(text:String)=Memory(16).apply {
    val part=text.split('-')
    setInt(0,part[0].toLong(16).toInt()); setShort(4,part[1].toInt(16).toShort()); setShort(6,part[2].toInt(16).toShort())
    (part[3]+part[4]).chunked(2).forEachIndexed { i,two -> setByte(8L+i,two.toInt(16).toByte()) }
}
/** Wywołuje metodę obiektu COM o podanym numerze. */
private fun Pointer.call(at:Int,vararg args:Any?):Int = Function.getFunction(getPointer(0).getPointer(at*8L),Function.ALT_CONVENTION).invokeInt(arrayOf(this,*args))
private fun fine(code:Int) { check(code>=0) { "Media Foundation 0x${code.toUInt().toString(16)}" } }

/** Zapisuje dźwięk z [source] jako WAV. [wanted] mówi, czy utwór jest jeszcze potrzebny. */
internal fun toWav(source:File,target:File,wanted:()->Boolean):File? = try {
    RandomAccessFile(target,"rw").use { out ->
        var channels=0; var rate=0
        out.setLength(0); out.write(ByteArray(44))
        val whole=unpackWindows(source,wanted,{ c,r,_ -> channels=c; rate=r },out::write)
        val size=(out.length()-44).coerceAtMost(Int.MAX_VALUE.toLong()-44).toInt()
        if(whole) {
            check(size>0) { "brak dźwięku" }
            out.seek(0)
            out.write(ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).put("RIFF".toByteArray()).putInt(size+36).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(channels.toShort())
                .putInt(rate).putInt(rate*channels*2).putShort((channels*2).toShort()).putShort(16).put("data".toByteArray()).putInt(size).array())
        }
        whole
    }.let { if(it) target else { target.delete(); null } }
} catch(e:Throwable) { target.delete(); throw e }

/** Oddaje dźwięk z [source] kawałkami po 16 bitów na próbkę. [begin] dostaje liczbę kanałów, próbkowanie i długość w sekundach. Fałsz oznacza, że utwór przestał być potrzebny. */
internal fun unpackWindows(source:File,wanted:()->Boolean,begin:(Int,Int,Double)->Unit,write:(ByteArray)->Unit):Boolean {
    val system=NativeLibrary.getInstance("mfplat")
    val com=NativeLibrary.getInstance("ole32")
    val joined=com.getFunction("CoInitializeEx").invokeInt(arrayOf(Pointer.NULL,0))>=0
    val held=ArrayList<Pointer>()
    fun PointerByReference.keep()=value.also { held+=it }
    var begun=false
    try {
        fine(system.getFunction("MFStartup").invokeInt(arrayOf(0x20070,0))); begun=true
        val reader=PointerByReference().also { fine(NativeLibrary.getInstance("mfreadwrite").getFunction("MFCreateSourceReaderFromURL").invokeInt(arrayOf(WString(source.path),Pointer.NULL,it))) }.keep()
        val sound=0xFFFFFFFD.toInt() // pierwsza ścieżka dźwięku
        val wish=PointerByReference().also { fine(system.getFunction("MFCreateMediaType").invokeInt(arrayOf(it))) }.keep()
        fine(wish.call(24,guid("48eba18e-f8c9-4687-bf11-0a74c9f96a8f"),guid("73647561-0000-0010-8000-00aa00389b71")))
        fine(wish.call(24,guid("f7e34c9a-42e8-4714-b74b-cb29d72c35e5"),guid("00000001-0000-0010-8000-00aa00389b71")))
        fine(wish.call(21,guid("f2deb57f-40fa-4764-aa33-ed4f2d1ff669"),16))
        fine(reader.call(7,sound,Pointer.NULL,wish))
        val given=PointerByReference().also { fine(reader.call(6,sound,it)) }.keep()
        fun number(key:String)=IntByReference().also { fine(given.call(7,guid(key),it)) }.value
        val channels=number("37e48bf5-645e-4c5b-89de-ada9e29b696a")
        val rate=number("5faeeae7-0290-4c31-9e8a-c534f68d9dba")
        // Długość to PROPVARIANT, w którym liczba setek nanosekund stoi za ośmioma bajtami opisu.
        val length=Memory(24).apply { clear() }
        val seconds=if(reader.call(12,0xFFFFFFFF.toInt(),guid("6c990d33-bb8e-477a-8598-0d5d96fcd88a"),length)>=0) length.getLong(8)/1e7 else 0.0
        begin(channels,rate,seconds)
        val flags=IntByReference(); val stream=IntByReference(); val time=LongByReference()
        while(true) {
            if(!wanted()) return false
            val piece=PointerByReference()
            fine(reader.call(9,sound,0,stream,flags,time,piece))
            check(flags.value and 1==0) { "przerwany odczyt" }
            piece.value?.let { sample ->
                try {
                    val buffer=PointerByReference().also { fine(sample.call(41,it)) }.value
                    try {
                        val data=PointerByReference(); val size=IntByReference()
                        fine(buffer.call(3,data,Pointer.NULL,size))
                        write(data.value.getByteArray(0,size.value)); buffer.call(4)
                    } finally { buffer.call(2) }
                } finally { sample.call(2) }
            }
            if(flags.value and 2!=0) return true
        }
    } finally {
        held.asReversed().forEach { it.call(2) }
        if(begun) system.getFunction("MFShutdown").invokeInt(emptyArray())
        if(joined) com.getFunction("CoUninitialize").invokeVoid(emptyArray())
    }
}

/** Ile głośników ma w ustawieniach Windows domyślne wyjście. Zero oznacza, że nie wiadomo. */
internal fun windowsSpeakers():Int {
    val com=NativeLibrary.getInstance("ole32")
    val joined=com.getFunction("CoInitializeEx").invokeInt(arrayOf(Pointer.NULL,0))>=0
    val held=ArrayList<Pointer>()
    fun find(ask:(PointerByReference)->Int)=PointerByReference().also { fine(ask(it)) }.value.also { held+=it }
    return try {
        val all=find { com.getFunction("CoCreateInstance").invokeInt(arrayOf(guid("bcde0395-e52f-467c-8e3d-c4579291692e"),Pointer.NULL,23,guid("a95664d2-9614-4f35-a746-de8db63617e6"),it)) }
        val device=find { all.call(4,0,1,it) }
        val client=find { device.call(3,guid("1cb9ad4c-dbfa-4c32-b178-c2f568a703b2"),23,Pointer.NULL,it) }
        val format=PointerByReference().also { fine(client.call(8,it)) }.value
        format.getShort(2).toInt().also { com.getFunction("CoTaskMemFree").invokeVoid(arrayOf(format)) }
    } catch(_:Throwable) { 0 }
    finally { held.asReversed().forEach { it.call(2) }; if(joined) com.getFunction("CoUninitialize").invokeVoid(emptyArray()) }
}

/** Głośniki w Windows przez waveOut. Java umie tam tylko stereo, a tu każdy kanał ma podane swoje miejsce. */
internal class WindowsSpeakers(override val channels:Int,rate:Int,private val block:Int):Speakers {
    private val system=NativeLibrary.getInstance("winmm")
    private fun run(name:String,vararg args:Any?)=system.getFunction(name,Function.ALT_CONVENTION).invokeInt(arrayOf(*args))
    private fun sure(code:Int) { check(code==0) { "waveOut $code" } }
    private val frame=channels*2
    private val head=48L
    /** Osiem kawałków krąży między nami a systemem. Każdy to opis WAVEHDR i zaraz za nim próbki. */
    private val pieces=List(8) { Memory(head+block*frame).apply { clear(); setPointer(0,share(head)); setInt(8,block*frame) } }
    private val out:Pointer
    private var next=0
    init {
        val places=when(channels) { 1 -> 0x4; 2 -> 0x3; 6 -> 0x3F; 8 -> 0x63F; else -> 0 }
        val format=Memory(40).apply {
            setShort(0,0xFFFE.toShort()); setShort(2,channels.toShort()); setInt(4,rate); setInt(8,rate*frame); setShort(12,frame.toShort()); setShort(14,16)
            setShort(16,22); setShort(18,16); setInt(20,places); write(24,guid("00000001-0000-0010-8000-00aa00389b71").getByteArray(0,16),0,16)
        }
        out=PointerByReference().also { sure(run("waveOutOpen",it,-1,format,Pointer.NULL,Pointer.NULL,0)) }.value
        try { pieces.forEach { sure(run("waveOutPrepareHeader",out,it,head.toInt())) } } catch(e:Throwable) { run("waveOutClose",out); throw e }
    }
    private fun busy(piece:Memory)=piece.getInt(24) and 0x10!=0
    override val waiting get()=pieces.sumOf { if(busy(it)) it.getInt(8)/frame else 0 }
    override fun write(data:ByteArray,size:Int) {
        val piece=pieces[next]
        // Zajęty kawałek przez dwie sekundy oznacza, że głośniki zniknęły.
        for(i in 0..1000) if(!busy(piece)) break else if(i==1000) error("głośniki nie odpowiadają") else Thread.sleep(2)
        piece.write(head,data,0,size); piece.setInt(8,size)
        sure(run("waveOutWrite",out,piece,head.toInt()))
        next=(next+1)%pieces.size
    }
    override fun pause(on:Boolean) { run(if(on) "waveOutPause" else "waveOutRestart",out) }
    override fun flush() { run("waveOutReset",out); next=0 }
    override fun close() { run("waveOutReset",out); pieces.forEach { run("waveOutUnprepareHeader",out,it,head.toInt()) }; run("waveOutClose",out) }
}
