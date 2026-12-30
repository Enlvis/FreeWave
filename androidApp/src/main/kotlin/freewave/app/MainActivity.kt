package freewave.app

import t
import App
import Audio
import FileLimit
import Picked
import Space
import Rig
import Store
import Track
import Tube
import gainAt
import trackOf
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.audiofx.Equalizer
import android.net.Uri
import android.os.Build
import android.content.pm.PackageManager
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import android.view.ViewGroup
import android.webkit.*
import androidx.compose.ui.viewinterop.AndroidView
import android.os.Bundle
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import kotlin.concurrent.thread

class MainActivity : ComponentActivity(), Audio {
    private var addFiles: ((List<Track>)->Unit)? = null
    private val chooser=registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { files ->
        val add=addFiles
        addFiles=null
        if(add!=null && files.isNotEmpty()) thread {
            val tracks=files.map(::describe)
            runOnUiThread { add(tracks) }
        }
    }
    private fun describe(uri:Uri):Track {
        // Bez trwałej zgody plik przestałby się otwierać po ponownym uruchomieniu aplikacji.
        runCatching { contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        val file=nameOf(uri)
        return tags(uri) {
            trackOf(file ?: "Audio",uri.toString(),
                it.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE),
                it.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST),
                it.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM))
        } ?: trackOf(file ?: "Audio",uri.toString())
    }
    private fun nameOf(uri:Uri):String?=runCatching {
        contentResolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use { if(it.moveToFirst()) it.getString(0) else null }
    }.getOrNull()

    private var saving:Pair<String,(Boolean)->Unit>?=null
    private val saver=registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val (text,done)=saving ?: return@registerForActivityResult
        saving=null
        if(uri!=null) thread {
            val ok=runCatching { contentResolver.openOutputStream(uri,"wt")!!.use { it.write(text.encodeToByteArray()) } }.isSuccess
            runOnUiThread { done(ok) }
        }
    }
    override fun saveFile(name:String,text:String,done:(Boolean)->Unit) { saving=text to done; runCatching { saver.launch(name) }.onFailure { saving=null; done(false) } }
    override val canLogin by lazy { BuildConfig.FLAVOR!="tv" && packageManager.hasSystemFeature(PackageManager.FEATURE_WEBVIEW) }
    private var entering:((String)->Unit)?=null
    private val entry=registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val done=entering
        entering=null
        result.data?.getStringExtra("token")?.let { done?.invoke(it) }
    }
    override fun login(done:(String)->Unit) { entering=done; entry.launch(Intent(this,CloudLoginActivity::class.java)) }
    private var opening:((Picked)->Unit)?=null
    private val opener=registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val done=opening
        opening=null
        if(done!=null && uri!=null) thread {
            val data=runCatching { contentResolver.openInputStream(uri)!!.use { input ->
                val all=ByteArrayOutputStream()
                val part=ByteArray(65536)
                while(true) { val n=input.read(part); if(n<0) break; all.write(part,0,n); check(all.size()<=FileLimit) }
                all.toByteArray()
            } }.getOrNull()
            val file=Picked(nameOf(uri).orEmpty(),data)
            runOnUiThread { done(file) }
        }
    }
    // Android różnie nazywa typy CSV i M3U, więc okno pokazuje wszystkie pliki.
    override fun openFile(done:(Picked)->Unit) { opening=done; runCatching { opener.launch(arrayOf("*/*")) }.onFailure { opening=null; Toast.makeText(this,t("To urządzenie nie ma wyboru plików"),Toast.LENGTH_LONG).show() } }

    private fun <T> tags(uri:Uri,read:(MediaMetadataRetriever)->T):T? {
        val source=MediaMetadataRetriever()
        return try { source.setDataSource(this,uri); read(source) } catch(_:Exception) { null } finally { runCatching { source.release() } }
    }
    override fun cover(url:String):ImageBitmap? {
        val data=tags(Uri.parse(url)) { it.embeddedPicture } ?: return null
        return shrink(data)?.asImageBitmap()
    }
    private fun shrink(data:ByteArray):Bitmap? {
        val size=BitmapFactory.Options().apply { inJustDecodeBounds=true }
        BitmapFactory.decodeByteArray(data,0,data.size,size)
        var step=1
        while(minOf(size.outWidth,size.outHeight)/(step*2)>=800) step*=2
        return BitmapFactory.decodeByteArray(data,0,data.size,BitmapFactory.Options().apply { inSampleSize=step })
    }
    private val pictures get()=File(filesDir,"covers").apply { mkdirs() }
    private var useImage: ((String)->Unit)? = null
    private val gallery=registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val done=useImage
        useImage=null
        if(done!=null && uri!=null) thread {
            val name="${UUID.randomUUID()}.jpg"
            val saved=runCatching {
                val picture=shrink(contentResolver.openInputStream(uri)!!.use { it.readBytes() })!!
                File(pictures,name).outputStream().use { picture.compress(Bitmap.CompressFormat.JPEG,88,it) }
            }.isSuccess
            if(saved) runOnUiThread { done(name) }
        }
    }
    override fun pickImage(done:(String)->Unit) { useImage=done; gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    override fun image(name:String):ImageBitmap?=BitmapFactory.decodeFile(File(pictures,name).path)?.asImageBitmap()
    override fun decode(data:ByteArray):ImageBitmap?=shrink(data)?.asImageBitmap()
    override fun dropImage(name:String) { File(pictures,name).delete() }
    override fun imageFile(name:String):ByteArray?=runCatching { File(pictures,name).readBytes() }.getOrNull()
    override fun putImage(name:String,data:ByteArray) { runCatching { File(pictures,name).writeBytes(data) } }
    override fun onCreate(state:Bundle?) {
        val bars=SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(bars,bars)
        super.onCreate(state)
        val saved=getSharedPreferences("freewave",MODE_PRIVATE)
        val store=object:Store {
            override fun read()=saved.getString("library",null)
            override fun write(value:String) { saved.edit().putString("library",value).apply() }
        }
        val glass=if(Build.VERSION.SDK_INT>=33) LiquidGlass()::effect else null
        val tv=BuildConfig.FLAVOR=="tv"
        findTelevisions(::moveToTelevision,::moveToPhone) { cast=it }
        val lock=LockScreen(this).also { screen=it }
        setContent {
            // Starszy Android zamyka aplikację przyciskiem Wstecz, a muzyka ma grać dalej.
            BackHandler(Build.VERSION.SDK_INT<31) { moveTaskToBack(true) }
            App(this@MainActivity,store,remote=lock,embed={ page ->
            if(playing) toggle()
            startActivity(Intent(this@MainActivity,WebPlayerActivity::class.java).putExtra("page",page))
        },blur=Build.VERSION.SDK_INT>=31,tv=tv,glass=glass,updater=updater) { active,back -> BackHandler(active,back) } }
    }
    private var allowed:((Boolean)->Unit)?=null
    private val permit=registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> allowed?.invoke(ok); allowed=null }
    override val files by lazy { PhoneFiles(this) { name,done -> allowed=done; permit.launch(name) } }
    override fun pick(add:(List<Track>)->Unit) { addFiles=add; 
        // Wiele telewizorów nie ma systemowego wyboru plików.
        runCatching { chooser.launch(arrayOf("audio/*")) }.onFailure { addFiles=null; Toast.makeText(this,t("To urządzenie nie ma wyboru plików"),Toast.LENGTH_LONG).show() }
    }
    private val updater by lazy { AppUpdater(this) }
    override fun onNewIntent(intent:Intent) { super.onNewIntent(intent); updater.answer(intent) }
    /** ExoPlayer z Media3, jak w MetroWave, bo systemowy MediaPlayer nie zna strumieni SoundCloud. */
    private val built=lazy {
        val outputs=object:DefaultRenderersFactory(this) {
            override fun buildAudioSink(context:Context,enableFloatOutput:Boolean,enableAudioTrackPlaybackParams:Boolean):AudioSink =
                DefaultAudioSink.Builder(context).setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams).setAudioProcessors(arrayOf(spatial)).build()
        }
        ExoPlayer.Builder(this,outputs).build().apply {
            if(sound>0) audioSessionId=sound
            // O ustępowanie rozmowom dba LockScreen.
            setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),false)
            addListener(object:Player.Listener {
                override fun onPlaybackStateChanged(state:Int) {
                    if(!loaded) return
                    if(state==Player.STATE_READY) ready=true
                    if(state==Player.STATE_ENDED) over=true
                }
                override fun onPlayerError(error:PlaybackException) { if(loaded) { broken=true; ready=false } }
            })
        }
    }
    private val player by built
    private var gain=1f
    /** Wszystkie utwory grają w jednej sesji, dzięki czemu wystarcza jeden korektor. */
    private val sound by lazy { getSystemService(AudioManager::class.java).generateAudioSessionId() }
    private var equalizer:Equalizer?=null
    override val tunable=true
    override fun equalize(gains:List<Float>) {
        runCatching {
            if(gains.isEmpty()) { equalizer?.enabled=false; return }
            val tool=equalizer ?: Equalizer(0,sound).also { equalizer=it }
            val (low,high)=tool.bandLevelRange
            for(band in 0 until tool.numberOfBands) {
                val level=(gainAt(gains,tool.getCenterFreq(band.toShort())/1000.0)*100).toInt().coerceIn(low.toInt(),high.toInt())
                tool.setBandLevel(band.toShort(),level.toShort())
            }
            tool.enabled=true
        }
    }
    private val spatial=SpaceProcessor()
    override val stages=Rig.entries.toList()
    override fun surround(space:Space?) {
        spatial.space=space
        val url=address
        if(url!=null && loaded && !broken && !over && !spatial.fits(space)) begin(url,player.currentPosition/1000.0,player.playWhenReady)
    }
    /** Telefon i słuchawki mają dwa kanały, a wzmacniacz pod HDMI lub USB mówi sam, ile ich ma. */
    override fun speakers(done:(Int)->Unit) {
        val wide=setOf(AudioDeviceInfo.TYPE_HDMI,AudioDeviceInfo.TYPE_HDMI_ARC,AudioDeviceInfo.TYPE_HDMI_EARC,AudioDeviceInfo.TYPE_USB_DEVICE,AudioDeviceInfo.TYPE_DOCK,AudioDeviceInfo.TYPE_LINE_DIGITAL)
        val found=getSystemService(AudioManager::class.java).getDevices(AudioManager.GET_DEVICES_OUTPUTS).filter { it.type in wide }
        done(if(found.isEmpty()) 2 else if(found.any { it.channelCounts.isEmpty() }) 0 else found.maxOf { it.channelCounts.max() })
    }
    /** Czy odtwarzacz ma utwór i czy zdążył go otworzyć. */
    private var loaded=false
    private var ready=false
    private var broken=false
    private var over=false
    private val here get()=ready && !over && player.playWhenReady

    // Gdy wybrany jest telewizor, wszystkie polecenia idą do niego zamiast do telefonu.
    private var cast by mutableStateOf<Television?>(null)
    private val far get()=cast?.takeIf { it.linked }
    override val outputs get()=cast
    private var song:Track?=null
    private var address:String?=null
    override fun describe(song:Track) { this.song=song }

    override fun volume(level:Float) { gain=level; far?.volume(level) ?: run { if(loaded) player.volume=level } }
    override val playing get()=far?.playing ?: here
    override val loading get()=far?.loading ?: (loaded && !ready && !broken)
    override val failed get()=far?.failed ?: broken
    override val ended get()=far?.ended ?: over
    override val time get()=far?.time ?: if(ready) player.currentPosition/1000.0 else 0.0
    override val duration get()=far?.duration ?: if(ready && player.duration!=C.TIME_UNSET) player.duration/1000.0 else 0.0
    override fun start(url:String) {
        address=url
        val tv=far
        if(tv!=null) { release(); tv.load(url,song,0.0,true) } else begin(url,0.0,true)
    }
    private fun release() { val busy=loaded; loaded=false; ready=false; broken=false; over=false; if(busy) { player.stop(); player.clearMediaItems() } }
    private fun begin(url:String,at:Double,play:Boolean) {
        release()
        loaded=true
        player.volume=gain
        player.setMediaItem(MediaItem.Builder().setUri(url).apply { if(".m3u8" in url) setMimeType(MimeTypes.APPLICATION_M3U8) }.build(),(at*1000).toLong())
        player.playWhenReady=play
        player.prepare()
    }
    override fun toggle() { far?.toggle() ?: run { if(ready) player.playWhenReady=!player.playWhenReady } }
    override fun seek(seconds:Double) { far?.seek(seconds) ?: run { if(ready) { over=false; player.seekTo((seconds*1000).toLong()) } } }
    override fun stop() { far?.stop(); address=null; release() }

    // Jeden widok YouTube na całe życie aplikacji, żeby film nie zaczynał się od nowa przy zmianie ekranu.
    private var film:WebView?=null
    private fun film():WebView=film ?: WebView(this).also { web ->
        film=web
        web.setBackgroundColor(android.graphics.Color.BLACK)
        web.settings.javaScriptEnabled=true
        web.settings.domStorageEnabled=true
        web.settings.allowFileAccess=false
        web.settings.allowContentAccess=false
        web.settings.mediaPlaybackRequiresUserGesture=false
        web.webChromeClient=WebChromeClient()
        web.webViewClient=object:WebViewClient() {
            // Logo YouTube i linki w filmie otwierają się poza aplikacją.
            override fun shouldOverrideUrlLoading(view:WebView,request:WebResourceRequest):Boolean {
                if(!request.isForMainFrame) return false
                if(request.url.scheme=="https") runCatching { startActivity(Intent(Intent.ACTION_VIEW,request.url)) }
                return true
            }
        }
        val site="https://$packageName"
        web.loadDataWithBaseURL("$site/",Tube.page(site),"text/html","utf-8",null)
    }
    override val tube:Tube? by lazy {
        if(BuildConfig.FLAVOR=="tv" || !packageManager.hasSystemFeature(PackageManager.FEATURE_WEBVIEW)) null
        else Tube({ modifier -> AndroidView(factory={ film().also { (it.parent as? ViewGroup)?.removeView(it) } },modifier=modifier) }) { code,done -> film().evaluateJavascript(code) { done(it.orEmpty()) } }
    }
    // YouTube nie może grać w tle.
    private var screen:LockScreen?=null
    private var hidden=false
    override val away get()=hidden
    override fun onStop() { hidden=true; if(film!=null) { tube?.let { if(it.playing) it.toggle() }; film?.onPause() }; super.onStop() }
    override fun onStart() { super.onStart(); hidden=false; film?.onResume() }

    private fun moveToTelevision() {
        val url=address ?: return
        val at=if(ready) player.currentPosition/1000.0 else 0.0
        val play=here
        release()
        cast?.load(url,song,at,play)
    }
    private fun moveToPhone(at:Double) { address?.let { begin(it,at,false) } }
    override fun onDestroy() { screen?.close(); cast?.release(); release(); if(built.isInitialized()) player.release(); runCatching { equalizer?.release() }; film?.destroy(); film=null; super.onDestroy() }
}
