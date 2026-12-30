import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*

internal const val AppVersion="0.3-beta"

/** Te same dokumenty są w PRIVACY.md i TERMS.md. Zmieniaj je razem. */
internal val PrivacyText get()=if(english) PrivacyEnglish else PrivacyPolish
internal val TermsText get()=if(english) TermsEnglish else TermsPolish

private val PrivacyPolish=listOf(
    "W skrócie" to "FreeWave nie ma własnych serwerów, reklam ani statystyk. Twórcy aplikacji nie dostają Twoich danych.",
    "Co zostaje na urządzeniu" to "Lista utworów, ulubione, playlisty, wgrane okładki, historia odtwarzania, pobrane teksty, wybrany język, ustawienia korektora, klucz Jamendo, adres serwera Invidious oraz, jeśli się zalogujesz, sesja SoundCloud i nazwa konta. Okno dodawania muzyki czyta listę plików tylko po to, żeby ją pokazać. Na telefonie usuniesz je, odinstalowując aplikację, a na komputerze, kasując folder .freewave w swoim katalogu domowym.",
    "Kopia zapasowa i import" to "Kopię zapasową zapisujesz sam, w wybranym miejscu, a aplikacja nigdzie jej nie wysyła. Są w niej wszystkie dane z poprzedniego punktu, także historia i klucz Jamendo, ale bez sesji SoundCloud. Mimo to nie udostępniaj jej publicznie. Przy imporcie playlisty tytuły i artyści, których nie ma w Twojej bibliotece, trafiają jako wyszukiwania do SoundCloud, Audius i, jeśli podasz jego klucz, do Jamendo. Opis filmu z linku YouTube pobieramy z YouTube.",
    "Muzyka z sieci" to "Start pobiera listę popularnych utworów z Audius. Gdy szukasz, wpisana fraza trafia do SoundCloud, Audius, Internet Archive i Jamendo, jeśli podasz jego klucz. Serwisy, z których grasz lub oglądasz okładki, widzą też Twój adres IP.",
    "Polecane" to "Aplikacja uczy się na urządzeniu, które gatunki i artystów lubisz. Nigdzie nie wysyła tej historii. Do Audius trafiają tylko pytania o popularne utwory z tych gatunków i o tych artystów, a do SoundCloud pytanie o utwory podobne do granego z tego serwisu. Naukę wyczyścisz w Ustawieniach.",
    "Konto SoundCloud" to "Logowanie nie jest potrzebne do słuchania. Jeśli się zalogujesz, hasło wpisujesz na stronie SoundCloud i FreeWave go nie widzi. Aplikacja zapisuje na urządzeniu ciasteczko sesji oauth_token i wysyła je tylko do api-v2.soundcloud.com, żeby pobrać nazwę konta, polubione i playlisty. Niczego na koncie nie zmienia. Wylogowanie w Ustawieniach kasuje sesję z urządzenia, a pobrane utwory i playlisty zostają. Wszystkie sesje zakończysz w ustawieniach konta na soundcloud.com.",
    "Pokoje" to "Pokój łączy urządzenia przez publiczne przekaźniki Nostr, które nie należą do FreeWave. Imię, tytuły i polecenia są zaszyfrowane kodem pokoju, więc przekaźnik ich nie odczyta. Widzi Twój adres IP i to, że łączysz się z jakimś pokojem. Osoby z kodem widzą Twoje imię i to, co gra. Wiadomości nie są zapisywane.",
    "Teksty utworów" to "Gdy otworzysz widok tekstu, a na telewizorze odtwarzacz, aplikacja wysyła tytuł i artystę do lrclib.net. Serwis widzi też Twój adres IP.",
    "YouTube, Spotify i Invidious" to "Linki YouTube, a także linki SoundCloud, których nie da się dodać do kolejki, grają w odtwarzaczach tych serwisów. Mogą one pokazywać reklamy i używać plików cookie. Odtwarzacz YouTube działa na YouTube API Services, według warunków youtube.com/t/terms i polityki policies.google.com/privacy. Linki do Spotify i YouTube otwierają te serwisy. Jeśli podasz serwer Invidious, dostanie on wyszukiwane frazy i Twój adres IP.",
    "Telewizory" to "Lista telewizorów Chromecast pochodzi z Usług Google Play, które szukają ich w Twojej sieci Wi-Fi i działają na zasadach Google. Do wybranego telewizora trafia adres utworu, tytuł, artysta i okładka. Na iPhonie robi to AirPlay.",
    "Discord" to "Na komputerze aplikacja przekazuje uruchomionemu Discordowi tytuł, artystę, album i okładkę utworu oraz liczbę osób w pokoju, a bez muzyki samą informację, że FreeWave jest włączony. Discord pokazuje to w Twoim statusie. Wyłączysz to w Ustawieniach. Bez Discorda nic nie jest wysyłane.",
    "Aktualizacje" to "Po uruchomieniu aplikacja sprawdza na GitHubie, czy jest nowa wersja, i stamtąd ją pobiera. GitHub widzi wtedy Twój adres IP.",
    "Uprawnienia" to "Aplikacja korzysta z internetu. Na Androidzie prosi o dostęp do muzyki, gdy otwierasz okno dodawania, i trzyma usługę odtwarzania, żeby grać w tle. Zdjęcia otwiera tylko te, które sam wybierzesz.",
    "Kontakt" to "Pytania i zgłoszenia: github.com/Enlvis/FreeWave/issues. Nie wklejaj tam tokenów. Stan na 30 grudnia 2026.")
