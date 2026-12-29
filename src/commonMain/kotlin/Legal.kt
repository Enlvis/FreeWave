import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*

internal const val AppVersion="0.2-beta"

/** Te same dokumenty są w PRIVACY.md i TERMS.md. Zmieniaj je razem. */
internal val PrivacyText get()=if(english) PrivacyEnglish else PrivacyPolish
internal val TermsText get()=if(english) TermsEnglish else TermsPolish

private val PrivacyPolish=listOf(
    "W skrócie" to "FreeWave nie ma własnych serwerów, reklam ani statystyk. Twórcy aplikacji nie dostają Twoich danych.",
    "Co zostaje na urządzeniu" to "Lista utworów, ulubione, playlisty, wgrane okładki, historia odtwarzania, pobrane teksty, wybrany język, klucz Jamendo i adres serwera Invidious. Okno dodawania muzyki czyta listę plików tylko po to, żeby ją pokazać. Na telefonie usuniesz je, odinstalowując aplikację, a na komputerze, kasując folder .freewave w swoim katalogu domowym.",
    "Muzyka z sieci" to "Start pobiera listę popularnych utworów z Audius. Gdy szukasz, wpisana fraza trafia do Audius, Internet Archive i Jamendo, jeśli podasz jego klucz. Serwisy, z których grasz lub oglądasz okładki, widzą też Twój adres IP.",
    "Polecane" to "Aplikacja uczy się na urządzeniu, które gatunki i artystów lubisz. Nigdzie nie wysyła tej historii. Do Audius trafiają tylko pytania o popularne utwory z tych gatunków i o tych artystów. Naukę wyczyścisz w Ustawieniach.",
    "SoundCloud" to "Wklejony oauth_token trafia wyłącznie do SoundCloud, żeby sprawdzić konto. Aplikacja trzyma go w pamięci i zapomina po wylogowaniu lub zamknięciu.",
    "Teksty utworów" to "Gdy otworzysz widok tekstu, a na telewizorze odtwarzacz, aplikacja wysyła tytuł i artystę do lrclib.net. Serwis widzi też Twój adres IP.",
    "YouTube, Spotify i Invidious" to "Linki YouTube i SoundCloud grają w odtwarzaczach tych serwisów, które mogą pokazywać reklamy i używać plików cookie. Odtwarzacz YouTube działa na YouTube API Services, według warunków youtube.com/t/terms i polityki policies.google.com/privacy. Linki do Spotify i YouTube otwierają te serwisy. Jeśli podasz serwer Invidious, dostanie on wyszukiwane frazy i Twój adres IP.",
    "Telewizory" to "Lista telewizorów Chromecast pochodzi z Usług Google Play, które szukają ich w Twojej sieci Wi-Fi i działają na zasadach Google. Do wybranego telewizora trafia adres utworu, tytuł, artysta i okładka. Na iPhonie robi to AirPlay.",
    "Discord" to "Na komputerze aplikacja przekazuje uruchomionemu Discordowi tytuł, artystę, album i okładkę granego utworu, a Discord pokazuje je w Twoim statusie. Wyłączysz to w Ustawieniach. Bez Discorda nic nie jest wysyłane.",
    "Aktualizacje" to "Po uruchomieniu aplikacja sprawdza na GitHubie, czy jest nowa wersja, i stamtąd ją pobiera. GitHub widzi wtedy Twój adres IP.",
    "Uprawnienia" to "Aplikacja otwiera tylko te pliki i zdjęcia, które sam wybierzesz, oraz korzysta z internetu.",
    "Kontakt" to "Pytania i zgłoszenia: github.com/Enlvis/FreeWave/issues. Nie wklejaj tam tokenów. Stan na 28 grudnia 2026.")
