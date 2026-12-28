import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*

internal const val AppVersion="0.2-beta"

/** Te same dokumenty są w PRIVACY.md i TERMS.md. Zmieniaj je razem. */
internal val PrivacyText=listOf(
    "W skrócie" to "FreeWave nie ma własnych serwerów, reklam ani statystyk. Twórcy aplikacji nie dostają Twoich danych.",
    "Co zostaje na urządzeniu" to "Lista utworów, ulubione, playlisty, wgrane okładki, historia odtwarzania, pobrane teksty i adres serwera Invidious. Na telefonie usuniesz je, odinstalowując aplikację, a na komputerze, kasując folder .freewave w swoim katalogu domowym.",
    "Muzyka z sieci" to "Start pobiera listę popularnych utworów z Audius. Gdy szukasz, wpisana fraza trafia do Audius, Internet Archive i Jamendo, jeśli podasz jego klucz. Serwisy, z których grasz lub oglądasz okładki, widzą też Twój adres IP.",
    "SoundCloud" to "Wklejony oauth_token trafia wyłącznie do SoundCloud, żeby sprawdzić konto. Aplikacja trzyma go w pamięci i zapomina po wylogowaniu lub zamknięciu.",
    "Teksty utworów" to "Gdy otworzysz widok tekstu, a na telewizorze odtwarzacz, aplikacja wysyła tytuł i artystę do lrclib.net. Serwis widzi też Twój adres IP.",
    "YouTube, Spotify i Invidious" to "Linki YouTube i SoundCloud grają w odtwarzaczach tych serwisów, które mogą pokazywać reklamy i używać plików cookie. Linki do Spotify i YouTube otwierają te serwisy. Jeśli podasz serwer Invidious, dostanie on wyszukiwane frazy i Twój adres IP.",
    "Telewizory" to "Lista telewizorów Chromecast pochodzi z Usług Google Play, które szukają ich w Twojej sieci Wi-Fi i działają na zasadach Google. Do wybranego telewizora trafia adres utworu, tytuł, artysta i okładka. Na iPhonie robi to AirPlay.",
    "Uprawnienia" to "Aplikacja otwiera tylko te pliki i zdjęcia, które sam wybierzesz, oraz korzysta z internetu.",
    "Kontakt" to "Pytania i zgłoszenia: github.com/Enlvis/FreeWave/issues. Nie wklejaj tam tokenów. Stan na 28 grudnia 2026.")
internal val TermsText=listOf(
    "Czym jest FreeWave" to "To darmowy odtwarzacz muzyki o otwartym kodzie na licencji MIT. Wersja beta może zawierać błędy.",
    "Twoja muzyka" to "Dodawaj tylko pliki i okładki, z których możesz legalnie korzystać. Utwory z Audius, Internet Archive i Jamendo należą do ich twórców i mają własne licencje. FreeWave ich nie przechowuje i nie daje do nich praw.",
    "Inne serwisy" to "Audius, Internet Archive, Jamendo, YouTube, Spotify, SoundCloud, LRCLIB i Invidious to niezależne usługi z własnymi regulaminami. FreeWave nie jest z nimi powiązany.",
    "Token SoundCloud" to "Używaj wyłącznie tokena ze swojego konta i nikomu go nie przekazuj.",
    "Odpowiedzialność" to "Aplikacja jest udostępniana bez gwarancji, w zakresie dozwolonym przez prawo. Nie ogranicza to praw, które przysługują Ci jako konsumentowi.",
    "Kontakt" to "github.com/Enlvis/FreeWave/issues. Stan na 28 grudnia 2026.")

@Composable
internal fun Reading(title:String,parts:List<Pair<String,String>>,back:()->Unit) = Screen(title,back) {
    items(parts.size) { i ->
        Column(Modifier.padding(horizontal=20.dp).padding(bottom=20.dp)) {
            Text(parts[i].first,fontWeight=FontWeight.Bold,fontSize=18.sp)
            Text(parts[i].second,Modifier.padding(top=5.dp),color=Tone.muted,fontSize=16.sp,lineHeight=23.sp)
        }
    }
}
