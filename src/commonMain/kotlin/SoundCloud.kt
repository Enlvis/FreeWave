import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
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
fun SoundCloudAccount(session:SoundCloudSession,host:String,changeHost:(String)->Unit) {
    var input by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    val scope=rememberCoroutineScope()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical=24.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
        Text("Wyszukiwanie",style=MaterialTheme.typography.headlineSmall)
        OutlinedTextField(host,changeHost,Modifier.fillMaxWidth(),singleLine=true,label={Text("Serwer Invidious (HTTPS)")})
        Text("Opcjonalny. Linki YouTube działają bez serwera.",style=MaterialTheme.typography.bodyMedium)
        HorizontalDivider()
        Text("SoundCloud",style=MaterialTheme.typography.headlineSmall)
        if(session.name!=null) {
            Text("Zalogowano jako ${session.name}")
            OutlinedButton({session.logout()}) { Text("Wyloguj z FreeWave") }
        } else {
            Text("Wklej wartość oauth_token ze swojego konta. FreeWave wyśle ją tylko do SoundCloud i zachowa w pamięci na czas sesji.")
            OutlinedTextField(input,{input=it},Modifier.fillMaxWidth(),singleLine=true,enabled=!busy,label={Text("oauth_token")},visualTransformation=PasswordVisualTransformation())
            Button({
                val key=input
                input=""
                busy=true
                message=""
                scope.launch { try { message=session.login(key) } finally { busy=false } }
            },enabled=!busy && input.isNotBlank()) { Text(if(busy) "Sprawdzam…" else "Zaloguj się") }
            if(message.isNotEmpty()) Text(message,color=MaterialTheme.colorScheme.error)
        }
    }
}
