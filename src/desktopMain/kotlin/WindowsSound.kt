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
internal fun toWav(source:File,target:File,wanted:()->Boolean):File? {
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
        RandomAccessFile(target,"rw").use { out ->
            out.setLength(0); out.write(ByteArray(44))
            val flags=IntByReference(); val stream=IntByReference(); val time=LongByReference()
            while(true) {
                if(!wanted()) { out.close(); target.delete(); return null }
                val piece=PointerByReference()
                fine(reader.call(9,sound,0,stream,flags,time,piece))
                check(flags.value and 1==0) { "przerwany odczyt" }
                piece.value?.let { sample ->
                    try {
                        val buffer=PointerByReference().also { fine(sample.call(41,it)) }.value
                        try {
                            val data=PointerByReference(); val size=IntByReference()
                            fine(buffer.call(3,data,Pointer.NULL,size))
                            out.write(data.value.getByteArray(0,size.value)); buffer.call(4)
                        } finally { buffer.call(2) }
                    } finally { sample.call(2) }
                }
                if(flags.value and 2!=0) break
            }
            val size=(out.length()-44).coerceAtMost(Int.MAX_VALUE.toLong()-44).toInt()
            check(size>0) { "brak dźwięku" }
            out.seek(0)
            out.write(ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).put("RIFF".toByteArray()).putInt(size+36).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(channels.toShort())
                .putInt(rate).putInt(rate*channels*2).putShort((channels*2).toShort()).putShort(16).put("data".toByteArray()).putInt(size).array())
        }
        return target
    } catch(e:Throwable) { target.delete(); throw e }
    finally {
        held.asReversed().forEach { it.call(2) }
        if(begun) system.getFunction("MFShutdown").invokeInt(emptyArray())
        if(joined) com.getFunction("CoUninitialize").invokeVoid(emptyArray())
    }
}
