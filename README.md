<h1 align="center">
  <img src="assets/logo_wo_bg.png" width="62" align="absmiddle" alt="MetroWave"> FreeWave
</h1>

Odtwarzacz na telefon, tablet, telewizor i komputer: Twoje pliki oraz muzyka z otwartych serwisów, bez reklam. Wspólny interfejs w Kotlinie
i Compose Multiplatform jest w src/commonMain. Kod jest na [licencji GNU GPL 3.0 z wyjątkiem dla Google Cast](#licencja).

<p align="center"><img src="assets/screens/podglad.webp" width="100%" alt="Trzy ekrany FreeWave: Start z wybranymi miksami, odtwarzacz z okładką na całą szerokość i Biblioteka"></p>

Biblioteka, ulubione, playlisty i kolejka działają na plikach z urządzenia. Tytuły, artystów
i okładki FreeWave odczytuje z tagów, a gdy ich brakuje, z nazwy "Artysta - Tytuł".
Aplikacja mówi po polsku i po angielsku. Język wybierasz przy pierwszym uruchomieniu, a później zmieniasz w Ustawieniach.
Dane zostają na urządzeniu. Zobacz [politykę prywatności](PRIVACY.md) i [regulamin](TERMS.md).

## Skąd gra muzyka

| Nazwa | Wyszukiwarka | Albumy | Odtwarzanie |
| --- | :---: | :---: | :---: |
| Pliki z urządzenia | ✅ | ✅ | ✅ |
| [Audius](https://docs.audius.co/api) | ✅ | ✅ | ✅ |
| [Internet Archive](https://archive.org/developers/) | ✅ | ✅ | ✅ |
| [Jamendo](https://developer.jamendo.com/v3.0) (1) | ✅ | ✅ | ✅ |
| YouTube (2) | ✅ | ❌ | ✅ |
| [SoundCloud](https://soundcloud.com) (3) | ✅ | ✅ | ✅ |
| Spotify (4) | ❌ | ❌ | ❌ |

1. Po wklejeniu darmowego Client ID w Ustawieniach. Bezpłatny plan jest dla aplikacji niekomercyjnych.
2. Szuka przez podany serwer Invidious. Na telefonie i tablecie gra w oficjalnym odtwarzaczu, razem z kolejką i playlistami, czasem z reklamami. Film musi być widoczny, więc nie gra w tle. Na komputerze otwiera przeglądarkę.
3. Bez konta, w zwykłej kolejce i w tle. Utwory, z których SoundCloud daje tylko 30 sekund albo nic, nie pojawiają się w wynikach.
4. Tylko otwiera wyszukiwarkę Spotify.

Utwory z sieci zapisują się w bibliotece jako adresy w stylu `audius:x5dg3`, a kod jest w Sources.kt i Cloud.kt.
FreeWave nie pobiera dźwięku z YouTube poza oficjalnym odtwarzaczem.

Teksty utworów pochodzą z otwartej bazy [LRCLIB](https://lrclib.net). Zapytanie z tytułem
i artystą jest wysyłane dopiero po otwarciu widoku tekstu.

Aplikacja sama sprawdza, czy jest nowa wersja. Windows pobiera ją w tle i instaluje po kliknięciu, a inne systemy pokazują powiadomienie.
APK zaktualizuje się na starą wersję dopiero ze stałym kluczem w sekretach `ANDROID_KEYSTORE` i `ANDROID_KEY_PASSWORD`.

Gotowe pliki na wszystkie urządzenia są w zakładce Releases. Buduje je .github/workflows/build.yml
po wypchnięciu taga zaczynającego się od v.

## Jak działa polecanie

FreeWave liczy polecane na urządzeniu, bez konta i bez wysyłania historii. Kod jest w Taste.kt.

1. **Pyta:** przy pierwszym uruchomieniu wybierasz ulubione gatunki, więc polecane działają od razu. Zmienisz je w Ustawieniach.
2. **Uczy się:** dosłuchany utwór dodaje punkty jego gatunkowi, nastrojowi, tagom i artyście, serce i playlista dodają więcej, a szybkie pominięcie odejmuje. Po 30 dniach punkty tracą połowę wartości.
3. **Szuka:** bierze popularne utwory tylko z ulubionych gatunków i od ulubionych artystów. Muzyka klasyczna to nagrania [Musopen](https://archive.org/details/musopen-chopin) z domeny publicznej i utwory znanych kompozytorów z Audius.
4. **Układa:** ocenia każdy utwór, odejmuje punkty za niedawno słuchane i pominięte, a potem dba o różnorodność: najwyżej dwa utwory jednego artysty i co piąte miejsce na nieznanego jeszcze artystę.

## Dźwięk przestrzenny

Włączysz go w Ustawieniach albo w menu odtwarzacza. Ma trzy siły i trzy zestawy:

- **Słuchawki:** muzyka gra tak, jakby głośniki stały wokół głowy. Działa w zwykłych słuchawkach.
- **Głośniki 5.1 i 7.1:** każdy głośnik dostaje własny kanał. Zestaw musi być włączony w ustawieniach dźwięku systemu, a gdy ma mniej głośników, muzyka gra na tych, które są.

Nagrania 5.1 i 7.1 (na przykład M4A i WAV) grają tak, jak je zmiksowano. Zwykłe stereo FreeWave rozkłada sam: to, co wspólne dla obu kanałów, idzie na środek, a pogłos i szerokie dźwięki także do tyłu.
Kod jest w Surround.kt, a jego wersja na iPhone'a w Surround.swift.

| System | Słuchawki | 5.1 i 7.1 |
| --- | :---: | :---: |
| Android i Android TV | ✅ | ✅ |
| Windows, macOS, Linux | ✅ | ✅ |
| iPhone i iPad | ✅ (1) | tylko nagrania 5.1 i 7.1, przez AirPlay lub HDMI |

1. W AirPods i innych słuchawkach z dźwiękiem przestrzennym Apple robi to system. W pozostałych liczy go FreeWave, ale nie na muzyce z SoundCloud.

Na komputerze utwór z sieci najpierw się pobiera, więc z dźwiękiem przestrzennym rusza chwilę później. Linux potrzebuje programu `ffmpeg`, a bez niego gra zwyczajnie.
Nie działa na YouTube i przez Chromecast. Test na prawdziwych dekoderach i wyjściach: .github/workflows/space-test.yml.

## Wyłącznik, korektor, kopia i import

- **Wyłącznik czasowy** zatrzyma muzykę po wybranym czasie albo po bieżącym utworze. Może powoli ściszać i dograć piosenkę do końca. W pokoju wychodzisz sam, a inni słuchają dalej. Kod jest w Model.kt i Sleep.kt.
- **Korektor** ma dziesięć pasm i gotowe ustawienia. Android używa wbudowanego Equalizer, komputer JavaFX, a iPhone własnych filtrów z Equalizer.swift. Nie działa na YouTube i przez Chromecast, a na iPhonie także na muzyce z SoundCloud.
- **Kopia zapasowa** to jeden plik JSON z biblioteką, playlistami, okładkami i ustawieniami. Przywracanie dokłada brakujące rzeczy i niczego nie usuwa. Plik z urządzenia dodany ponownie wraca na swoje playlisty.
- **Import playlist** czyta CSV (na przykład z Exportify, TuneMyMusic i MetroWave) oraz M3U. Szuka w bibliotece, na dysku, a potem w SoundCloud, Audius i Jamendo. Linki YouTube działają na telefonie i tablecie.

## Słuchanie razem

Załóż pokój, podaj kod w stylu `4N3E-E5D9` i słuchajcie tego samego w tej samej chwili. FreeWave nie ma do tego serwera ani bazy:
wiadomości idą przez publiczne przekaźniki [Nostr](https://github.com/nostr-protocol/nips), zaszyfrowane kluczem wyliczonym z kodu.
Pokojem nie płynie muzyka, tylko informacja, co gra i w której sekundzie, a każdy pobiera utwór sam. Gdy prowadzący wyjdzie, prowadzenie
przejmuje osoba, która jest w pokoju najdłużej. Pliki z urządzenia słyszy tylko ich właściciel. Kod jest w Room.kt i Nostr.kt.

## Ekrany

<p align="center"><img src="assets/screens/telefon-poziom.webp" width="100%" alt="Odtwarzacz na telefonie w poziomie: okładka rozpływa się w tło, a słowa tekstu zapalają się w rytm piosenki"></p>
<p align="center">
  <img src="assets/screens/przegladaj.webp" width="32%" alt="Przeglądaj: pole wyszukiwania i kafelki gatunków">
  <img src="assets/screens/tekst.webp" width="32%" alt="Tekst utworu z wyróżnionym bieżącym wersem">
  <img src="assets/screens/kolejka.webp" width="32%" alt="Kolejka następnych utworów">
</p>

<p align="center"><b>Przeglądaj</b> gatunki i linki YouTube, śledź <b>tekst</b> wers po wersie i układaj <b>kolejkę</b>.</p>

## Komputer

<p align="center"><img src="assets/screens/pc-start.webp" width="100%" alt="FreeWave na komputerze: panel boczny, baner i rzędy okładek"></p>
<p align="center">
  <img src="assets/screens/pc-odtwarzacz.webp" width="49%" alt="Odtwarzacz na komputerze: okładka rozlana po lewej, tekst utworu po prawej">
  <img src="assets/screens/pc-instalator.webp" width="49%" alt="Instalator na Windows w stylu aplikacji">
</p>

- **Windows 10 i 11:** instalator `.exe`. Nie wymaga uprawnień administratora ani Javy.
- **macOS:** osobny `.dmg` na Apple Silicon i na Intela.
- **Linux:** `.deb` na Ubuntu i Debiana oraz `.tar.gz` na inne dystrybucje. Dźwięk potrzebuje bibliotek FFmpeg (libavcodec).
- Muzykę dodasz też, upuszczając pliki lub cały folder na okno. Czyta MP3, M4A, WAV i AIFF.
- Okno ma własny pasek. Podwójne kliknięcie je powiększa, a przeciągnięcie do krawędzi ekranu ustawia na całym ekranie lub połowie.
- Discord pokazuje w Twoim statusie grany utwór z okładką. Wyłączysz to w Ustawieniach.
- Skróty: spacja odtwarza i zatrzymuje, Ctrl i strzałki zmieniają utwór, Ctrl+F szuka, a Esc cofa. Na Macu zamiast Ctrl jest Cmd.
- Linki YouTube otwierają się w przeglądarce. Do SoundCloud logujesz się, wklejając token z przeglądarki. Rzucania na telewizor na komputerze nie ma.

Okno jest w src/desktopMain, a instalatory w desktop/installer.

## Telewizor

<p align="center"><img src="assets/screens/tv-start.webp" width="100%" alt="Start na telewizorze: duży baner, stos okładek i rzędy kart sterowane pilotem"></p>
<p align="center">
  <img src="assets/screens/tv-odtwarzacz.webp" width="49%" alt="Odtwarzacz na telewizorze: okładka po lewej, tekst utworu po prawej">
  <img src="assets/screens/tv-biblioteka.webp" width="49%" alt="Biblioteka na telewizorze: siatka okładek z zaznaczoną kartą">
</p>

- **Android TV i Google TV:** osobny APK z układem sterowanym pilotem. Kod jest w Tv.kt, a wariant pakietu w androidApp/src/tv.
- **Chromecast:** przycisk telewizora w odtwarzaczu na Androidzie pokazuje urządzenia z tej samej sieci Wi-Fi.
  Zagra tam muzyka z SoundCloud, Audius, Internet Archive i Jamendo. Telewizor sam pobiera dźwięk, więc pliki z telefonu grają tylko na telefonie.
  Korzysta z zamkniętej biblioteki Google Cast i wymaga Usług Google Play.
- **iPhone:** ten sam przycisk otwiera AirPlay, który działa także z plikami.
- Podgląd wersji na telewizor na komputerze: `.\gradlew.bat -PskipAndroid run --args="--tv"`. Strzałki i Enter działają jak pilot.

## Tablet

<p align="center"><img src="assets/screens/tablet-start.webp" width="100%" alt="Start na tablecie: szklany panel boczny, baner i rzędy okładek"></p>
<p align="center">
  <img src="assets/screens/tablet-odtwarzacz.webp" width="49%" alt="Odtwarzacz na tablecie: okładka rozlana po lewej, obok sterowanie i tekst">
  <img src="assets/screens/tablet-biblioteka.webp" width="49%" alt="Biblioteka na tablecie z panelem bocznym i siatką okładek">
</p>

Od szerokości 720 dp aplikacja pokazuje panel boczny, więcej kafelków w rzędzie i odtwarzacz w dwóch kolumnach.
Na tablety z Androidem jest ten sam APK co na telefony, a IPA działa też na iPadzie. Kod jest w Tablet.kt.

## Budowanie

- Android: JDK 21 lub 25, Android SDK 36, ANDROID_HOME lub sdk.dir w local.properties.
  Uruchom `.\gradlew.bat :androidApp:assembleMobileDebug` (telefon i tablet) albo `:androidApp:assembleTvDebug` w katalogu projektu.
  Moduł androidApp kompiluje wspólny kod razem z odtwarzaczem ExoPlayer z Media3. Na iOS gra AVPlayer.
- iOS: na macOS z Xcode, JDK 21 i XcodeGen wykonaj `cd iosApp && xcodegen generate && open FreeWave.xcodeproj`.
  Wybierz symulator lub skonfiguruj podpis na urządzeniu. Skrypt Xcode buduje framework Shared.
- Komputer: `.\gradlew.bat -PskipAndroid run`, a gotowy folder aplikacji robi `createDistributable`.
- Testy i zrzuty ekranów (folder screenshots): `.\gradlew.bat -PskipAndroid desktopTest`.
- Na systemach innych niż Windows pomiń ustawienia magazynu certyfikatów Windows,
  przekazując `-Dorg.gradle.jvmargs=-Xmx3g` (skrypt Xcode już to robi).

## Usługi zewnętrzne

Obsługa SoundCloud pochodzi z [MetroWave](https://github.com/metrowave-app/metrowave) i jest w Cloud.kt. FreeWave pyta to samo API co strona soundcloud.com
i czyta z niej publiczny identyfikator, a gdy się zmieni, pobiera nowy. To nie jest oficjalne API dla programistów, więc po zmianach w SoundCloud może przestać działać.

- **Logowanie** jest w Ustawieniach. Na telefonie i tablecie otwiera się strona SoundCloud i wpisujesz tam e-mail i hasło. Logowanie przez Google, Apple i Facebooka
  w tym oknie nie działa. Możesz wtedy zalogować się w przeglądarce i wkleić ciasteczko `oauth_token`. Tak samo jest na komputerze.
- **Synchronizacja** dokłada do Biblioteki polubione (najnowsze 2000) i do 100 playlist z konta, po zalogowaniu i po każdym uruchomieniu. Działa w jedną stronę: FreeWave niczego na koncie nie zmienia.
- **Dźwięk** to strumień HLS z AAC. Android odtwarza go w ExoPlayerze, iPhone w AVPlayerze, a komputer najpierw składa go w plik M4A (Gather.kt), więc długie miksy ruszają z opóźnieniem.
- **Sesja** zostaje na urządzeniu i nie trafia do kopii zapasowej.
- Test na prawdziwym serwisie: .github/workflows/cloud-test.yml.

W zakładce Przeglądaj podaj frazę. W Ustawieniach wpisz adres HTTPS zaufanej instancji
[Invidious](https://docs.invidious.io/api/) z aktywnym API. Serwer otrzyma wyszukiwaną frazę.
Publiczne serwery mogą odrzucać żądania. Na Androidzie i iOS wyniki otwierają osadzony odtwarzacz YouTube. Link YouTube wklejony w zakładce Przeglądaj działa bez serwera Invidious. Na komputerze otwiera przeglądarkę.
[Serwer Invidious](https://github.com/iv-org/invidious) jest na AGPL-3.0.
FreeWave używa HTTP i nie zawiera kodu tego serwera. Licencja oprogramowania
nie zapewnia praw do muzyki. Uwzględnij [warunki YouTube](https://www.youtube.com/static?template=terms).

Skrót Spotify otwiera wyszukiwanie w Spotify. FreeWave nie importuje katalogu
ani strumieni Spotify. Zobacz [Spotify Developer Policy](https://developer.spotify.com/policy).

Loga serwisów pochodzą z zestawu [Simple Icons](https://simpleicons.org) (CC0) i są znakami towarowymi swoich właścicieli.
FreeWave nie jest z nimi powiązany.

## Licencja

Copyright (C) 2026 Enlvis_

FreeWave jest na licencji [GNU GPL w wersji 3](LICENSE) (GPL-3.0-only) z dodatkowym zezwoleniem na Google Cast.
Możesz używać kodu, zmieniać go i rozpowszechniać. Jeśli rozpowszechniasz zmienioną wersję, udostępnij jej kod na tej samej licencji.
Program jest udostępniany bez żadnej gwarancji.

Wyjątek pozwala rozpowszechniać FreeWave razem z zamkniętą biblioteką Google Cast, której używa wersja na telefony i tablety.
Wiążąca jest wersja angielska:

> Additional permission under GNU GPL version 3 section 7
>
> If you modify this Program, or any covered work, by linking or combining it with the Google Cast SDK
> (com.google.android.gms:play-services-cast-framework) and the Google Play services libraries it depends on,
> or a modified version of those libraries, containing parts covered by the terms of the Android Software
> Development Kit License Agreement or the Google APIs Terms of Service, the licensors of this Program grant
> you additional permission to convey the resulting work. Corresponding Source for a non-source form of such
> a combination need not include the source code for those libraries.

Kod opublikowany wcześniej na licencji MIT pozostaje dostępny na jej warunkach.