private val TermsPolish=listOf(
    "Czym jest FreeWave" to "To darmowy odtwarzacz muzyki o otwartym kodzie na licencji MIT. Wersja beta może zawierać błędy.",
    "Twoja muzyka" to "Dodawaj tylko pliki i okładki, z których możesz legalnie korzystać. Utwory z Audius, Internet Archive i Jamendo należą do ich twórców i mają własne licencje. FreeWave ich nie przechowuje i nie daje do nich praw.",
    "Inne serwisy" to "Audius, Internet Archive, Jamendo, YouTube, Spotify, SoundCloud, LRCLIB i Invidious to niezależne usługi z własnymi regulaminami. FreeWave nie jest z nimi powiązany.",
    "Token SoundCloud" to "Używaj wyłącznie tokena ze swojego konta i nikomu go nie przekazuj.",
    "Odpowiedzialność" to "Aplikacja jest udostępniana bez gwarancji, w zakresie dozwolonym przez prawo. Nie ogranicza to praw, które przysługują Ci jako konsumentowi.",
    "Kontakt" to "github.com/Enlvis/FreeWave/issues. Stan na 28 grudnia 2026.")

private val PrivacyEnglish=listOf(
    "In short" to "FreeWave has no servers of its own, no ads and no analytics. The people who make it don't receive your data.",
    "What stays on your device" to "Your songs, favorites, playlists, uploaded covers, listening history, downloaded lyrics, chosen language, Jamendo key and Invidious server address. The add music window reads the list of files only to show it to you. On a phone you remove them by uninstalling the app, and on a computer by deleting the .freewave folder in your home directory.",
    "Online music" to "Home downloads a list of popular songs from Audius. When you search, your query goes to Audius, Internet Archive and, if you add its key, Jamendo. Services you play from or load covers from also see your IP address.",
    "Recommendations" to "The app learns on your device which genres and artists you like. It never sends that history anywhere. Audius only receives requests for popular songs in those genres and by those artists. You can clear what it learned in Settings.",
    "SoundCloud" to "The oauth_token you paste goes only to SoundCloud, to check your account. The app keeps it in memory and forgets it when you sign out or close the app.",
    "Lyrics" to "When you open lyrics, or the player on a TV, the app sends the title and artist to lrclib.net. The service also sees your IP address.",
    "YouTube, Spotify and Invidious" to "YouTube and SoundCloud links play in those services' own players, which may show ads and use cookies. The YouTube player uses YouTube API Services, under youtube.com/t/terms and policies.google.com/privacy. Spotify and YouTube links open those services. If you add an Invidious server, it receives your searches and IP address.",
    "TVs" to "The list of Chromecast TVs comes from Google Play services, which look for them on your Wi-Fi under Google's terms. The TV you choose receives the song's address, title, artist and cover. On iPhone, AirPlay does this.",
    "Discord" to "On a computer the app gives the running Discord app the title, artist, album and cover of the current song, and Discord shows them in your status. You can turn this off in Settings. Without Discord nothing is sent.",
    "Updates" to "When it starts, the app checks GitHub for a new version and downloads it from there. GitHub sees your IP address when it does.",
    "Permissions" to "The app opens only the files and pictures you choose, and uses the internet.",
    "Contact" to "Questions and reports: github.com/Enlvis/FreeWave/issues. Don't paste tokens there. As of December 28, 2026.")
private val TermsEnglish=listOf(
    "What FreeWave is" to "It's a free, open-source music player under the MIT license. The beta may have bugs.",
    "Your music" to "Add only files and covers you may legally use. Songs from Audius, Internet Archive and Jamendo belong to their creators and have their own licenses. FreeWave doesn't store them or give you rights to them.",
    "Other services" to "Audius, Internet Archive, Jamendo, YouTube, Spotify, SoundCloud, LRCLIB and Invidious are independent services with their own terms. FreeWave isn't affiliated with them.",
    "SoundCloud token" to "Use only the token from your own account and never share it.",
    "Liability" to "The app is provided without warranty, to the extent the law allows. This doesn't limit your rights as a consumer.",
    "Contact" to "github.com/Enlvis/FreeWave/issues. As of December 28, 2026.")

@Composable
internal fun Reading(title:String,parts:List<Pair<String,String>>,back:()->Unit) = Screen(title,back) {
    items(parts.size) { i ->
        Column(Modifier.padding(horizontal=20.dp).padding(bottom=20.dp)) {
            Text(parts[i].first,fontWeight=FontWeight.Bold,fontSize=18.sp)
            Text(parts[i].second,Modifier.padding(top=5.dp),color=Tone.muted,fontSize=16.sp,lineHeight=23.sp)
        }
    }
}
