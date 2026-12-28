import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.*
import io.ktor.client.*
import io.ktor.client.plugins.*
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import kotlinx.coroutines.*
import kotlinx.serialization.json.*

class SoundCloudSession {
    private var token:String? = null
    var name by mutableStateOf<String?>(null)
        private set
    fun logout() { token=null; name=null }
    suspend fun login(value:String):String {
        val key=value.trim().removePrefix("oauth_token=").removePrefix("OAuth ").trim()
        if(key.isBlank() || key.any { it.isWhitespace() || it==';' || it.code !in 33..126 })
            return "Wklej tylko wartość oauth_token."
        val client=HttpClient { followRedirects=false; install(HttpTimeout) { requestTimeoutMillis=15000 } }
        return try {
            val result=client.get("https://api.soundcloud.com/me") {
                header(HttpHeaders.Authorization,"OAuth $key")
                accept(ContentType.Application.Json)
            }
            when(result.status.value) {
                200 -> {
                    val user=Json.parseToJsonElement(result.bodyAsText()).jsonObject["username"]?.jsonPrimitive?.contentOrNull
                    if(user.isNullOrBlank()) return "Brak nazwy użytkownika w odpowiedzi."
                    token=key
                    name=user
                    ""
                }
                401,403 -> "SoundCloud odrzucił token. Token sesji strony może nie działać w publicznym API."
                else -> "SoundCloud zwrócił błąd HTTP ${result.status.value}."
            }
        } catch(e:CancellationException) { throw e }
        catch(_:Exception) { "Nie udało się sprawdzić konta. Spróbuj ponownie." }
        finally { client.close() }
    }
}

@Composable
internal fun SoundCloudAccount(session:SoundCloudSession,host:String,changeHost:(String)->Unit,key:String,changeKey:(String)->Unit,open:(Kind)->Unit) {
    var input by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    val scope=rememberCoroutineScope()
    fun login() {
        if(busy || input.isBlank()) return
        val key=input
        input=""; busy=true; message=""
        scope.launch { try { message=session.login(key) } finally { busy=false } }
    }
    Column(Modifier.fillMaxWidth().padding(horizontal=20.dp),verticalArrangement=Arrangement.spacedBy(16.dp)) {
        Card("Działa od razu") {
            Text("Audius i Internet Archive grają bez konta i bez klucza. Linki z YouTube i SoundCloud wklej w zakładce Przeglądaj.",color=Tone.muted,fontSize=15.sp,lineHeight=21.sp)
        }
        Card("Jamendo") {
            Text("Muzyka na wolnych licencjach. Załóż darmową aplikację na devportal.jamendo.com i wklej jej Client ID.",color=Tone.muted,fontSize=15.sp,lineHeight=21.sp)
            Entry(key,changeKey,"Client ID")
            if(key.isNotEmpty()) Text(if(validKey(key)) "Zapisany. Wyniki pojawią się w wyszukiwarce." else "Client ID to same litery i cyfry.",color=if(validKey(key)) Tone.muted else Tone.accentSoft,fontSize=14.sp)
        }
        Card("Konto SoundCloud") {
            if(session.name!=null) {
                Text("Zalogowano jako ${session.name}")
                Pill("Wyloguj",null,false,Modifier.fillMaxWidth()) { session.logout() }
            } else {
                Text("Na razie tylko sprawdza konto, bo API SoundCloud daje aplikacjom 30-sekundowe fragmenty. Linki grają bez logowania. Token trafia tylko do SoundCloud i znika po zamknięciu aplikacji.",color=Tone.muted,fontSize=15.sp,lineHeight=21.sp)
                Entry(input,{input=it},"oauth_token",secret=true,submit=::login)
                Pill(if(busy) "Sprawdzam…" else "Zaloguj się",null,true,Modifier.fillMaxWidth(),!busy && input.isNotBlank(),::login)
                if(message.isNotEmpty()) Text(message,color=Tone.accentSoft,fontSize=15.sp,lineHeight=21.sp)
            }
        }
        Card("Wyniki z YouTube") {
            Text("Adres serwera Invidious włącza wyniki w zakładce Przeglądaj. Linki z YouTube działają bez niego.",color=Tone.muted,fontSize=15.sp,lineHeight=21.sp)
            Entry(host,changeHost,"https://adres-serwera")
            if(host.isNotBlank() && !validHost(host)) Text("Adres musi zaczynać się od https:// i nie może mieć ścieżki.",color=Tone.accentSoft,fontSize=14.sp)
        }
        Card("O aplikacji") {
            Text("FreeWave $AppVersion",color=Tone.muted,fontSize=15.sp)
            Pill("Polityka prywatności",Glyph.document,false,Modifier.fillMaxWidth()) { open(Kind.Privacy) }
            Pill("Regulamin",Glyph.document,false,Modifier.fillMaxWidth()) { open(Kind.Terms) }
        }
    }
}

@Composable
private fun Card(title:String,content:@Composable ColumnScope.()->Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Tone.raised).padding(20.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
        Text(title,fontWeight=FontWeight.Bold,fontSize=20.sp)
        content()
    }
}
