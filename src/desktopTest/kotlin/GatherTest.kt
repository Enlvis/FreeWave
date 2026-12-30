import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import kotlin.test.*

class GatherTest {
    private fun box(kind:String,write:DataOutputStream.()->Unit):ByteArray {
        val inside=ByteArrayOutputStream().also { DataOutputStream(it).write() }.toByteArray()
        return ByteBuffer.allocate(inside.size+8).putInt(inside.size+8).put(kind.toByteArray()).put(inside).array()
    }
    private fun DataOutputStream.ints(vararg all:Int)=all.forEach(::writeInt)
    private val start=box("ftyp") { ints(0,0) }+box("moov") {
        write(box("mvhd") { ints(0,0,0,1000,0); write(ByteArray(80)) })
        write(box("trak") {
            write(box("tkhd") { ints(7,0,0,1,0,0); write(ByteArray(60)) })
            write(box("edts") { ints(0) })
            write(box("mdia") {
                write(box("mdhd") { ints(0,0,0,44100,0,0) }); write(box("hdlr") { ints(0,0) })
                write(box("minf") { write(box("smhd") { ints(0,0) }); write(box("stbl") { write(box("stsd") { ints(0,1,99) }); write(box("stts") { ints(0,0) }); write(box("stsz") { ints(0,0,0) }) }) })
            })
        })
        write(box("mvex") { write(box("trex") { ints(0,1,1,1024,0,0) }) })
    }
    private fun part(vararg sizes:Int,fill:Int):ByteArray {
        fun moof(at:Int)=box("moof") { write(box("mfhd") { ints(0,1) }); write(box("traf") { write(box("tfhd") { ints(0x20000,1) }); write(box("trun") { ints(0x201,sizes.size,at); ints(*sizes) }) }) }
        val head=moof(0).size
        return box("styp") { ints(0) }+moof(head+8)+box("mdat") { write(ByteArray(sizes.sum()) { fill.toByte() }) }
    }
    private fun find(data:ByteArray,vararg path:String):ByteBuffer {
        var from=0; var to=data.size
        for(kind in path) {
            var at=from
            while(true) { val size=ByteBuffer.wrap(data).getInt(at).let { if(it==1) ByteBuffer.wrap(data).getLong(at+8).toInt() else it }; if(String(data,at+4,4)==kind) { from=at+8; to=at+size; break }; at+=size; check(at<to) { "brak $kind" } }
        }
        return ByteBuffer.wrap(data,from,to-from).slice()
    }
    private fun ByteBuffer.list()=List(remaining()/4) { getInt(it*4) }

    @Test fun joinsPiecesIntoPlainFile() {
        val file=File.createTempFile("proba",".m4a")
        RandomAccessFile(file,"rw").use { out -> Joiner(start,out).run { add(part(3,5,fill=7)); add(part(2,2,fill=8)); add(part(9,fill=9)); finish() } }
        val data=file.readBytes(); file.delete()
        val table=arrayOf("moov","trak","mdia","minf","stbl")
        assertEquals(listOf(0,0,5,3,5,2,2,9),find(data,*table,"stsz").list())
        assertEquals(listOf(0,1,5,1024),find(data,*table,"stts").list())
        assertEquals(listOf(0,2,1,2,1,3,1,1),find(data,*table,"stsc").list())
        assertEquals(listOf(0,1,99),find(data,*table,"stsd").list())
        val places=find(data,*table,"stco").list().drop(2)
        assertEquals(listOf(7,8,9),places.map { data[it].toInt() }); assertEquals(places[0]+8,places[1])
        assertEquals(5*1024,find(data,"moov","trak","mdia","mdhd").getInt(16)); assertEquals(5*1024*1000/44100,find(data,"moov","mvhd").getInt(16)); assertEquals(5*1024*1000/44100,find(data,"moov","trak","tkhd").getInt(20))
        assertFails { find(data,"moov","mvex") }; assertFails { find(data,"moov","trak","edts") }
    }
    @Test fun refusesDamagedPiece() { val file=File.createTempFile("proba",".m4a"); RandomAccessFile(file,"rw").use { out -> val song=Joiner(start,out); assertFails { song.add(part(3,fill=1).dropLast(2).toByteArray()) }; assertFails { song.finish() } }; file.delete() }
}
