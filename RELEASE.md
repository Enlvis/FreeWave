FreeWave 0.3.7 beta: Twoje pliki i muzyka z otwartych serwisów, na telefonie, tablecie, telewizorze i komputerze.

## Który plik pobrać

- **Telefon lub tablet z Androidem:** `FreeWave-0.3.7-beta-telefon-tablet.apk`
- **Telewizor z Android TV lub Google TV:** `FreeWave-0.3.7-beta-telewizor.apk`
- **iPhone lub iPad:** `FreeWave-0.3.7-beta-unsigned.ipa`
- **Windows 10 lub 11:** `FreeWave-0.3.7-beta-windows.exe`
- **Mac z procesorem Apple:** `FreeWave-0.3.7-beta-mac-apple-silicon.dmg`
- **Mac z procesorem Intel:** `FreeWave-0.3.7-beta-mac-intel.dmg`
- **Ubuntu i Debian:** `FreeWave-0.3.7-beta-linux.deb`
- **Inny Linux:** `FreeWave-0.3.7-beta-linux.tar.gz`

## Nowe w 0.3.7 beta

- Dźwięk przestrzenny w Ustawieniach i w menu odtwarzacza: w zwykłych słuchawkach albo na głośnikach 5.1 i 7.1. Nagrania 5.1 i 7.1 grają tak, jak je zmiksowano
- Status w Discordzie ma stały tytuł FreeWave, a pod nim nazwę piosenki i artystę

## Nowe w 0.3.6 beta

- Baner na Starcie płynnie przenika się z następnym, przewija się sam co 5 sekund i zapętla
- Na komputerze strony wybrane z menu bocznego (Ulubione, Utwory, Albumy i inne) nie mają już strzałki cofania

## Nowe od 0.3 beta

- SoundCloud w wyszukiwarce, razem z albumami. Działa bez konta
- Utwory z SoundCloud grają w zwykłej kolejce, na playlistach, w pokojach i w tle
- Wklejony link do utworu, playlisty lub profilu z SoundCloud dodasz do kolejki
- Logowanie do SoundCloud w Ustawieniach. Polubione i playlisty z konta trafiają do Biblioteki
- „Graj podobne” i granie po końcu kolejki dobierają utwory z SoundCloud, gdy gra coś stamtąd
- Import playlist szuka też w SoundCloud
- Android ma nowy odtwarzacz (ExoPlayer)
- Windows odtwarza pliki M4A także bez systemowego dekodera AAC
- Zaktualizowana polityka prywatności i regulamin

## Co jest w środku

- Ciemny wygląd z magentą, dużym banerem na Starcie i okładką na całą szerokość odtwarzacza
- Liquid Glass na pasku, przyciskach i karcie odtwarzacza. Pełny efekt działa na iPhone i Androidzie 13 lub nowszym, a Android 12 ma samo rozmycie
- Biblioteka z artystami, albumami, ulubionymi i playlistami. Zostaje po zamknięciu aplikacji
- Tytuły, artyści i okładki odczytywane z plików
- Dziewięć gotowych okładek playlist i wgrywanie własnych
- Kolejka, losowanie i powtarzanie
- Powitanie przy pierwszym uruchomieniu i wybór języka: polski albo angielski
- Nowy odtwarzacz: okładka rozlana na ekran, układ poziomy na telefonie i tekst zapalany litera po literze
- Pokoje do wspólnego słuchania, z kodem i bez serwera
- Polecane trzymają się wybranych gatunków, a klasyka to nagrania Chopina, Beethovena i innych kompozytorów
- Własne okno wyboru plików, szklane okna w Ustawieniach i zaokrąglone okno na komputerze
- Granie w tle z przyciskami na ekranie blokady, w powiadomieniu i na słuchawkach
- YouTube w kolejce i na playlistach, w oficjalnym odtwarzaczu (telefon i tablet)
- Albumy z Audius i Jamendo w wyszukiwarce
- Pytanie o ulubione gatunki przy pierwszym uruchomieniu
- Polecane dla Ciebie: aplikacja uczy się na urządzeniu, co lubisz, i gra dalej podobne utwory
- Wyłącznik czasowy z powolnym ściszaniem i opcją dokończenia utworu
- Korektor z dziesięcioma pasmami i gotowymi ustawieniami
- Kopia zapasowa biblioteki w jednym pliku i przywracanie jej po reinstalacji
- Import playlist z plików CSV i M3U
- Status w Discordzie na komputerze: tytuł, artysta, okładka i czas utworu
- Automatyczne aktualizacje: Windows pobiera nową wersję w tle, a inne systemy pokazują powiadomienie
- Wersja na Windows, macOS i Linuksa ze skrótami klawiszowymi i upuszczaniem plików na okno
- Osobna wersja na Android TV i Google TV, sterowana pilotem
- Nowy układ na tablety z panelem bocznym i odtwarzaczem w dwóch kolumnach
- Granie na telewizorze przez Chromecast (Android) i AirPlay (iPhone)
- Nowe animacje, strona pokoju i strona wyboru telewizora
- Teksty utworów z czasem, pobierane z LRCLIB
- Muzyka z SoundCloud, Audius i Internet Archive bez konta, a z Jamendo po wklejeniu darmowego klucza
- Linki z YouTube w oficjalnym odtwarzaczu, który może pokazywać reklamy

## Instalacja

- **Android 8.0 lub nowszy:** otwórz plik `.apk` i zezwól na instalację z tego źródła. Beta jest podpisana kluczem testowym, więc przed następną wersją może być trzeba ją odinstalować, a to usuwa bibliotekę. Zapisz wcześniej kopię w Ustawieniach.
- **Telewizor:** wgraj APK z pendrive albo przez aplikację typu Send files to TV.
- **Windows:** instalator nie ma płatnego podpisu, więc Windows może pokazać niebieskie okno SmartScreen. Kliknij „Więcej informacji”, a potem „Uruchom mimo to”.
- **Mac:** przeciągnij FreeWave do folderu Programy. Aplikacja nie jest zatwierdzona przez Apple, więc po pierwszej próbie otwarcia zezwól na nią w Ustawieniach, w sekcji Prywatność i ochrona.
- **Linux:** `sudo apt install ./FreeWave-0.3.7-beta-linux.deb`. Do dźwięku potrzebne są biblioteki FFmpeg.
- **iPhone i iPad, iOS 16 lub nowszy:** plik `.ipa` jest niepodpisany. Podpisz go własnym Apple ID, na przykład w AltStore lub Sideloadly.

## Ograniczenia

- Przez Chromecast nie zagrają pliki z telefonu, tylko muzyka z sieci
- Utwory, z których SoundCloud udostępnia tylko fragment, nie pojawiają się w wynikach
- W oknie logowania SoundCloud działa tylko e-mail i hasło. Przy koncie z Google, Apple lub Facebooka i na komputerze trzeba wkleić token
- FreeWave łączy się z SoundCloud bez oficjalnego API, więc ta część może kiedyś przestać działać
- Z dźwiękiem przestrzennym utwory z sieci na komputerze ruszają chwilę później, a Linux potrzebuje programu `ffmpeg`. Na iPhonie muzyka z SoundCloud brzmi przestrzennie tylko w słuchawkach z dźwiękiem przestrzennym Apple
- Na komputerze długie miksy z SoundCloud ruszają z opóźnieniem
