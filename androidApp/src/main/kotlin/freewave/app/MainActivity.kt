package freewave.app

import App
import Audio
import Store
import Track
import trackOf
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
    override val loading get()=player!=null && !ready && !failed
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
        setContent { App(this@MainActivity,store,embed={ page ->
            if(playing) player?.pause()
            startActivity(Intent(this@MainActivity,WebPlayerActivity::class.java).putExtra("page",page))
        },blur=Build.VERSION.SDK_INT>=31,glass=glass) { active,back -> BackHandler(active,back) } }
    }
    override fun pick(add:(List<Track>)->Unit) { addFiles=add; chooser.launch(arrayOf("audio/*")) }
    private var player:MediaPlayer?=null
    private var gain=1f
    override fun volume(level:Float) { gain=level; if(ready) player?.setVolume(level,level) }
    private var ready=false
    override var failed=false
    override var ended=false
    override val playing get()=ready && player?.isPlaying==true
    override val time get()=if(ready) player!!.currentPosition/1000.0 else 0.0
    override val duration get()=if(ready) player!!.duration/1000.0 else 0.0
    override fun start(url:String) {
        ready=false
        failed=false
        ended=false
        player?.release()
        val p=MediaPlayer()
        player=p
        try {
            p.setDataSource(this,Uri.parse(url))
            p.setOnErrorListener { _,_,_ -> failed=true; ready=false; true }
            p.setOnPreparedListener { ready=true; it.setVolume(gain,gain); it.start() }
            p.setOnCompletionListener { ended=true }
            p.prepareAsync()
        } catch(_:Exception) { failed=true }
    }
    override fun toggle() { if(ready) { if(playing) player?.pause() else player?.start() } }
    override fun seek(seconds:Double) { if(ready) { ended=false; player?.seekTo((seconds*1000).toInt()) } }
    override fun stop() { ready=false; ended=false; player?.release(); player=null }
    override fun onDestroy() { ready=false; player?.release(); super.onDestroy() }
}
