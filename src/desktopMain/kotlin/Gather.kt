import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URI
import java.nio.ByteBuffer
import java.util.concurrent.Callable
import java.util.concurrent.Executors

/**
 * SoundCloud wysyła dźwięk w kawałkach MP4 (HLS), których JavaFX nie odtwarza. Tu składają się w jeden zwykły plik M4A,
 * bez ponownego kodowania. [wanted] mówi, czy utwór jest jeszcze potrzebny.
 */
internal fun gather(list:String,folder:File,wanted:()->Boolean):File? {
    val lines=String(load(list)).lines().map { it.trim() }
    check(lines.firstOrNull()=="#EXTM3U" && lines.none { it.startsWith("#EXT-X-KEY") && "METHOD=NONE" !in it }) { "nieznana lista HLS" }
    fun full(address:String)=URI(list).resolve(address).toString()
    val parts=lines.filter { it.isNotEmpty() && !it.startsWith("#") }.map(::full)
    check(parts.isNotEmpty()) { "pusta lista HLS" }
    val head=lines.firstOrNull { it.startsWith("#EXT-X-MAP:") }?.let { Regex("URI=\"([^\"]+)\"").find(it)?.groupValues?.get(1) }?.let(::full)
    folder.mkdirs()
    val file=File.createTempFile("utwor",if(head==null) ".mp3" else ".m4a",folder)
    val pool=Executors.newFixedThreadPool(8) { work -> Thread(work).apply { isDaemon=true } }
    try {
        // Kawałki pobierają się równolegle, ale trafiają do pliku po kolei. Naraz czeka ich najwyżej kilkanaście.
        val waiting=ArrayDeque<java.util.concurrent.Future<ByteArray>>()
        var asked=0
        fun next():ByteArray? {
            while(asked<parts.size && waiting.size<16) { val part=parts[asked++]; waiting+=pool.submit(Callable { load(part) }) }
            return waiting.removeFirstOrNull()?.get()
        }
        RandomAccessFile(file,"rw").use { out ->
            val song=head?.let { Joiner(load(it),out) }
            while(true) {
                if(!wanted()) { out.close(); file.delete(); return null }
                val part=next() ?: break
                if(song!=null) song.add(part) else out.write(part)
            }
            song?.finish()
        }
        return file
    } catch(e:Exception) { file.delete(); throw e } finally { pool.shutdownNow() }
}
/** Jedna nieudana próba na kawałek nie psuje całego utworu. */
private fun load(address:String):ByteArray {
    require(address.startsWith("https://"))
    var last:Exception?=null
    repeat(3) { attempt ->
        try {
            val link=URI(address).toURL().openConnection() as HttpURLConnection
            link.connectTimeout=10000; link.readTimeout=15000
            check(link.responseCode==200) { "HTTP ${link.responseCode}" }
            return link.inputStream.use { it.readBytes() }
        } catch(e:InterruptedException) { throw e } catch(e:Exception) { last=e; Thread.sleep(300L*(attempt+1)) }
    }
    throw last!!
}

private class Box(val kind:String,val from:Int,val body:Int,val to:Int)
private fun boxes(data:ByteBuffer,from:Int,to:Int):List<Box> {
    val found=ArrayList<Box>()
    var at=from
    while(at+8<=to) {
        val short=data.getInt(at).toLong() and 0xFFFFFFFFL
        val kind=String(ByteArray(4) { data.get(at+4+it) },Charsets.ISO_8859_1)
        val size=if(short==1L) data.getLong(at+8) else if(short==0L) (to-at).toLong() else short
        check(size>=8 && at+size<=to) { "uszkodzony MP4" }
        found+=Box(kind,at,at+(if(short==1L) 16 else 8),(at+size).toInt())
        at=(at+size).toInt()
    }
    return found
}
private fun box(kind:String,vararg inside:ByteArray):ByteArray {
    val out=ByteBuffer.allocate(8+inside.sumOf { it.size }).putInt(8+inside.sumOf { it.size }).put(kind.toByteArray(Charsets.ISO_8859_1))
    inside.forEach(out::put)
    return out.array()
}
private fun numbers(vararg values:Int)=ByteBuffer.allocate(values.size*4).apply { values.forEach(::putInt) }.array()

