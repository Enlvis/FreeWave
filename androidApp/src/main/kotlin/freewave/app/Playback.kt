package freewave.app

import t
import Card
import Press
import Remote
import android.app.*
import android.content.*
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.compose.ui.graphics.asAndroidBitmap
import kotlin.math.abs

private const val note=1
private const val channel="playback"
/** Po takim czasie pauzy powiadomienie znika, a system może uśpić aplikację. */
private const val patience=20*60*1000L

/** Trzyma aplikację przy życiu, gdy gra w tle. Treść powiadomienia i polecenia obsługuje [LockScreen]. */
class PlaybackService:Service() {
    /** Zatrzymanie usługi, która nie zdążyła pokazać powiadomienia, zamyka całą aplikację. Dlatego wtedy kończy się sama. */
    companion object { var alive=false; private set }
    override fun onDestroy() { alive=false; super.onDestroy() }
    override fun onBind(intent:Intent?):IBinder?=null
    override fun onStartCommand(intent:Intent?,flags:Int,id:Int):Int {
        val screen=LockScreen.current
        // System wymaga powiadomienia po każdym uruchomieniu usługi, nawet gdy zaraz się kończy.
        val notice=screen?.notice() ?: Notification.Builder(this,channel(this)).setSmallIcon(R.drawable.logo).build()
        if(Build.VERSION.SDK_INT>=29) startForeground(note,notice,ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK) else startForeground(note,notice)
        alive=true
        if(screen==null || !screen.wanted) { stopSelf(); return START_NOT_STICKY }
        when(intent?.action) {
            "toggle" -> screen.press(Press.Toggle)
            "next" -> screen.press(Press.Next)
            "previous" -> screen.press(Press.Previous)
        }
        return START_NOT_STICKY
    }
    override fun onTaskRemoved(intent:Intent?) { LockScreen.current?.close(); stopSelf() }
}
private fun channel(context:Context):String {
    context.getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(channel,t("Odtwarzanie"),NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) })
    return channel
}

/** Ekran blokady, powiadomienie i słuchawki. Pilnuje też, żeby telefon nie zasnął w trakcie muzyki i żeby ustąpić rozmowie. */
class LockScreen(private val context:Context):Remote {
    companion object { var current:LockScreen?=null; private set }
    override var press:(Press)->Unit={}
    private val session=MediaSession(context,"FreeWave").apply {
        setCallback(object:MediaSession.Callback() {
            override fun onPlay()=press(Press.Play)
            override fun onPause()=press(Press.Pause)
            override fun onStop()=press(Press.Pause)
            override fun onSkipToNext()=press(Press.Next)
            override fun onSkipToPrevious()=press(Press.Previous)
            override fun onSeekTo(position:Long)=press(Press.Seek(position/1000.0))
        })
    }
    private var shown:Card?=null
    private var shownAt=0L
    private var running=false
    val wanted get()=shown!=null
    private var pausedAt=0L
    init { current=this }

