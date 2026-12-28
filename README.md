<p align="center"><img src="assets/logo.svg" width="128" alt="Logo FreeWave"></p>

# FreeWave

Odtwarzacz własnej muzyki na Androida i iOS, bez reklam. Wspólny interfejs w Kotlinie
i Compose Multiplatform jest w src/commonMain. Kod jest na licencji MIT.

<p align="center"><img src="assets/screens/podglad.webp" width="100%" alt="Trzy ekrany FreeWave: Start z wybranymi miksami, odtwarzacz z okładką na całą szerokość i Biblioteka"></p>

Biblioteka, ulubione, playlisty i kolejka działają na plikach z urządzenia. Tytuły, artystów
i okładki FreeWave odczytuje z tagów, a gdy ich brakuje, z nazwy "Artysta - Tytuł".
Dane zostają na urządzeniu. Zobacz [politykę prywatności](PRIVACY.md) i [regulamin](TERMS.md).

Teksty utworów pochodzą z otwartej bazy [LRCLIB](https://lrclib.net). Zapytanie z tytułem
i artystą jest wysyłane dopiero po otwarciu widoku tekstu.

Gotowe pliki APK i IPA są w zakładce Releases. Buduje je .github/workflows/build.yml
po wypchnięciu taga zaczynającego się od v.

## Ekrany

<p align="center">
  <img src="assets/screens/przegladaj.webp" width="32%" alt="Przeglądaj: pole wyszukiwania i kafelki gatunków">
  <img src="assets/screens/tekst.webp" width="32%" alt="Tekst utworu z wyróżnionym bieżącym wersem">
  <img src="assets/screens/kolejka.webp" width="32%" alt="Kolejka następnych utworów">
</p>

<p align="center"><b>Przeglądaj</b> gatunki i linki YouTube, śledź <b>tekst</b> wers po wersie i układaj <b>kolejkę</b>.</p>

## Budowanie

- Android: JDK 21 lub 25, Android SDK 36, ANDROID_HOME lub sdk.dir w local.properties.
  Uruchom `.\gradlew.bat :androidApp:assembleDebug` w katalogu projektu.
  Moduł androidApp kompiluje wspólny kod razem z adapterem MediaPlayer.
- iOS: na macOS z Xcode, JDK 21 i XcodeGen wykonaj `cd iosApp && xcodegen generate && open FreeWave.xcodeproj`.
  Wybierz symulator lub skonfiguruj podpis na urządzeniu. Skrypt Xcode buduje framework Shared.
- Podgląd na Windows: `.\gradlew.bat -PskipAndroid run`.
- Testy i zrzuty ekranów (folder screenshots): `.\gradlew.bat -PskipAndroid desktopTest`.
- Na systemach innych niż Windows pomiń ustawienia magazynu certyfikatów Windows,
  przekazując `-Dorg.gradle.jvmargs=-Xmx3g` (skrypt Xcode już to robi).

## Usługi zewnętrzne

Konto sprawdza ręcznie podany token w [SoundCloud /me](https://developers.soundcloud.com/docs/api/guide).
Token sesji strony może nie być akceptowany przez publiczne API. Nie ma automatycznego
odświeżania. Wylogowanie usuwa token z sesji aplikacji, nie unieważnia go na serwerze.
Nie przesyłaj tokenów w zgłoszeniach ani wiadomościach.

W zakładce Przeglądaj podaj frazę. W ustawieniach konta wpisz adres HTTPS zaufanej instancji
[Invidious](https://docs.invidious.io/api/) z aktywnym API. Serwer otrzyma wyszukiwaną frazę.
Publiczne serwery mogą odrzucać żądania. Na Androidzie i iOS wyniki otwierają osadzony odtwarzacz YouTube. Link YouTube wklejony w zakładce Przeglądaj działa bez serwera Invidious. Naciśnij przycisk odtwarzania w widocznym filmie. Podgląd Windows otwiera przeglądarkę.
[Serwer Invidious](https://github.com/iv-org/invidious) jest na AGPL-3.0.
FreeWave używa HTTP i nie zawiera kodu tego serwera. Licencja oprogramowania
nie zapewnia praw do muzyki. Uwzględnij [warunki YouTube](https://www.youtube.com/static?template=terms).

Skrót Spotify otwiera wyszukiwanie w Spotify. FreeWave nie importuje katalogu
ani strumieni Spotify. Zobacz [Spotify Developer Policy](https://developer.spotify.com/policy).
