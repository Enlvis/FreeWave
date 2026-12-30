FreeWave 0.3 beta: Twoje pliki i muzyka z otwartych serwisów, na telefonie, tablecie, telewizorze i komputerze.

## Nowa licencja

Od tej wersji FreeWave jest na licencji [GNU GPL 3.0 z wyjątkiem dla Google Cast](https://github.com/Enlvis/FreeWave#licencja) zamiast MIT.
Możesz dalej używać aplikacji za darmo, a także zmieniać i rozpowszechniać jej kod. Kto rozpowszechnia zmienioną wersję, musi udostępnić jej kod na tej samej licencji.
Regulamin w aplikacji jest zaktualizowany. Wersja 0.2 beta zostaje na MIT.

## Który plik pobrać

- **Telefon lub tablet z Androidem:** `FreeWave-0.3-beta-telefon-tablet.apk`
- **Telewizor z Android TV lub Google TV:** `FreeWave-0.3-beta-telewizor.apk`
- **iPhone lub iPad:** `FreeWave-0.3-beta-unsigned.ipa`
- **Windows 10 lub 11:** `FreeWave-0.3-beta-windows.exe`
- **Mac z procesorem Apple:** `FreeWave-0.3-beta-mac-apple-silicon.dmg`
- **Mac z procesorem Intel:** `FreeWave-0.3-beta-mac-intel.dmg`
- **Ubuntu i Debian:** `FreeWave-0.3-beta-linux.deb`
- **Inny Linux:** `FreeWave-0.3-beta-linux.tar.gz`

## Naprawione od 0.2 beta

- Windows: przerwana aktualizacja nie usuwa już działającej aplikacji. Jeśli FreeWave 0.2 przestał się otwierać, zainstaluj 0.3 ręcznie. Biblioteka zostanie
- Mac: Cmd+Q i „Zakończ” zamykają aplikację
- Na komputerze włącza się prostszy tryb rysowania, gdy okno się nie pokaże
- Usunięte logowanie do SoundCloud, które nie mogło działać. Linki dalej grają bez logowania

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
- Muzyka z Audius i Internet Archive bez konta, a z Jamendo po wklejeniu darmowego klucza
- Linki z YouTube i SoundCloud w ich oficjalnych odtwarzaczach, które mogą pokazywać reklamy

## Instalacja

- **Android 8.0 lub nowszy:** otwórz plik `.apk` i zezwól na instalację z tego źródła. Beta jest podpisana kluczem testowym, więc przed następną wersją może być trzeba ją odinstalować, a to usuwa bibliotekę. Zapisz wcześniej kopię w Ustawieniach.
- **Telewizor:** wgraj APK z pendrive albo przez aplikację typu Send files to TV.
- **Windows:** instalator nie ma płatnego podpisu, więc Windows może pokazać niebieskie okno SmartScreen. Kliknij „Więcej informacji”, a potem „Uruchom mimo to”.
- **Mac:** przeciągnij FreeWave do folderu Programy. Aplikacja nie jest zatwierdzona przez Apple, więc po pierwszej próbie otwarcia zezwól na nią w Ustawieniach, w sekcji Prywatność i ochrona.
- **Linux:** `sudo apt install ./FreeWave-0.3-beta-linux.deb`. Do dźwięku potrzebne są biblioteki FFmpeg.
- **iPhone i iPad, iOS 16 lub nowszy:** plik `.ipa` jest niepodpisany. Podpisz go własnym Apple ID, na przykład w AltStore lub Sideloadly.

## Ograniczenia

- Przez Chromecast nie zagrają pliki z telefonu, tylko muzyka z sieci
- SoundCloud gra tylko z linków, poza kolejką i playlistami.