private val TermsPolish=listOf(
    "Czym jest FreeWave" to "To darmowy odtwarzacz muzyki o otwartym kodzie na licencji GNU GPL 3.0 z wyjątkiem dla Google Cast. Pełny tekst jest na github.com/Enlvis/FreeWave. Wersja beta może zawierać błędy.",
    "Twoja muzyka" to "Dodawaj tylko pliki i okładki, z których możesz legalnie korzystać. Utwory z SoundCloud, Audius, Internet Archive i Jamendo należą do ich twórców i mają własne licencje. FreeWave ich nie przechowuje i nie daje do nich praw.",
    "Inne serwisy" to "Audius, Internet Archive, Jamendo, YouTube, Spotify, SoundCloud, LRCLIB i Invidious to niezależne usługi z własnymi regulaminami. FreeWave nie jest z nimi powiązany. Z SoundCloud łączy się bez jego oficjalnego API, więc ta część może przestać działać.",
    "Odpowiedzialność" to "Aplikacja jest udostępniana bez gwarancji, w zakresie dozwolonym przez prawo. Nie ogranicza to praw, które przysługują Ci jako konsumentowi.",
    "Kontakt" to "github.com/Enlvis/FreeWave/issues. Stan na 30 grudnia 2026.")

private val PrivacyEnglish=listOf(
    "In short" to "FreeWave has no servers of its own, no ads and no analytics. The people who make it don't receive your data.",
    "What stays on your device" to "Your songs, favorites, playlists, uploaded covers, listening history, downloaded lyrics, chosen language, equalizer settings, Jamendo key, Invidious server address and, if you sign in, your SoundCloud session and account name. The add music window reads the list of files only to show it to you. On a phone you remove them by uninstalling the app, and on a computer by deleting the .freewave folder in your home directory.",
    "Backup and import" to "You save the backup yourself, wherever you choose, and the app never sends it anywhere. It holds everything from the previous section, including your history and Jamendo key, but not your SoundCloud session. Still, don't share it publicly. When you import a playlist, titles and artists that aren't in your library go to SoundCloud and Audius as searches and, if you add its key, to Jamendo. Details of videos from YouTube links come from YouTube.",
    "Online music" to "Home downloads a list of popular songs from Audius. When you search, your query goes to SoundCloud, Audius, Internet Archive and, if you add its key, Jamendo. Services you play from or load covers from also see your IP address.",
    "Recommendations" to "The app learns on your device which genres and artists you like. It never sends that history anywhere. Audius only receives requests for popular songs in those genres and by those artists, and SoundCloud receives a request for songs similar to one you play from it. You can clear what it learned in Settings.",
    "SoundCloud account" to "You don't need to sign in to listen. If you do, you type your password on SoundCloud's own page and FreeWave doesn't see it. The app keeps the oauth_token session cookie on your device and sends it only to api-v2.soundcloud.com, to get your account name, likes and playlists. It changes nothing in your account. Signing out in Settings deletes the session from the device, while songs and playlists you already have stay. You can end all sessions in your account settings at soundcloud.com.",
    "Rooms" to "A room connects devices through public Nostr relays that don't belong to FreeWave. Names, titles and commands are encrypted with the room code, so a relay can't read them. It sees your IP address and that you are connected to some room. People with the code see your name and what is playing. Messages are not stored.",
    "Lyrics" to "When you open lyrics, or the player on a TV, the app sends the title and artist to lrclib.net. The service also sees your IP address.",
    "YouTube, Spotify and Invidious" to "YouTube links, and SoundCloud links that can't join the queue, play in those services' own players, which may show ads and use cookies. The YouTube player uses YouTube API Services, under youtube.com/t/terms and policies.google.com/privacy. Spotify and YouTube links open those services. If you add an Invidious server, it receives your searches and IP address.",
    "TVs" to "The list of Chromecast TVs comes from Google Play services, which look for them on your Wi-Fi under Google's terms. The TV you choose receives the song's address, title, artist and cover. On iPhone, AirPlay does this.",
    "Discord" to "On a computer the app gives the running Discord app the title, artist, album and cover of the song and the number of people in the room, or just that FreeWave is open when no music plays. Discord shows this in your status. You can turn this off in Settings. Without Discord nothing is sent.",
    "Updates" to "When it starts, the app checks GitHub for a new version and downloads it from there. GitHub sees your IP address when it does.",
    "Permissions" to "The app uses the internet. On Android it asks for access to your music when you open the add music window, and keeps a playback service so it can play in the background. It opens only the pictures you choose.",
    "Contact" to "Questions and reports: github.com/Enlvis/FreeWave/issues. Don't paste tokens there. As of December 30, 2026.")
