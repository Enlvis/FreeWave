# Polityka prywatności FreeWave

## W skrócie

FreeWave nie ma własnych serwerów, reklam ani statystyk. Twórcy aplikacji nie dostają Twoich danych.

## Co zostaje na urządzeniu

Lista utworów, ulubione, playlisty, wgrane okładki, historia odtwarzania, pobrane teksty, wybrany język, ustawienia korektora, klucz Jamendo, adres serwera Invidious oraz, jeśli się zalogujesz, sesja SoundCloud i nazwa konta. Okno dodawania muzyki czyta listę plików tylko po to, żeby ją pokazać. Na telefonie usuniesz je, odinstalowując aplikację, a na komputerze, kasując folder .freewave w swoim katalogu domowym.

## Kopia zapasowa i import

Kopię zapasową zapisujesz sam, w wybranym miejscu, a aplikacja nigdzie jej nie wysyła. Są w niej wszystkie dane z poprzedniego punktu, także historia i klucz Jamendo, ale bez sesji SoundCloud. Mimo to nie udostępniaj jej publicznie. Przy imporcie playlisty tytuły i artyści, których nie ma w Twojej bibliotece, trafiają jako wyszukiwania do SoundCloud, Audius i, jeśli podasz jego klucz, do Jamendo. Opis filmu z linku YouTube pobieramy z YouTube.

## Muzyka z sieci

Start pobiera listę popularnych utworów z Audius. Gdy szukasz, wpisana fraza trafia do SoundCloud, Audius, Internet Archive i Jamendo, jeśli podasz jego klucz. Serwisy, z których grasz lub oglądasz okładki, widzą też Twój adres IP.

## Polecane

Aplikacja uczy się na urządzeniu, które gatunki i artystów lubisz. Nigdzie nie wysyła tej historii. Do Audius trafiają tylko pytania o popularne utwory z tych gatunków i o tych artystów, a do SoundCloud pytanie o utwory podobne do granego z tego serwisu. Naukę wyczyścisz w Ustawieniach.

## Konto SoundCloud

Logowanie nie jest potrzebne do słuchania. Jeśli się zalogujesz, hasło wpisujesz na stronie SoundCloud i FreeWave go nie widzi. Aplikacja zapisuje na urządzeniu ciasteczko sesji oauth_token i wysyła je tylko do api-v2.soundcloud.com, żeby pobrać nazwę konta, polubione i playlisty. Niczego na koncie nie zmienia. Wylogowanie w Ustawieniach kasuje sesję z urządzenia, a pobrane utwory i playlisty zostają.

## Pokoje

Pokój łączy urządzenia przez publiczne przekaźniki Nostr, które nie należą do FreeWave. Imię, tytuły i polecenia są zaszyfrowane kodem pokoju, więc przekaźnik ich nie odczyta. Widzi Twój adres IP i to, że łączysz się z jakimś pokojem. Osoby z kodem widzą Twoje imię i to, co gra. Wiadomości nie są zapisywane.

## Teksty utworów

Gdy otworzysz widok tekstu, a na telewizorze odtwarzacz, aplikacja wysyła tytuł i artystę do lrclib.net. Serwis widzi też Twój adres IP.

## YouTube, Spotify i Invidious

Linki YouTube, a także linki SoundCloud, których nie da się dodać do kolejki, grają w odtwarzaczach tych serwisów. Mogą one pokazywać reklamy i używać plików cookie. Odtwarzacz YouTube działa na YouTube API Services, według warunków youtube.com/t/terms i polityki policies.google.com/privacy. Linki do Spotify i YouTube otwierają te serwisy. Jeśli podasz serwer Invidious, dostanie on wyszukiwane frazy i Twój adres IP.

## Telewizory

Lista telewizorów Chromecast pochodzi z Usług Google Play, które szukają ich w Twojej sieci Wi-Fi i działają na zasadach Google. Do wybranego telewizora trafia adres utworu, tytuł, artysta i okładka. Na iPhonie robi to AirPlay.

## Discord

Na komputerze aplikacja przekazuje uruchomionemu Discordowi tytuł, artystę, album i okładkę utworu oraz liczbę osób w pokoju, a bez muzyki samą informację, że FreeWave jest włączony. Discord pokazuje to w Twoim statusie. Wyłączysz to w Ustawieniach. Bez Discorda nic nie jest wysyłane.

## Aktualizacje

Po uruchomieniu aplikacja sprawdza na GitHubie, czy jest nowa wersja, i stamtąd ją pobiera. GitHub widzi wtedy Twój adres IP.

## Uprawnienia

Aplikacja korzysta z internetu. Na Androidzie prosi o dostęp do muzyki, gdy otwierasz okno dodawania, i trzyma usługę odtwarzania, żeby grać w tle. Zdjęcia otwiera tylko te, które sam wybierzesz.

## Kontakt

Pytania i zgłoszenia: github.com/Enlvis/FreeWave/issues. Nie wklejaj tam tokenów. Stan na 30 grudnia 2026.
