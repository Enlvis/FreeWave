import java.awt.Desktop
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Windows pobiera instalator w tle i sam się podmienia. Mac i Linux otwierają pobieranie w przeglądarce, bo tam instaluje system. */
class DesktopUpdater(private val quit:()->Unit):Updater {
    override val build=System.getProperty("freewave.build")?.toIntOrNull() ?: 0
    override val kind=if(windows) "windows" else if(!mac) "linux" else if(System.getProperty("os.arch")=="aarch64") "mac-apple-silicon" else "mac-intel"
    override val quiet=windows
    private val setup=File(System.getProperty("java.io.tmpdir"),"FreeWave-aktualizacja.exe")

    override suspend fun prepare(release:Release,progress:(Float)->Unit):Boolean {
        if(!windows) return true
        return withContext(Dispatchers.IO) {
            runCatching {
                val link=URI(release.url).toURL().openConnection() as HttpURLConnection
                link.connectTimeout=15000; link.readTimeout=30000
                val total=link.contentLengthLong
                val hash=MessageDigest.getInstance("SHA-256")
                var done=0L
                link.inputStream.use { input -> setup.outputStream().use { out ->
                    val part=ByteArray(65536)
                    while(true) {
                        val n=input.read(part)
                        if(n<0) break
                        out.write(part,0,n); hash.update(part,0,n); done+=n
                        if(total>0) progress((done.toFloat()/total).coerceAtMost(1f))
                    }
                } }
                // Uszkodzonego albo podmienionego pliku nie uruchamiamy.
                hash.digest().joinToString("") { "%02x".format(it) }.equals(release.sha,true).also { if(!it) setup.delete() }
            }.getOrDefault(false)
        }
    }
    override fun install(release:Release) {
        if(!windows) { runCatching { Desktop.getDesktop().browse(URI(release.url)) }; return }
        if(runCatching { ProcessBuilder(setup.path,"/SILENT","/SUPPRESSMSGBOXES","/NORESTART","/RELAUNCH=yes").start() }.isSuccess) quit()
    }
}
