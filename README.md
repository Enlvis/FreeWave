<h1 align="center">
  <img src="assets/logo_wo_bg.png" width="62" align="absmiddle" alt="MetroWave"> FreeWave
</h1>

A player for your phone, tablet, TV and computer: your own files and music from open services, without ads. The shared interface, written in Kotlin
and Compose Multiplatform, is in src/commonMain. The code is under the [GNU GPL 3.0 with an exception for Google Cast](#license).

<p align="center"><img src="assets/screens/podglad.webp" width="100%" alt="Three FreeWave screens: Home with featured mixes, the player with full-width cover art, and the Library"></p>

The library, favorites, playlists and queue work with files from your device. FreeWave reads titles, artists
and covers from tags or, when those are missing, from an "Artist - Title" file name.
The app speaks Polish and English. You choose the language on first launch and can change it later in Settings.
Your data stays on your device. See the [privacy policy](PRIVACY.md) and the [terms of use](TERMS.md).

## Where the music comes from

| Name | Search | Albums | Playback |
| --- | :---: | :---: | :---: |
| Files on your device | ✅ | ✅ | ✅ |
| [Audius](https://docs.audius.co/api) | ✅ | ✅ | ✅ |
| [Internet Archive](https://archive.org/developers/) | ✅ | ✅ | ✅ |
| [Jamendo](https://developer.jamendo.com/v3.0) (1) | ✅ | ✅ | ✅ |
| YouTube (2) | ✅ | ❌ | ✅ |
| [SoundCloud](https://soundcloud.com) (3) | ✅ | ✅ | ✅ |
| Spotify (4) | ❌ | ❌ | ❌ |

1. After you paste a free Client ID in Settings. The free plan is for non-commercial apps.
2. Searches through the Invidious server you enter. On phones and tablets it plays in the official player, including the queue and playlists, sometimes with ads. The video has to stay visible, so it doesn't play in the background. On computers it opens the browser.
3. Without an account, in the regular queue and in the background. Songs that SoundCloud limits to 30 seconds or doesn't offer at all don't appear in the results.
4. Only opens Spotify search.

Online songs are saved in the library as addresses such as `audius:x5dg3`, and the code is in Sources.kt and Cloud.kt.
FreeWave doesn't get audio from YouTube outside the official player.

Lyrics come from the open [LRCLIB](https://lrclib.net) database. The request with the title
and artist is sent only when you open the lyrics view.

The app checks for new versions by itself. Windows downloads them in the background and installs them when you click, and other systems show a notification.
An APK can update over an older version only with a permanent key in the `ANDROID_KEYSTORE` and `ANDROID_KEY_PASSWORD` secrets.

Ready-made files for every device are in the Releases tab. They are built by .github/workflows/build.yml
after you push a tag that starts with v.

## How recommendations work

FreeWave works out recommendations on your device, without an account and without sending your history. The code is in Taste.kt.

1. **It asks:** on first launch you choose your favorite genres, so recommendations work right away. You can change them in Settings.
2. **It learns:** a song played to the end adds points to its genre, mood, tags and artist, a heart or a playlist adds more, and a quick skip takes some away. Points lose half their value after 30 days.
3. **It searches:** it takes popular songs only from your favorite genres and favorite artists. Classical music means public domain recordings from [Musopen](https://archive.org/details/musopen-chopin) and works by well-known composers from Audius.
4. **It arranges:** it scores every song, takes points away for recently played and skipped ones, and then keeps things varied: at most two songs by one artist, and every fifth place for an artist you don't know yet.

## Spatial audio

Turn it on in Settings or in the player menu. It has three strengths and three setups:

- **Headphones:** music plays as if speakers stood around your head. Works on ordinary headphones.
- **5.1 and 7.1 speakers:** each speaker gets its own channel. The setup has to be turned on in your system's sound settings. If the output has fewer speakers, music plays on the ones it has.

5.1 and 7.1 recordings (such as M4A and WAV) play the way they were mixed. FreeWave spreads ordinary stereo itself: what both channels share goes to the center, and reverb and wide sounds also go to the back.
The code is in Surround.kt, and its iPhone version is in Surround.swift.

| System | Headphones | 5.1 and 7.1 |
| --- | :---: | :---: |
| Android and Android TV | ✅ | ✅ |
| Windows, macOS, Linux | ✅ | ✅ |
| iPhone and iPad | ✅ (1) | only 5.1 and 7.1 recordings, over AirPlay or HDMI |

1. On AirPods and other headphones with Apple's Spatial Audio, the system does it. On other headphones FreeWave does, but not for music from SoundCloud.

On computers an online track is downloaded first, so with spatial audio on it starts a moment later. Linux needs `ffmpeg`, and without it music plays normally.
It doesn't work with YouTube or over Chromecast. Test on real decoders and outputs: .github/workflows/space-test.yml.

## Sleep timer, equalizer, backup and import

- **The sleep timer** stops the music after a chosen time or after the current song. It can fade out slowly and play the song to the end. In a room, only you leave and the others keep listening. The code is in Model.kt and Sleep.kt.
- **The equalizer** has ten bands and presets. Android uses the built-in Equalizer, computers use JavaFX, and iPhone uses its own filters from Equalizer.swift. It doesn't work with YouTube or over Chromecast, and on iPhone also not for music from SoundCloud.
- **The backup** is one JSON file with your library, playlists, covers and settings. Restoring adds what is missing and deletes nothing. A file from your device returns to its playlists when you add it again.
- **Playlist import** reads CSV (for example from Exportify, TuneMyMusic and MetroWave) and M3U. It searches your library, your disk, and then SoundCloud, Audius and Jamendo. YouTube links work on phones and tablets.

## Listening together

Create a room, share a code such as `4N3E-E5D9` and listen to the same thing at the same moment. FreeWave has no server or database for this:
messages travel through public [Nostr](https://github.com/nostr-protocol/nips) relays, encrypted with a key derived from the code.
The room carries no music, only what is playing and at which second, and everyone fetches the song themselves. When the host leaves,
the person who has been in the room the longest takes over. Files from a device are heard only by their owner. The code is in Room.kt and Nostr.kt.

## Screens

<p align="center"><img src="assets/screens/telefon-poziom.webp" width="100%" alt="The player on a phone in landscape: the cover melts into the background and the lyrics light up in time with the song"></p>
<p align="center">
  <img src="assets/screens/przegladaj.webp" width="32%" alt="Browse: a search field and genre tiles">
  <img src="assets/screens/tekst.webp" width="32%" alt="Lyrics with the current line highlighted">
  <img src="assets/screens/kolejka.webp" width="32%" alt="The queue of upcoming songs">
</p>

<p align="center"><b>Browse</b> genres and YouTube links, follow the <b>lyrics</b> line by line and arrange the <b>queue</b>.</p>

## Computer

<p align="center"><img src="assets/screens/pc-start.webp" width="100%" alt="FreeWave on a computer: a sidebar, a banner and rows of covers"></p>
<p align="center">
  <img src="assets/screens/pc-odtwarzacz.webp" width="49%" alt="The player on a computer: cover art spread on the left, lyrics on the right">
  <img src="assets/screens/pc-instalator.webp" width="49%" alt="The Windows installer in the style of the app">
</p>

- **Windows 10 and 11:** an `.exe` installer. It needs neither administrator rights nor Java.
- **macOS:** separate `.dmg` files for Apple silicon and Intel.
- **Linux:** a `.deb` for Ubuntu and Debian and a `.tar.gz` for other distributions. Sound needs the FFmpeg libraries (libavcodec).
- You can also add music by dropping files or a whole folder onto the window. It reads MP3, M4A, WAV and AIFF.
- The window has its own title bar. Double-clicking maximizes it, and dragging it to a screen edge fits it to the whole screen or half of it.
- Discord shows the current song and its cover in your status. You can turn this off in Settings.
- Shortcuts: Space plays and pauses, Ctrl and the arrows change the song, Ctrl+F searches and Esc goes back. On a Mac, use Cmd instead of Ctrl.
- YouTube links open in the browser. You sign in to SoundCloud by pasting a token from the browser. There is no casting to a TV on computers.

The window is in src/desktopMain, and the installers are in desktop/installer.

## TV

<p align="center"><img src="assets/screens/tv-start.webp" width="100%" alt="Home on a TV: a large banner, a stack of covers and rows of cards controlled with the remote"></p>
<p align="center">
  <img src="assets/screens/tv-odtwarzacz.webp" width="49%" alt="The player on a TV: cover art on the left, lyrics on the right">
  <img src="assets/screens/tv-biblioteka.webp" width="49%" alt="The Library on a TV: a grid of covers with one card selected">
</p>

- **Android TV and Google TV:** a separate APK with a layout made for the remote. The code is in Tv.kt, and the package variant is in androidApp/src/tv.
- **Chromecast:** the TV button in the Android player shows devices on the same Wi-Fi network.
  It plays music from SoundCloud, Audius, Internet Archive and Jamendo. The TV fetches the audio itself, so files from your phone play only on the phone.
  It uses the closed-source Google Cast library and requires Google Play services.
- **iPhone:** the same button opens AirPlay, which also works with files.
- To preview the TV version on a computer: `.\gradlew.bat -PskipAndroid run --args="--tv"`. The arrows and Enter work like the remote.

## Tablet

<p align="center"><img src="assets/screens/tablet-start.webp" width="100%" alt="Home on a tablet: a glass sidebar, a banner and rows of covers"></p>
<p align="center">
  <img src="assets/screens/tablet-odtwarzacz.webp" width="49%" alt="The player on a tablet: cover art spread on the left, controls and lyrics beside it">
  <img src="assets/screens/tablet-biblioteka.webp" width="49%" alt="The Library on a tablet with a sidebar and a grid of covers">
</p>

From a width of 720 dp the app shows a sidebar, more tiles per row and a two-column player.
Android tablets use the same APK as phones, and the IPA also works on iPad. The code is in Tablet.kt.

## Building

- Android: JDK 21 or 25, Android SDK 36, and ANDROID_HOME or sdk.dir in local.properties.
  Run `.\gradlew.bat :androidApp:assembleMobileDebug` (phone and tablet) or `:androidApp:assembleTvDebug` in the project folder.
  The androidApp module compiles the shared code together with the ExoPlayer player from Media3. On iOS, AVPlayer does the playback.
- iOS: on macOS with Xcode, JDK 21 and XcodeGen, run `cd iosApp && xcodegen generate && open FreeWave.xcodeproj`.
  Choose a simulator or set up signing for your device. The Xcode script builds the Shared framework.
- Computer: `.\gradlew.bat -PskipAndroid run`, and `createDistributable` makes the finished app folder.
- Tests and screenshots (the screenshots folder): `.\gradlew.bat -PskipAndroid desktopTest`.
- On systems other than Windows, skip the Windows certificate store settings
  by passing `-Dorg.gradle.jvmargs=-Xmx3g` (the Xcode script already does this).

## External services

SoundCloud support comes from [MetroWave](https://github.com/metrowave-app/metrowave) and is in Cloud.kt. FreeWave asks the same API as the soundcloud.com website
and reads the public client ID from it, fetching a new one when it changes. This is not the official developer API, so it may stop working after changes at SoundCloud.

- **Signing in** is in Settings. On phones and tablets the SoundCloud page opens and you type your email and password there. Signing in with Google, Apple or Facebook
  doesn't work in this window. You can then sign in in a browser and paste the `oauth_token` cookie. It works the same way on computers.
- **Sync** adds your likes (the newest 2000) and up to 100 playlists from your account to the Library, after you sign in and on every launch. It works one way: FreeWave changes nothing in your account.
- **Audio** is an HLS stream with AAC. Android plays it in ExoPlayer and iPhone in AVPlayer, while computers first assemble it into an M4A file (Gather.kt), so long mixes start with a delay.
- **The session** stays on your device and doesn't go into the backup.
- Test against the real service: .github/workflows/cloud-test.yml.

Type your search in the Browse tab. In Settings, enter the HTTPS address of a trusted
[Invidious](https://docs.invidious.io/api/) instance with an active API. The server receives what you search for.
Public servers may reject requests. On Android and iOS the results open the embedded YouTube player. A YouTube link pasted in the Browse tab works without an Invidious server. On computers it opens the browser.
The [Invidious server](https://github.com/iv-org/invidious) is under AGPL-3.0.
FreeWave uses HTTP and doesn't contain that server's code. A software license
doesn't give you rights to music. Keep the [YouTube terms](https://www.youtube.com/static?template=terms) in mind.

The Spotify shortcut opens a search in Spotify. FreeWave doesn't import Spotify's catalog
or streams. See the [Spotify Developer Policy](https://developer.spotify.com/policy).

Service logos come from [Simple Icons](https://simpleicons.org) (CC0) and are trademarks of their owners.
FreeWave is not affiliated with them.

## License

Copyright (C) 2026 Enlvis_

FreeWave is under the [GNU GPL version 3](LICENSE) (GPL-3.0-only) with an additional permission for Google Cast.
You may use, change and distribute the code. If you distribute a modified version, share its code under the same license.
The program comes without any warranty.

The exception allows FreeWave to be distributed together with the closed-source Google Cast library used by the phone and tablet version:

> Additional permission under GNU GPL version 3 section 7
>
> If you modify this Program, or any covered work, by linking or combining it with the Google Cast SDK
> (com.google.android.gms:play-services-cast-framework) and the Google Play services libraries it depends on,
> or a modified version of those libraries, containing parts covered by the terms of the Android Software
> Development Kit License Agreement or the Google APIs Terms of Service, the licensors of this Program grant
> you additional permission to convey the resulting work. Corresponding Source for a non-source form of such
> a combination need not include the source code for those libraries.

Code published earlier under the MIT license remains available under its terms.
