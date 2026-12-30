package freewave.app

import Output
import Track
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.mediarouter.media.MediaRouteSelector
import androidx.mediarouter.media.MediaRouter
import com.google.android.gms.cast.CastMediaControlIntent
import com.google.android.gms.cast.HlsSegmentFormat
import com.google.android.gms.cast.MediaInfo
import com.google.android.gms.cast.MediaLoadRequestData
import com.google.android.gms.cast.MediaMetadata
import com.google.android.gms.cast.MediaStatus
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.cast.framework.CastOptions
import com.google.android.gms.cast.framework.CastSession
import com.google.android.gms.cast.framework.OptionsProvider
import com.google.android.gms.cast.framework.SessionManagerListener
import com.google.android.gms.cast.framework.SessionProvider
import com.google.android.gms.common.images.WebImage
import java.util.concurrent.Executors

private const val receiver=CastMediaControlIntent.DEFAULT_MEDIA_RECEIVER_APPLICATION_ID

/** Wskazany w manifeście. Używamy domyślnego odbiornika Google, więc telewizor nie potrzebuje naszej aplikacji. */
class CastOptionsProvider:OptionsProvider {
    override fun getCastOptions(context:Context):CastOptions=CastOptions.Builder().setReceiverApplicationId(receiver).build()
    override fun getAdditionalSessionProviders(context:Context):List<SessionProvider>?=null
}

/** Bez Usług Google Play nic się nie znajdzie, a przycisk telewizora po prostu się nie pojawi. */
fun MainActivity.findTelevisions(linked:()->Unit,left:(Double)->Unit,found:(Television)->Unit) {
    runCatching {
        CastContext.getSharedInstance(this,Executors.newSingleThreadExecutor()).addOnSuccessListener { context ->
            if(!isDestroyed) found(CastOutput(this,context,linked,left))
        }
    }
}

/** Granie na Chromecaście i telewizorach z Google Cast. */
class CastOutput(context:Context,private val cast:CastContext,private val linkedUp:()->Unit,private val left:(Double)->Unit):Television {
    private val router=MediaRouter.getInstance(context)
    private val selector=MediaRouteSelector.Builder().addControlCategory(CastMediaControlIntent.categoryForCast(receiver)).build()
    override var devices by mutableStateOf(emptyList<Output>())
        private set
    override var active by mutableStateOf("")
        private set
    private var session:CastSession?=null
    private val client get()=session?.remoteMediaClient
    private var last=0.0
    private var waiting=false
    private var broken=false
    override val linked get()=session!=null

    private val routes=object:MediaRouter.Callback() {
        override fun onRouteAdded(router:MediaRouter,route:MediaRouter.RouteInfo)=refresh()
        override fun onRouteRemoved(router:MediaRouter,route:MediaRouter.RouteInfo)=refresh()
        override fun onRouteChanged(router:MediaRouter,route:MediaRouter.RouteInfo)=refresh()
    }
    private fun refresh() {
        devices=router.routes.filter { !it.isDefault && it.isEnabled && it.matchesSelector(selector) }.map { Output(it.id,it.name) }
    }
    override fun open() {
        router.addCallback(selector,routes,MediaRouter.CALLBACK_FLAG_REQUEST_DISCOVERY or MediaRouter.CALLBACK_FLAG_PERFORM_ACTIVE_SCAN)
        refresh()
    }
    override fun close()=router.removeCallback(routes)
    override fun choose(device:Output?) {
        if(device==null) cast.sessionManager.endCurrentSession(true)
        else router.routes.firstOrNull { it.id==device.id }?.let { router.selectRoute(it) }
    }

    private val sessions=object:SessionManagerListener<CastSession> {
        private fun begin(value:CastSession) { session=value; active=value.castDevice?.friendlyName ?: "Telewizor"; linkedUp() }
        private fun end() { if(session==null) return; session=null; active=""; waiting=false; broken=false; left(last) }
        override fun onSessionStarted(session:CastSession,id:String)=begin(session)
        override fun onSessionResumed(session:CastSession,wasSuspended:Boolean)=begin(session)
        override fun onSessionEnded(session:CastSession,error:Int)=end()
        override fun onSessionSuspended(session:CastSession,reason:Int)=end()
        override fun onSessionStarting(session:CastSession) {}
        override fun onSessionStartFailed(session:CastSession,error:Int) {}
        override fun onSessionEnding(session:CastSession) { last=time }
        override fun onSessionResuming(session:CastSession,id:String) {}
        override fun onSessionResumeFailed(session:CastSession,error:Int) {}
    }
    init { cast.sessionManager.addSessionManagerListener(sessions,CastSession::class.java) }
    override fun release() { close(); cast.sessionManager.removeSessionManagerListener(sessions,CastSession::class.java) }

    /** Telewizor sam pobiera dźwięk z sieci, dlatego pliki z telefonu tu nie zagrają. */
    override fun load(url:String,song:Track?,at:Double,play:Boolean) {
        last=at
        broken=!url.startsWith("https://")
        val remote=client
        if(broken || remote==null) { remote?.stop(); return }
        waiting=true
        val about=MediaMetadata(MediaMetadata.MEDIA_TYPE_MUSIC_TRACK).apply {
            putString(MediaMetadata.KEY_TITLE,song?.name.orEmpty())
            putString(MediaMetadata.KEY_ARTIST,song?.artist.orEmpty())
            if(song!=null && song.art.isNotEmpty()) addImage(WebImage(Uri.parse(song.art)))
        }
        // SoundCloud wysyła kawałki MP4, a pozostałe serwisy zwykły plik.
        val stream=".m3u8" in url
        val media=MediaInfo.Builder(url).setStreamType(MediaInfo.STREAM_TYPE_BUFFERED).setContentType(if(stream) "application/x-mpegurl" else "audio/mpeg").setMetadata(about)
            .apply { if(stream) setHlsSegmentFormat(HlsSegmentFormat.FMP4) }.build()
        remote.load(MediaLoadRequestData.Builder().setMediaInfo(media).setAutoplay(play).setCurrentTime((at*1000).toLong()).build())
            .setResultCallback { result -> waiting=false; if(!result.status.isSuccess) broken=true }
    }
    override fun toggle() { client?.togglePlayback() }
    override fun stop() { client?.stop() }
    override fun seek(seconds:Double) { client?.seek(com.google.android.gms.cast.MediaSeekOptions.Builder().setPosition((seconds*1000).toLong()).build()) }
    override fun volume(level:Float) { runCatching { session?.volume=level.toDouble() } }
    private val idle get()=!waiting && client?.playerState==MediaStatus.PLAYER_STATE_IDLE
    override val playing get()=client?.isPlaying==true
    override val loading get()=!broken && (waiting || client?.isBuffering==true)
    override val ended get()=idle && client?.idleReason==MediaStatus.IDLE_REASON_FINISHED
    override val failed get()=broken || idle && client?.idleReason==MediaStatus.IDLE_REASON_ERROR
    override val time:Double get()=client?.approximateStreamPosition?.let { it/1000.0 }?.also { if(it>0) last=it } ?: 0.0
    override val duration get()=(client?.streamDuration ?: 0L).coerceAtLeast(0L)/1000.0
}
