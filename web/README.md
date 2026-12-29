# FreeWave w przeglądarce

Wersja FreeWave na iPhone'a, Androida i komputer, którą instaluje się prosto ze strony. Jest napisana od nowa w TypeScripcie,
na wzór wspólnego kodu z `src/commonMain`, i ma ten sam wygląd. Działa bez serwera i bez konta.

- **Muzyka:** pliki z urządzenia, Audius, Internet Archive, Jamendo oraz YouTube i SoundCloud w ich oficjalnych odtwarzaczach.
- **Pliki** są kopiowane do pamięci przeglądarki, więc grają też bez internetu. Zostają tylko na tym urządzeniu.
- **Ekran blokady** pokazuje utwór i przyciski. Filmy z YouTube nie grają w tle.
- **Pokoje** są zgodne z aplikacją: do jednego mogą wejść osoby z telefonu, komputera i przeglądarki.
- **Telewizor:** AirPlay w Safari i Chromecast w Chrome, dla muzyki z sieci.
- Nie ma statusu na Discordzie ani osobnego układu na telewizor, bo strona nie ma do nich dostępu albo ma je osobny APK.

## Instalacja na telefonie

- **iPhone i iPad:** otwórz stronę w Safari, dotknij Udostępnij i wybierz Do ekranu początkowego.
- **Android i komputer:** w Ustawieniach FreeWave wybierz Zainstaluj aplikację.

## Hosting na GitHub Pages

Każdy push do gałęzi `pwa` uruchamia `.github/workflows/pages.yml`: testuje, buduje i wysyła gotową stronę na gałąź `gh-pages`.
Za pierwszym razem trzeba włączyć Pages: **Settings, Pages, Deploy from a branch**, gałąź `gh-pages`, folder `/ (root)`.
Adresy w kodzie są względne, więc strona działa też pod własną domeną i w dowolnym folderze.

## Praca nad kodem

Potrzebny jest Node 22.

```sh
cd web
npm install
npm run dev      # podgląd z odświeżaniem
npm test         # testy
npm run build    # gotowa strona w web/dist
```

| Plik | Co robi | Odpowiednik w aplikacji |
| --- | --- | --- |
| `src/player.ts` | kolejka, biblioteka i zapis | `Model.kt` |
| `src/sources.ts` | serwisy z muzyką | `Sources.kt`, `Tube.kt`, `SoundCloud.kt` |
| `src/taste.ts` | polecane | `Taste.kt` |
| `src/room.ts`, `src/nostr.ts`, `src/cipher.ts` | pokoje | `Room.kt`, `Nostr.kt`, `Cipher.kt` |
| `src/audio.ts`, `src/media.ts` | dźwięk i ekran blokady | `Playback.kt`, `Remote.kt` |
| `src/words.ts`, `src/legal.ts` | tłumaczenia, polityka i regulamin | `Words.kt`, `Legal.kt` |
| `src/ui` | ekrany | `App.kt`, `Home.kt`, `NowPlaying.kt` i inne |
