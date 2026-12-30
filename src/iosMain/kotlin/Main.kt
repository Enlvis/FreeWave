import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.window.ComposeUIViewController
import kotlinx.cinterop.*
import platform.Foundation.*
import platform.posix.memcpy
import androidx.compose.ui.viewinterop.UIKitView
import platform.CoreGraphics.CGRectMake
import platform.UIKit.UIApplication
import platform.WebKit.*
import platform.MediaPlayer.*
import platform.UIKit.UIApplicationState
import platform.UIKit.UIImage
import androidx.compose.ui.graphics.asSkiaBitmap
import platform.darwin.NSObject

interface AppleAudio {
    fun volume(level:Float)
    fun choose()
    fun showPage(address:String)
    /** Okno logowania SoundCloud. Kończy się wywołaniem [AppleBridge.loggedIn]. */
    fun showLogin(close:String)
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
    fun putImage(name:String,data:NSData)
    fun saveFile(name:String,text:String)
    fun openFile()
    /** Pusta lista wyłącza korektor. */
    fun equalize(gains:List<Float>)
    /** Dźwięk przestrzenny w słuchawkach. [depth] to siła: 0, 1 albo 2. */
    fun surround(on:Boolean,depth:Int)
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

@OptIn(ExperimentalForeignApi::class)
private fun ByteArray.toData():NSData=if(isEmpty()) NSData() else usePinned { NSData.create(bytes=it.addressOf(0),length=size.toULong()) }

private fun decode(data:NSData):ImageBitmap=skiaImage(data.toBytes())

/** Logo YouTube i linki w filmie otwierają się poza aplikacją. */
private class TubeLinks:NSObject(),WKUIDelegateProtocol {
    override fun webView(webView:WKWebView,createWebViewWithConfiguration:WKWebViewConfiguration,forNavigationAction:WKNavigationAction,windowFeatures:WKWindowFeatures):WKWebView? {
        forNavigationAction.request.URL?.takeIf { it.scheme=="https" }?.let { UIApplication.sharedApplication.openURL(it,emptyMap<Any?,Any>(),null) }
        return null
    }
}
/** Widok trzyma delegata słabo, więc musi go trzymać aplikacja. */
private val tubeLinks=TubeLinks()
/** Jeden widok YouTube na całe życie aplikacji, żeby film nie zaczynał się od nowa przy zmianie ekranu. */
@OptIn(ExperimentalForeignApi::class)
private val film by lazy {
    val rules=WKWebViewConfiguration()
    rules.allowsInlineMediaPlayback=true
    rules.mediaTypesRequiringUserActionForPlayback=WKAudiovisualMediaTypeNone
    val site="https://"+(NSBundle.mainBundle.bundleIdentifier ?: "app.freewave.music").lowercase()
    WKWebView(CGRectMake(0.0,0.0,200.0,200.0),rules).apply {
        scrollView.scrollEnabled=false
        UIDelegate=tubeLinks
        loadHTMLString(Tube.page(site),NSURL.URLWithString("$site/"))
    }
}

/** Ekran blokady, Centrum sterowania i słuchawki. */
@OptIn(ExperimentalForeignApi::class)
private object AppleRemote:Remote {
    override var press:(Press)->Unit={}
    private var shown:Card?=null
    private var picture:MPMediaItemArtwork?=null
    private var ready=false
    private fun connect() {
        ready=true
        val center=MPRemoteCommandCenter.sharedCommandCenter()
        fun on(command:MPRemoteCommand,action:Press) { command.addTargetWithHandler { press(action); MPRemoteCommandHandlerStatusSuccess } }
        on(center.playCommand,Press.Play); on(center.pauseCommand,Press.Pause); on(center.togglePlayPauseCommand,Press.Toggle)
        on(center.nextTrackCommand,Press.Next); on(center.previousTrackCommand,Press.Previous)
        center.changePlaybackPositionCommand.addTargetWithHandler { event ->
            (event as? MPChangePlaybackPositionCommandEvent)?.let { press(Press.Seek(it.positionTime)) }
            MPRemoteCommandHandlerStatusSuccess
        }
    }
    override fun show(card:Card?) {
        val center=MPNowPlayingInfoCenter.defaultCenter()
        if(card==null) { if(shown!=null) { shown=null; picture=null; center.nowPlayingInfo=null }; return }
        if(!ready) connect()
        val old=shown
        if(old!=null && old.title==card.title && old.artist==card.artist && old.art===card.art && old.total==card.total && old.playing==card.playing && kotlin.math.abs(old.time-card.time)<5) return
        if(old?.art!==card.art) picture=card.art?.let(::artwork)
        shown=card
        val info=mutableMapOf<Any?,Any?>(MPMediaItemPropertyTitle to card.title,MPMediaItemPropertyArtist to card.artist,MPMediaItemPropertyAlbumTitle to card.album,
            MPMediaItemPropertyPlaybackDuration to card.total,MPNowPlayingInfoPropertyElapsedPlaybackTime to card.time,MPNowPlayingInfoPropertyPlaybackRate to if(card.playing) 1.0 else 0.0)
        picture?.let { info[MPMediaItemPropertyArtwork]=it }
        center.nowPlayingInfo=info
    }
    private fun artwork(image:ImageBitmap):MPMediaItemArtwork? {
        val bytes=org.jetbrains.skia.Image.makeFromBitmap(image.asSkiaBitmap()).encodeToData()?.bytes ?: return null
        val picture=UIImage.imageWithData(bytes.toData()) ?: return null
        return MPMediaItemArtwork(boundsSize=picture.size) { _ -> picture }
    }
}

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
    override fun imageFile(name:String):ByteArray?=native.image(name)?.toBytes()
    override fun putImage(name:String,data:ByteArray)=native.putImage(name,data.toData())
    private var saving:((Boolean)->Unit)?=null
    override fun saveFile(name:String,text:String,done:(Boolean)->Unit) { saving=done; native.saveFile(name,text) }
    fun saved(ok:Boolean) { saving?.invoke(ok); saving=null }
    override val canLogin=true
    private var entering:((String)->Unit)?=null
    override fun login(done:(String)->Unit) { entering=done; native.showLogin(t("Zamknij")) }
    /** Sprawdza ciasteczko ze strony logowania. Prawda znaczy, że to sesja i okno można zamknąć. */
    fun loggedIn(cookie:String):Boolean {
        val token=cloudToken(cookie)
        if(token.isEmpty()) return false
        entering?.invoke(token); entering=null
        return true
    }
    private var opening:((Picked)->Unit)?=null
    override fun openFile(done:(Picked)->Unit) { opening=done; native.openFile() }
    fun opened(name:String,data:NSData?) { opening?.invoke(Picked(name,data?.takeIf { it.length<=FileLimit.toULong() }?.toBytes())); opening=null }
    override val tunable=true
    override fun equalize(gains:List<Float>)=native.equalize(gains)
    // Na głośniki przez AirPlay i HDMI nagrania 5.1 idą same, bez naszego udziału.
    override val stages=listOf(Rig.Headphones)
    override fun surround(space:Space?)=native.surround(space!=null,space?.depth ?: 1)
    override fun start(url:String)=native.start(url)
    override fun volume(level:Float)=native.volume(level)
    override fun toggle()=native.toggle()
    override fun stop()=native.stop()
    override fun seek(seconds:Double)=native.seek(seconds)
    override fun decode(data:ByteArray):ImageBitmap?=skiaImage(data)
    override val away get()=UIApplication.sharedApplication.applicationState==UIApplicationState.UIApplicationStateBackground
    override val tube:Tube? by lazy { Tube({ modifier -> UIKitView(factory={ film },modifier=modifier) }) { code,done -> film.evaluateJavaScript(code) { answer,_ -> done(answer as? String ?: "") } } }
    override val loading get()=native.loading
    override val playing get()=native.playing
    override val ended get()=native.ended
    override val failed get()=native.failed
    override val time get()=native.time
    override val duration get()=native.duration
    fun controller()=ComposeUIViewController { App(this@AppleBridge,AppleStore,embed=native::showPage,glass=::skiaGlass,updater=AppleUpdater,remote=AppleRemote) }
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
