package freewave.app

import App
import Audio
import Track
import android.media.MediaPlayer
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts

class MainActivity : ComponentActivity(), Audio {
    private var addFiles: ((List<Track>)->Unit)? = null
    private val chooser=registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { files ->
        addFiles?.invoke(files.map { uri ->
            val title=contentResolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use {
                if(it.moveToFirst()) it.getString(0) else null
            }
            Track(title ?: "Audio",uri.toString())
        })
        addFiles=null
    }
    override fun onCreate(state:Bundle?) {
        super.onCreate(state)
        setContent { App(this@MainActivity,youtube={ id ->
            if(playing) player?.pause()
            if(!ready) { player?.release(); player=null }
            ended=false
            startActivity(android.content.Intent(this@MainActivity,YouTubeActivity::class.java).putExtra("video",id))
        }) }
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
    override fun onDestroy() { ready=false; player?.release(); super.onDestroy() }
}

