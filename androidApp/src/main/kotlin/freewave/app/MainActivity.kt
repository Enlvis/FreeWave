package freewave.app

import t
import App
import Audio
import Store
import Track
import Tube
import trackOf
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.content.pm.PackageManager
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
        val file=runCatching {
            contentResolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use { if(it.moveToFirst()) it.getString(0) else null }
        }.getOrNull()
        return tags(uri) {
            trackOf(file ?: "Audio",uri.toString(),
                it.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE),
                it.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST),
                it.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM))
        } ?: trackOf(file ?: "Audio",uri.toString())
    }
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
    private var player:MediaPlayer?=null
    private var gain=1f
    private var ready=false
    private var broken=false
    private var over=false
    private val here get()=ready && player?.isPlaying==true

    // Gdy wybrany jest telewizor, wszystkie polecenia idą do niego zamiast do telefonu.
    private var cast by mutableStateOf<Television?>(null)
    private val far get()=cast?.takeIf { it.linked }
    override val outputs get()=cast
    private var song:Track?=null
    private var address:String?=null
    override fun describe(song:Track) { this.song=song }

    override fun volume(level:Float) { gain=level; far?.volume(level) ?: run { if(ready) player?.setVolume(level,level) } }
    override val playing get()=far?.playing ?: here
    override val loading get()=far?.loading ?: (player!=null && !ready && !broken)
    override val failed get()=far?.failed ?: broken
    override val ended get()=far?.ended ?: over
    override val time get()=far?.time ?: if(ready) player!!.currentPosition/1000.0 else 0.0
    override val duration get()=far?.duration ?: if(ready) player!!.duration/1000.0 else 0.0
    override fun start(url:String) {
        address=url
        val tv=far
        if(tv!=null) { release(); tv.load(url,song,0.0,true) } else begin(url,0.0,true)
    }
    private fun release() { ready=false; broken=false; over=false; player?.release(); player=null }
    private fun begin(url:String,at:Double,play:Boolean) {
        release()
        val p=MediaPlayer()
        player=p
        try {
            p.setDataSource(this,Uri.parse(url))
            p.setOnErrorListener { _,_,_ -> if(player===p) { broken=true; ready=false }; true }
            p.setOnPreparedListener { ready=true; it.setVolume(gain,gain); if(at>0) it.seekTo((at*1000).toInt()); if(play) it.start() }
            p.setOnCompletionListener { if(player===p) over=true }
            p.prepareAsync()
        } catch(_:Exception) { broken=true }
    }
    override fun toggle() { far?.toggle() ?: run { if(ready) { if(here) player?.pause() else player?.start() } } }
    override fun seek(seconds:Double) { far?.seek(seconds) ?: run { if(ready) { over=false; player?.seekTo((seconds*1000).toInt()) } } }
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
        val at=if(ready) player!!.currentPosition/1000.0 else 0.0
        val play=here
        release()
        cast?.load(url,song,at,play)
    }
    private fun moveToPhone(at:Double) { address?.let { begin(it,at,false) } }
    override fun onDestroy() { screen?.close(); cast?.release(); release(); film?.destroy(); film=null; super.onDestroy() }
}
