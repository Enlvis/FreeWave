package freewave.app

import Space
import Surround
import wide
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import java.nio.ByteBuffer

/** Dźwięk przestrzenny w ExoPlayerze. Dostaje próbki tuż przed wyjściem i oddaje je dla słuchawek albo dla zestawu głośników. */
class SpaceProcessor:BaseAudioProcessor() {
    /** Zmienia go ekran, a czyta wątek dźwięku. */
    @Volatile var space:Space?=null
    /** Kanały na wejściu i wyjściu. Zero oznacza, że nic jeszcze nie grało. */
    @Volatile private var input=0
    @Volatile private var output=0
    private var surround:Surround?=null
    private var made:Space?=null
    private var from=FloatArray(0)
    private var to=FloatArray(0)

    /** Inną liczbę kanałów na wyjściu trzeba ustalić od nowa, więc utwór musi ruszyć jeszcze raz. */
    fun fits(space:Space?)=input==0 || wide(space,input)==output

    override fun onConfigure(inputAudioFormat:AudioProcessor.AudioFormat):AudioProcessor.AudioFormat {
        input=0
        if(inputAudioFormat.encoding!=C.ENCODING_PCM_16BIT || inputAudioFormat.channelCount !in 1..8) return AudioProcessor.AudioFormat.NOT_SET
        input=inputAudioFormat.channelCount
        output=wide(space,input)
        return AudioProcessor.AudioFormat(inputAudioFormat.sampleRate,output,C.ENCODING_PCM_16BIT)
    }
    override fun onFlush() { surround=null; made=null }
    override fun onReset() { surround=null; made=null; input=0 }

    override fun queueInput(data:ByteBuffer) {
        val came=inputAudioFormat.channelCount
        val goes=outputAudioFormat.channelCount
        val frames=data.remaining()/(came*2)
        if(frames==0) return
        val out=replaceOutputBuffer(frames*goes*2)
        val now=space
        if(now==null || wide(now,came)!=goes) {
            // Wyłączony przepuszcza próbki bez zmian. Po zmianie liczby kanałów trwa to ułamek sekundy, zanim utwór ruszy od nowa.
            if(came==goes) out.put(data) else { repeat(frames*goes) { out.putShort(0) }; data.position(data.limit()) }
            out.flip()
            return
        }
        val tool=surround?.takeIf { made?.stage==now.stage } ?: Surround(inputAudioFormat.sampleRate,came,now.stage,goes).also { surround=it }
        made=now
        tool.depth=now.depth
        if(from.size<frames*came) from=FloatArray(frames*came)
        if(to.size<frames*goes) to=FloatArray(frames*goes)
        for(i in 0 until frames*came) from[i]=data.getShort()/32768f
        tool.run(from,to,frames)
        for(i in 0 until frames*goes) out.putShort((to[i]*32768f).toInt().coerceIn(-32768,32767).toShort())
        out.flip()
    }
}
