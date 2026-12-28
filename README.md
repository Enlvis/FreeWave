# FreeWave

Mobilny odtwarzacz lokalnych plików audio na Androida i iOS. Wspólny interfejs
Kotlin i Compose Multiplatform w src/commonMain. Biblioteka i ulubione
są przechowywane w pamięci bieżącej sesji. Kod FreeWave jest na licencji MIT.

## Odtwarzacz

Wybierz pliki w bibliotece i dotknij tytułu, a następnie miniodtwarzacza. Widok Tekst pozwala wkleić własny tekst lub LRC z oznaczeniami czasu, np. [01:12.50]. Tekst pozostaje w pamięci na czas sesji. Widok Kolejka umożliwia zmianę utworu.

## Budowanie

- Android — JDK 21 lub 25, Android SDK 36, ANDROID_HOME lub sdk.dir w local.properties.
  Uruchom `.\gradlew.bat :androidApp:assembleDebug` w katalogu projektu.
  Moduł androidApp kompiluje wspólny kod razem z adapterem MediaPlayer.
- iOS — na macOS z Xcode, JDK 21 i XcodeGen wykonaj `cd iosApp && xcodegen generate && open FreeWave.xcodeproj`.
  Wybierz symulator lub skonfiguruj podpis na urządzeniu. Skrypt Xcode buduje framework Shared.
- Podgląd na Windows — `.\gradlew.bat -PskipAndroid run`.
- Testy JVM — `.\gradlew.bat -PskipAndroid desktopTest`.
- Na systemach innych niż Windows pomiń ustawienia magazynu certyfikatów Windows,
  przekazując `-Dorg.gradle.jvmargs=-Xmx3g` (skrypt Xcode już to robi).

## Usługi zewnętrzne

Konto sprawdza ręcznie podany token w [SoundCloud /me](https://developers.soundcloud.com/docs/api/guide).
Token sesji strony może nie być akceptowany przez publiczne API. Nie ma automatycznego
odświeżania. Wylogowanie usuwa token z sesji aplikacji, nie unieważnia go na serwerze.
Nie przesyłaj tokenów w zgłoszeniach ani wiadomościach.

W zakładce Szukaj podaj frazę. W ustawieniach konta wpisz adres HTTPS zaufanej instancji
[Invidious](https://docs.invidious.io/api/) z aktywnym API. Serwer otrzyma wyszukiwaną frazę.
Publiczne serwery mogą odrzucać żądania. Na Androidzie i iOS wyniki otwierają osadzony odtwarzacz YouTube. Możesz też wkleić link YouTube w zakładce Szukaj bez serwera Invidious. Naciśnij przycisk odtwarzania w widocznym filmie. Podgląd Windows otwiera przeglądarkę.
[Serwer Invidious](https://github.com/iv-org/invidious) jest na AGPL-3.0.
FreeWave używa HTTP i nie zawiera kodu tego serwera. Licencja oprogramowania
nie zapewnia praw do muzyki. Uwzględnij [warunki YouTube](https://www.youtube.com/static?template=terms).

Skrót Spotify otwiera wyszukiwanie w Spotify. FreeWave nie importuje katalogu
ani strumieni Spotify. Zobacz [Spotify Developer Policy](https://developer.spotify.com/policy).
