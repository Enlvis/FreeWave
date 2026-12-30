import com.sun.jna.Memory
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import com.sun.jna.ptr.IntByReference
import com.sun.jna.ptr.PointerByReference
import java.io.File

/** Cztery litery, którymi Apple nazywa formaty i ustawienia. */
private fun code(text:String)=text.fold(0) { all,letter -> all shl 8 or letter.code }

/** To samo co [unpackWindows], ale przez AudioToolbox z macOS. */
internal fun unpackMac(source:File,wanted:()->Boolean,begin:(Int,Int,Double)->Unit,write:(ByteArray)->Unit):Boolean {
    val tools=NativeLibrary.getInstance("AudioToolbox")
    val basic=NativeLibrary.getInstance("CoreFoundation")
    fun run(name:String,vararg args:Any?)=tools.getFunction(name).invokeInt(arrayOf(*args))
    fun sure(result:Int) { check(result==0) { "AudioToolbox $result" } }
    val path=source.path.toByteArray()
    val url=basic.getFunction("CFURLCreateFromFileSystemRepresentation").invokePointer(arrayOf(Pointer.NULL,path,path.size.toLong(),0)) ?: error("zła nazwa pliku")
    val opened=PointerByReference()
    try { sure(run("ExtAudioFileOpenURL",url,opened)) } finally { basic.getFunction("CFRelease").invokeVoid(arrayOf(url)) }
    val file=opened.value
    try {
        val format=Memory(40)
        sure(run("ExtAudioFileGetProperty",file,code("ffmt"),IntByReference(40),format))
        val rate=format.getDouble(0).toInt(); val channels=format.getInt(28)
        val length=Memory(8)
        val seconds=if(run("ExtAudioFileGetProperty",file,code("#frm"),IntByReference(8),length)==0) length.getLong(0)/format.getDouble(0) else 0.0
        val frame=channels*2
        // Liczby ze znakiem, jedna za drugą.
        format.setInt(8,code("lpcm")); format.setInt(12,0xC); format.setInt(16,frame); format.setInt(20,1); format.setInt(24,frame); format.setInt(28,channels); format.setInt(32,16); format.setInt(36,0)
        sure(run("ExtAudioFileSetProperty",file,code("cfmt"),40,format))
        // Pliki AAC trzymają środkowy głośnik na początku, a my chcemy kolejności z plików WAV.
        val places=when(channels) { 6 -> 0x3F; 8 -> 0x63F; else -> 0 }
        if(places!=0) sure(run("ExtAudioFileSetProperty",file,code("cclo"),32,Memory(32).apply { clear(); setInt(0,1 shl 16); setInt(4,places) }))
        begin(channels,rate,seconds)
        val room=8192
        val data=Memory((room*frame).toLong())
        val list=Memory(24)
        val count=IntByReference()
        while(wanted()) {
            list.setInt(0,1); list.setInt(8,channels); list.setInt(12,room*frame); list.setPointer(16,data)
            count.value=room
            sure(run("ExtAudioFileRead",file,count,list))
            if(count.value==0) return true
            write(data.getByteArray(0,count.value*frame))
        }
        return false
    } finally { run("ExtAudioFileDispose",file) }
}
