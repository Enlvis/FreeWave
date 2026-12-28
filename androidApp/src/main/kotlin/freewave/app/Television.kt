package freewave.app

import Outputs
import Track

/** Granie na innym urządzeniu. Wersja na telefony robi to przez Chromecast, a wersja na telewizory tego nie potrzebuje. */
interface Television:Outputs {
    val linked:Boolean
    val playing:Boolean
    val loading:Boolean
    val ended:Boolean
    val failed:Boolean
    val time:Double
    val duration:Double
    fun load(url:String,song:Track?,at:Double,play:Boolean)
    fun toggle()
    fun stop()
    fun seek(seconds:Double)
    fun volume(level:Float)
    fun release()
}