    override fun show(card:Card?) {
        if(card==null) { if(shown!=null) hide(); return }
        val old=shown
        val now=SystemClock.elapsedRealtime()
        val busy=card.playing || card.loading
        if(busy) pausedAt=0 else if(pausedAt==0L) pausedAt=now
        hold(busy && card.output.isEmpty())
        // Bez muzyki od początku nie ma czego pokazywać, a po długiej pauzie nie ma już po co.
        if(!busy && (old==null || now-pausedAt>patience)) { if(old!=null) hide(); return }
        val same=old!=null && old.title==card.title && old.artist==card.artist && old.art===card.art && old.total==card.total
        val expected=if(old?.playing==true) old.time+(now-shownAt)/1000.0 else old?.time ?: 0.0
        if(same && old!!.playing==card.playing && old.loading==card.loading && abs(expected-card.time)<1.5 && running) return
        shown=card; shownAt=now
        if(!same) session.setMetadata(MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE,card.title)
            .putString(MediaMetadata.METADATA_KEY_ARTIST,card.artist)
            .putString(MediaMetadata.METADATA_KEY_ALBUM,card.album)
            .putLong(MediaMetadata.METADATA_KEY_DURATION,if(card.total>0) (card.total*1000).toLong() else -1)
            .apply { card.art?.let { putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART,it.asAndroidBitmap()) } }.build())
        val state=when { card.loading -> PlaybackState.STATE_BUFFERING; card.playing -> PlaybackState.STATE_PLAYING; else -> PlaybackState.STATE_PAUSED }
        session.setPlaybackState(PlaybackState.Builder()
            .setActions(PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS or PlaybackState.ACTION_SEEK_TO)
            .setState(state,(card.time*1000).toLong(),if(card.playing) 1f else 0f).build())
        session.isActive=true
        if(!running) running=runCatching { context.startForegroundService(Intent(context,PlaybackService::class.java)) }.isSuccess
        else context.getSystemService(NotificationManager::class.java).notify(note,notice())
    }

    fun notice():Notification {
        val card=shown
        fun act(icon:Int,label:String,name:String)=Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(context,icon),label,
            PendingIntent.getService(context,name.hashCode(),Intent(context,PlaybackService::class.java).setAction(name),PendingIntent.FLAG_IMMUTABLE)).build()
        val open=PendingIntent.getActivity(context,0,Intent(context,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_IMMUTABLE)
        val on=card?.playing==true || card?.loading==true
        return Notification.Builder(context,channel(context)).setSmallIcon(R.drawable.logo)
            .setContentTitle(card?.title ?: "FreeWave").setContentText(card?.artist.orEmpty()).setLargeIcon(card?.art?.asAndroidBitmap())
            .setContentIntent(open).setVisibility(Notification.VISIBILITY_PUBLIC).setOngoing(on).setShowWhen(false).setCategory(Notification.CATEGORY_TRANSPORT)
            .addAction(act(android.R.drawable.ic_media_previous,t("Poprzedni"),"previous"))
            .addAction(act(if(on) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,if(on) t("Pauza") else t("Odtwórz"),"toggle"))
            .addAction(act(android.R.drawable.ic_media_next,t("Następny"),"next"))
            .setStyle(Notification.MediaStyle().setMediaSession(session.sessionToken).setShowActionsInCompactView(0,1,2)).build()
    }
    private fun hide() {
        shown=null; running=false; hold(false)
        session.isActive=false
        if(PlaybackService.alive) context.stopService(Intent(context,PlaybackService::class.java))
    }
    fun close() { hide(); session.release(); if(current===this) current=null }

    private val sound=context.getSystemService(AudioManager::class.java)
    private val awake=context.getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"FreeWave:music").apply { setReferenceCounted(false) }
    @Suppress("DEPRECATION")
    private val wifi=context.applicationContext.getSystemService(WifiManager::class.java).createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF,"FreeWave:music").apply { setReferenceCounted(false) }
    private var held=false
    /** Pauza z powodu rozmowy. Po niej muzyka wraca sama. */
    private var waiting=false
    private val focus=AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
        .setOnAudioFocusChangeListener { change ->
            when(change) {
                AudioManager.AUDIOFOCUS_LOSS -> { waiting=false; press(Press.Pause) }
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> if(held) { waiting=true; press(Press.Pause) }
                AudioManager.AUDIOFOCUS_GAIN -> if(waiting) { waiting=false; press(Press.Play) }
            }
        }.build()
    /** Po wyjęciu słuchawek muzyka nie może nagle zagrać z głośnika. */
    private val unplugged=object:BroadcastReceiver() { override fun onReceive(c:Context,intent:Intent) { press(Press.Pause) } }
    private fun hold(on:Boolean) {
        if(on==held) return
        held=on
        if(on) {
            waiting=false
            awake.acquire(); wifi.acquire()
            sound.requestAudioFocus(focus)
            context.registerReceiver(unplugged,IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY))
        } else {
            awake.release(); wifi.release()
            if(!waiting) sound.abandonAudioFocusRequest(focus)
            runCatching { context.unregisterReceiver(unplugged) }
        }
    }
}