/** Zamienia MP4 w kawałkach na zwykły: próbki idą jedna za drugą, a na końcu powstaje ich pełny spis. */
internal class Joiner(start:ByteArray,private val out:RandomAccessFile) {
    private val head=ByteBuffer.wrap(start)
    private val moov=boxes(head,0,start.size).first { it.kind=="moov" }
    private fun ByteBuffer.inside(box:Box)=boxes(this,box.body,box.to)
    private val track=head.inside(moov).first { it.kind=="trak" }
    /** Wartości, które obowiązują, gdy kawałek nie podaje własnych. */
    private val usual=head.inside(moov).firstOrNull { it.kind=="mvex" }?.let { head.inside(it) }?.firstOrNull { it.kind=="trex" }
    private val usualTime=usual?.let { head.getInt(it.body+12) } ?: 0
    private val usualSize=usual?.let { head.getInt(it.body+16) } ?: 0
    private val sizes=ArrayList<Int>()
    private val times=ArrayList<Int>()
    /** Początek i liczba próbek każdego ciągłego odcinka. */
    private val runs=ArrayList<Pair<Long,Int>>()
    private val dataAt:Long
    init {
        out.write(box("ftyp","M4A ".toByteArray(),numbers(0),"M4A mp42isom".toByteArray()))
        dataAt=out.filePointer
        out.write(numbers(1)); out.write("mdat".toByteArray()); out.writeLong(0)
    }
    fun add(part:ByteArray) {
        val data=ByteBuffer.wrap(part)
        for(moof in boxes(data,0,part.size).filter { it.kind=="moof" }) {
            val traf=data.inside(moof).firstOrNull { it.kind=="traf" } ?: continue
            val inner=data.inside(traf)
            val info=inner.first { it.kind=="tfhd" }
            val flags=data.getInt(info.body) and 0xFFFFFF
            var at=info.body+8
            var base=moof.from.toLong()
            if(flags and 1!=0) { base=data.getLong(at); at+=8 }
            if(flags and 2!=0) at+=4
            var time=usualTime; var size=usualSize
            if(flags and 8!=0) { time=data.getInt(at); at+=4 }
            if(flags and 16!=0) { size=data.getInt(at); at+=4 }
            // Adres liczony od początku całego pliku, a nie kawałka, nic by nam nie powiedział.
            if(base>part.size) base=moof.from.toLong()
            var here=base.toInt()
            for(run in inner.filter { it.kind=="trun" }) {
                val marks=data.getInt(run.body) and 0xFFFFFF
                val count=data.getInt(run.body+4)
                var row=run.body+8
                if(marks and 1!=0) { here=base.toInt()+data.getInt(row); row+=4 }
                if(marks and 4!=0) row+=4
                var length=0
                repeat(count) {
                    var t=time; var s=size
                    if(marks and 0x100!=0) { t=data.getInt(row); row+=4 }
                    if(marks and 0x200!=0) { s=data.getInt(row); row+=4 }
                    if(marks and 0x400!=0) row+=4
                    if(marks and 0x800!=0) row+=4
                    times+=t; sizes+=s; length+=s
                }
                check(here>=0 && length>=0 && here+length<=part.size) { "uszkodzony kawałek" }
                if(count>0) { runs+=out.filePointer to count; out.write(part,here,length) }
                here+=length
            }
        }
    }
    fun finish() {
        check(sizes.isNotEmpty()) { "brak dźwięku" }
        val end=out.filePointer
        out.seek(dataAt+8); out.writeLong(end-dataAt); out.seek(end)
        val scale=boxOf("trak","mdia","mdhd").let { head.getInt(it.body+if(head.get(it.body).toInt()==1) 20 else 12) }.toLong().coerceAtLeast(1)
        val whole=boxOf("mvhd").let { head.getInt(it.body+if(head.get(it.body).toInt()==1) 20 else 12) }.toLong().coerceAtLeast(1)
        val length=times.sumOf { it.toLong() }
        out.write(copy(moov,length,length*whole/scale))
    }
    private fun boxOf(vararg path:String)=path.fold(moov) { at,kind -> head.inside(at).first { it.kind==kind } }
    private fun raw(box:Box)=head.array().copyOfRange(box.from,box.to)
    /** Przepisuje nagłówek z pierwszego kawałka, wstawiając prawdziwą długość i spis próbek. */
    private fun copy(box:Box,length:Long,shown:Long):ByteArray = when(box.kind) {
        "moov","trak","mdia","minf" -> box(box.kind,*head.inside(box).filter { it.kind !in listOf("mvex","edts","udta") && (it.kind!="trak" || it.from==track.from) }.map { copy(it,length,shown) }.toTypedArray())
        "mvhd" -> timed(box,12,20,shown)
        "tkhd" -> timed(box,16,24,shown,4)
        "mdhd" -> timed(box,12,20,length)
        "stbl" -> box("stbl",raw(head.inside(box).first { it.kind=="stsd" }),*tables())
        else -> raw(box)
    }
    /** [old] i [new] to miejsce skali czasu w obu wersjach pola, a długość stoi [gap] bajtów za nim. */
    private fun timed(box:Box,old:Int,new:Int,value:Long,gap:Int=4):ByteArray {
        val data=ByteBuffer.wrap(raw(box))
        val body=box.body-box.from
        if(data.get(body).toInt()==1) data.putLong(body+new+gap,value) else data.putInt(body+old+gap,value.toInt())
        return data.array()
    }
    private fun tables():Array<ByteArray> {
        val same=ArrayList<IntArray>()
        for(time in times) if(same.lastOrNull()?.get(1)==time) same.last()[0]++ else same+=intArrayOf(1,time)
        val rows=ArrayList<Int>()
        runs.forEachIndexed { i,run -> if(i==0 || runs[i-1].second!=run.second) { rows+=i+1; rows+=run.second; rows+=1 } }
        val places=ByteBuffer.allocate(runs.size*8).apply { runs.forEach { putLong(it.first) } }.array()
        return arrayOf(
            box("stts",numbers(0,same.size,*same.flatMap { it.toList() }.toIntArray())),
            box("stsc",numbers(0,rows.size/3,*rows.toIntArray())),
            box("stsz",numbers(0,0,sizes.size,*sizes.toIntArray())),
            if(runs.last().first<Int.MAX_VALUE) box("stco",numbers(0,runs.size,*runs.map { it.first.toInt() }.toIntArray())) else box("co64",numbers(0,runs.size),places))
    }
}