private val TermsEnglish=listOf(
    "What FreeWave is" to "It's a free, open-source music player under the GNU GPL 3.0 with an exception for Google Cast. The full text is at github.com/Enlvis/FreeWave. The beta may have bugs.",
    "Your music" to "Add only files and covers you may legally use. Songs from SoundCloud, Audius, Internet Archive and Jamendo belong to their creators and have their own licenses. FreeWave doesn't store them or give you rights to them.",
    "Other services" to "Audius, Internet Archive, Jamendo, YouTube, Spotify, SoundCloud, LRCLIB and Invidious are independent services with their own terms. FreeWave isn't affiliated with them. It connects to SoundCloud without the official API, so that part may stop working.",
    "Liability" to "The app is provided without warranty, to the extent the law allows. This doesn't limit your rights as a consumer.",
    "Contact" to "github.com/Enlvis/FreeWave/issues. As of December 30, 2026.")

@Composable
internal fun Reading(title:String,parts:List<Pair<String,String>>,back:()->Unit) = Screen(title,back) {
    items(parts.size) { i ->
        Column(Modifier.padding(horizontal=20.dp).padding(bottom=20.dp)) {
            Text(parts[i].first,fontWeight=FontWeight.Bold,fontSize=18.sp)
            Text(parts[i].second,Modifier.padding(top=5.dp),color=Tone.muted,fontSize=16.sp,lineHeight=23.sp)
        }
    }
}
