import { english } from './lang'

type Part = [title: string, text: string]
// Wersja dokumentów z Legal.kt dla przeglądarki. Zmieniaj je razem.
const privacyPolish: Part[] = [
  ["W skrócie", "FreeWave nie ma własnych serwerów, reklam ani statystyk. Twórcy aplikacji nie dostają Twoich danych."],
  ["Co zostaje na urządzeniu", "Dodane pliki z muzyką i ich okładki, lista utworów, ulubione, playlisty, historia odtwarzania, pobrane teksty, wybrany język, imię w pokoju, klucz Jamendo i adres serwera Invidious. Leżą w pamięci przeglądarki i nigdzie nie są wysyłane. Usuniesz je, odinstalowując aplikację albo czyszcząc dane tej strony w ustawieniach przeglądarki."],
  ["Muzyka z sieci", "Start pobiera listę popularnych utworów z Audius. Gdy szukasz, wpisana fraza trafia do Audius, Internet Archive i Jamendo, jeśli podasz jego klucz. Serwisy, z których grasz lub oglądasz okładki, widzą też Twój adres IP."],
  ["Polecane", "Aplikacja uczy się na urządzeniu, które gatunki i artystów lubisz. Nigdzie nie wysyła tej historii. Do Audius trafiają tylko pytania o popularne utwory z tych gatunków i o tych artystów. Naukę wyczyścisz w Ustawieniach."],
  ["SoundCloud", "Wklejony oauth_token trafia wyłącznie do SoundCloud, żeby sprawdzić konto. Strona nie zapisuje go, a nazwę konta pamięta do wylogowania lub zamknięcia."],
  ["Pokoje", "Pokój łączy urządzenia przez publiczne przekaźniki Nostr, które nie należą do FreeWave. Imię, tytuły i polecenia są zaszyfrowane kodem pokoju, więc przekaźnik ich nie odczyta. Widzi Twój adres IP i to, że łączysz się z jakimś pokojem. Osoby z kodem widzą Twoje imię i to, co gra. Wiadomości nie są zapisywane."],
  ["Teksty utworów", "Gdy otworzysz widok tekstu, aplikacja wysyła tytuł i artystę do lrclib.net. Serwis widzi też Twój adres IP."],
  ["YouTube, Spotify i Invidious", "Linki YouTube i SoundCloud grają w odtwarzaczach tych serwisów, które mogą pokazywać reklamy i używać plików cookie. Odtwarzacz YouTube działa na YouTube API Services, według warunków youtube.com/t/terms i polityki policies.google.com/privacy. Linki do Spotify i YouTube otwierają te serwisy. Jeśli podasz serwer Invidious, dostanie on wyszukiwane frazy i Twój adres IP."],
  ["Telewizory", "Telewizorów szuka przeglądarka: Safari przez AirPlay, a Chrome przez Chromecast. Do wybranego telewizora trafia adres utworu."],
  ["Hosting", "Stronę wysyła GitHub Pages. Przy otwieraniu i sprawdzaniu aktualizacji GitHub widzi Twój adres IP i zapisuje go ze względów bezpieczeństwa, według docs.github.com/site-policy/privacy-policies. FreeWave nie używa plików cookie."],
  ["Uprawnienia", "Aplikacja korzysta z internetu i otwiera tylko te pliki i zdjęcia, które sam wybierzesz. Może poprosić przeglądarkę, żeby nie kasowała Twojej muzyki, gdy brakuje miejsca."],
  ["Kontakt", "Pytania i zgłoszenia: github.com/Enlvis/FreeWave/issues. Nie wklejaj tam tokenów. Stan na 29 grudnia 2026."],
]
const termsPolish: Part[] = [
  ["Czym jest FreeWave", "To darmowy odtwarzacz muzyki o otwartym kodzie na licencji GNU GPL 3.0 z wyjątkiem dla Google Cast. Pełny tekst jest na github.com/Enlvis/FreeWave. Wersja beta może zawierać błędy."],
  ["Twoja muzyka", "Dodawaj tylko pliki i okładki, z których możesz legalnie korzystać. Utwory z Audius, Internet Archive i Jamendo należą do ich twórców i mają własne licencje. FreeWave ich nie przechowuje i nie daje do nich praw."],
  ["Inne serwisy", "Audius, Internet Archive, Jamendo, YouTube, Spotify, SoundCloud, LRCLIB i Invidious to niezależne usługi z własnymi regulaminami. FreeWave nie jest z nimi powiązany."],
  ["Token SoundCloud", "Używaj wyłącznie tokena ze swojego konta i nikomu go nie przekazuj."],
  ["Odpowiedzialność", "Aplikacja jest udostępniana bez gwarancji, w zakresie dozwolonym przez prawo. Nie ogranicza to praw, które przysługują Ci jako konsumentowi."],
  ["Kontakt", "github.com/Enlvis/FreeWave/issues. Stan na 29 grudnia 2026."],
]
const privacyEnglish: Part[] = [
  ["In short", "FreeWave has no servers of its own, no ads and no analytics. The people who make it don't receive your data."],
  ["What stays on your device", "The music files you add and their covers, your songs, favorites, playlists, listening history, downloaded lyrics, chosen language, room name, Jamendo key and Invidious server address. They stay in the browser's storage and are never sent anywhere. You remove them by uninstalling the app or clearing this site's data in your browser's settings."],
  ["Online music", "Home downloads a list of popular songs from Audius. When you search, your query goes to Audius, Internet Archive and, if you add its key, Jamendo. Services you play from or load covers from also see your IP address."],
  ["Recommendations", "The app learns on your device which genres and artists you like. It never sends that history anywhere. Audius only receives requests for popular songs in those genres and by those artists. You can clear what it learned in Settings."],
  ["SoundCloud", "The oauth_token you paste goes only to SoundCloud, to check your account. The site does not save it, and it remembers the account name until you sign out or close it."],
  ["Rooms", "A room connects devices through public Nostr relays that don't belong to FreeWave. Names, titles and commands are encrypted with the room code, so a relay can't read them. It sees your IP address and that you are connected to some room. People with the code see your name and what is playing. Messages are not stored."],
  ["Lyrics", "When you open lyrics, the app sends the title and artist to lrclib.net. The service also sees your IP address."],
  ["YouTube, Spotify and Invidious", "YouTube and SoundCloud links play in those services' own players, which may show ads and use cookies. The YouTube player uses YouTube API Services, under youtube.com/t/terms and policies.google.com/privacy. Spotify and YouTube links open those services. If you add an Invidious server, it receives your searches and IP address."],
  ["TVs", "Your browser looks for TVs: Safari through AirPlay and Chrome through Chromecast. The TV you choose receives the song's address."],
  ["Hosting", "GitHub Pages serves this site. When you open it or check for updates, GitHub sees your IP address and logs it for security, under docs.github.com/site-policy/privacy-policies. FreeWave uses no cookies."],
  ["Permissions", "The app uses the internet and opens only the files and pictures you choose. It may ask the browser not to delete your music when storage runs low."],
  ["Contact", "Questions and reports: github.com/Enlvis/FreeWave/issues. Don't paste tokens there. As of December 29, 2026."],
]
const termsEnglish: Part[] = [
  ["What FreeWave is", "It's a free, open-source music player under the GNU GPL 3.0 with an exception for Google Cast. The full text is at github.com/Enlvis/FreeWave. The beta may have bugs."],
  ["Your music", "Add only files and covers you may legally use. Songs from Audius, Internet Archive and Jamendo belong to their creators and have their own licenses. FreeWave doesn't store them or give you rights to them."],
  ["Other services", "Audius, Internet Archive, Jamendo, YouTube, Spotify, SoundCloud, LRCLIB and Invidious are independent services with their own terms. FreeWave isn't affiliated with them."],
  ["SoundCloud token", "Use only the token from your own account and never share it."],
  ["Liability", "The app is provided without warranty, to the extent the law allows. This doesn't limit your rights as a consumer."],
  ["Contact", "github.com/Enlvis/FreeWave/issues. As of December 29, 2026."],
]

export const privacy = () => (english.value ? privacyEnglish : privacyPolish)
export const terms = () => (english.value ? termsEnglish : termsPolish)
