import androidx.compose.ui.window.ComposeUIViewController

interface AppleAudio {
    fun volume(level:Float)
    fun choose()
    fun showVideo(id:String)
    fun start(url:String)
    fun toggle()
    fun seek(seconds:Double)
    val playing:Boolean
    val ended:Boolean
    val failed:Boolean
    val time:Double
    val duration:Double
}

class AppleBridge(private val native:AppleAudio):Audio {
    private var callback:((List<Track>)->Unit)?=null
    override fun pick(add:(List<Track>)->Unit) { callback=add; native.choose() }
    fun imported(name:String,url:String) { callback?.invoke(listOf(Track(name,url))) }
    override fun start(url:String)=native.start(url)
    override fun volume(level:Float)=native.volume(level)
    override fun toggle()=native.toggle()
    override fun seek(seconds:Double)=native.seek(seconds)
    override val playing get()=native.playing
    override val ended get()=native.ended
    override val failed get()=native.failed
    override val time get()=native.time
    override val duration get()=native.duration
    fun controller()=ComposeUIViewController { App(this@AppleBridge,youtube=native::showVideo) }
}

