import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.window.ComposeUIViewController
import kotlinx.cinterop.*
import platform.Foundation.*
import platform.posix.memcpy

interface AppleAudio {
    fun volume(level:Float)
    fun choose()
    fun showPage(address:String)
    /** Systemowe okno wyboru głośników i telewizorów AirPlay. */
    fun showRoutes()
    val route:String
    fun start(url:String)
    fun toggle()
    fun stop()
    fun seek(seconds:Double)
    fun cover(url:String):NSData?
    fun chooseImage()
    fun image(name:String):NSData?
    fun dropImage(name:String)
    val loading:Boolean
    val playing:Boolean
    val ended:Boolean
    val failed:Boolean
    val time:Double
    val duration:Double
}

private object AppleStore:Store {
    private const val key="library"
    override fun read()=NSUserDefaults.standardUserDefaults.stringForKey(key)
    override fun write(value:String) { NSUserDefaults.standardUserDefaults.setObject(value,key) }
}

@OptIn(ExperimentalForeignApi::class)
private fun NSData.toBytes():ByteArray {
    val size=length.toInt()
    val source=bytes
    val target=ByteArray(size)
    if(size>0 && source!=null) target.usePinned { memcpy(it.addressOf(0),source,length) }
    return target
}

private fun decode(data:NSData):ImageBitmap=skiaImage(data.toBytes())

class AppleBridge(private val native:AppleAudio):Audio {
    override val outputs=object:Outputs {
        override val devices=emptyList<Output>()
        override val active get()=native.route
        override val system=true
        override fun open()=native.showRoutes()
    }
    private var callback:((List<Track>)->Unit)?=null
    override fun pick(add:(List<Track>)->Unit) { callback=add; native.choose() }
    fun imported(name:String,url:String,title:String?,artist:String?,album:String?) { callback?.invoke(listOf(trackOf(name,url,title,artist,album))) }
    override fun cover(url:String):ImageBitmap?=native.cover(url)?.let(::decode)
    private var picture:((String)->Unit)?=null
    override fun pickImage(done:(String)->Unit) { picture=done; native.chooseImage() }
    fun imageChosen(name:String) { picture?.invoke(name); picture=null }
    override fun image(name:String):ImageBitmap?=native.image(name)?.let(::decode)
    override fun dropImage(name:String)=native.dropImage(name)
    override fun start(url:String)=native.start(url)
    override fun volume(level:Float)=native.volume(level)
    override fun toggle()=native.toggle()
    override fun stop()=native.stop()
    override fun seek(seconds:Double)=native.seek(seconds)
    override fun decode(data:ByteArray):ImageBitmap?=skiaImage(data)
    override val loading get()=native.loading
    override val playing get()=native.playing
    override val ended get()=native.ended
    override val failed get()=native.failed
    override val time get()=native.time
    override val duration get()=native.duration
    fun controller()=ComposeUIViewController { App(this@AppleBridge,AppleStore,embed=native::showPage,glass=::skiaGlass,updater=AppleUpdater) }
}

/** iPhone nie pozwala aplikacji zainstalować samej siebie, więc otwieramy stronę wydania. */
private object AppleUpdater:Updater {
    override val build=(platform.Foundation.NSBundle.mainBundle.objectForInfoDictionaryKey("CFBundleVersion") as? String)?.toIntOrNull() ?: 0
    override val kind="ios"
    override fun install(release:Release) {
        val url=platform.Foundation.NSURL.URLWithString("https://github.com/Enlvis/FreeWave/releases/latest") ?: return
        platform.UIKit.UIApplication.sharedApplication.openURL(url,emptyMap<Any?,Any>(),null)
    }
}
