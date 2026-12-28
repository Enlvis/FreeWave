package freewave.app

import Release
import Updater
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageInstaller
import android.widget.Toast
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import t

/** Pobiera APK z wydania na GitHubie i oddaje go systemowemu instalatorowi. O zgodę zawsze pyta Android. */
class AppUpdater(private val screen:MainActivity):Updater {
    override val build=BuildConfig.VERSION_CODE
    override val kind=if(BuildConfig.FLAVOR=="tv") "tv" else "android"
    private val installer=screen.packageManager.packageInstaller
    private var session=0

    override suspend fun prepare(release:Release,progress:(Float)->Unit)=withContext(Dispatchers.IO) {
        runCatching {
            session=installer.createSession(PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL))
            val hash=MessageDigest.getInstance("SHA-256")
            installer.openSession(session).use { open ->
                val link=URL(release.url).openConnection() as HttpURLConnection
                link.connectTimeout=15000; link.readTimeout=30000
                val total=link.contentLengthLong
                var done=0L
                link.inputStream.use { input -> open.openWrite("FreeWave.apk",0,total).use { out ->
                    val part=ByteArray(65536)
                    while(true) {
                        val n=input.read(part)
                        if(n<0) break
                        out.write(part,0,n); hash.update(part,0,n); done+=n
                        if(total>0) progress((done.toFloat()/total).coerceAtMost(1f))
                    }
                    open.fsync(out)
                } }
            }
            hash.digest().joinToString("") { "%02x".format(it) }.equals(release.sha,true).also { if(!it) installer.abandonSession(session) }
        }.getOrDefault(false)
    }
    override fun install(release:Release) {
        val back=PendingIntent.getActivity(screen,1,Intent(screen,MainActivity::class.java).setAction(action),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
        runCatching { installer.openSession(session).use { it.commit(back.intentSender) } }
    }
    /** Odpowiedź systemu: prośba o potwierdzenie albo powód odmowy. */
    @Suppress("DEPRECATION")
    fun answer(intent:Intent) {
        if(intent.action!=action) return
        when(intent.getIntExtra(PackageInstaller.EXTRA_STATUS,PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)?.let(screen::startActivity)
            PackageInstaller.STATUS_SUCCESS,PackageInstaller.STATUS_FAILURE_ABORTED -> {}
            else -> Toast.makeText(screen,t("Nie udało się zainstalować. Pobierz nową wersję z GitHuba"),Toast.LENGTH_LONG).show()
        }
    }
    private companion object { const val action="freewave.app.UPDATE" }
}
