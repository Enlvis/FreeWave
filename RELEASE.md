FreeWave 0.3.8 beta: your files and music from open services, on your phone, tablet, TV and computer.

## Which file to download

- **Android phone or tablet:** `FreeWave-0.3.8-beta-telefon-tablet.apk`
- **Android TV or Google TV:** `FreeWave-0.3.8-beta-telewizor.apk`
- **iPhone or iPad:** `FreeWave-0.3.8-beta-unsigned.ipa`
- **Windows 10 or 11:** `FreeWave-0.3.8-beta-windows.exe`
- **Mac with Apple silicon:** `FreeWave-0.3.8-beta-mac-apple-silicon.dmg`
- **Mac with an Intel processor:** `FreeWave-0.3.8-beta-mac-intel.dmg`
- **Ubuntu and Debian:** `FreeWave-0.3.8-beta-linux.deb`
- **Other Linux:** `FreeWave-0.3.8-beta-linux.tar.gz`

## New in 0.3.8 beta

- Fixed a crash on computers that could happen while one song was closing and the next one was starting
- One interrupted start no longer switches the Windows version to simplified drawing, and the window keeps its rounded corners in that mode
- When checking for updates fails, the app tries again after 10 minutes instead of 6 hours
- New default playlist covers: white icons on a colored background

## New in 0.3.7 beta

- Spatial audio in Settings and in the player menu: on ordinary headphones or on 5.1 and 7.1 speakers. 5.1 and 7.1 recordings play the way they were mixed
- The Discord status now always shows FreeWave as its title, with the song name and artist below

## New in 0.3.6 beta

- The banner on the Home screen fades smoothly into the next one, advances every 5 seconds and loops
- On computers, pages opened from the sidebar (Favorites, Songs, Albums and others) no longer show a back arrow

## New since 0.3 beta

- SoundCloud in search, including albums. Works without an account
- SoundCloud songs play in the regular queue, in playlists, in rooms and in the background
- Paste a link to a SoundCloud song, playlist or profile to add it to the queue
- SoundCloud sign-in in Settings. Likes and playlists from your account go to the Library
- "Play similar" and playback after the queue ends pick songs from SoundCloud when something from there is playing
- Playlist import also searches SoundCloud
- Android has a new player (ExoPlayer)
- Windows plays M4A files even without the system AAC decoder
- Updated privacy policy and terms of use

## What's inside

- A dark look with magenta, a large banner on the Home screen and full-width cover art in the player
- Liquid Glass on the bar, buttons and player card. The full effect works on iPhone and on Android 13 or later, while Android 12 only gets the blur
- A library with artists, albums, favorites and playlists. It stays after you close the app
- Titles, artists and covers read from your files
- Nine ready-made playlist covers, plus your own uploads
- Queue, shuffle and repeat
- A welcome screen on first launch, with a choice of Polish or English
- A new player: cover art that spreads across the screen, a landscape layout on phones and lyrics that light up letter by letter
- Rooms for listening together, joined with a code and without a server
- Recommendations stick to the genres you choose, and classical means recordings of Chopin, Beethoven and other composers
- A built-in file picker, glass windows in Settings and a rounded window on computers
- Background playback with controls on the lock screen, in the notification and on your headphones
- YouTube in the queue and in playlists, in the official player (phone and tablet)
- Albums from Audius and Jamendo in search
- A question about your favorite genres on first launch
- Recommended for you: the app learns on your device what you like and keeps playing similar songs
- A sleep timer that can fade out slowly and finish the current song
- An equalizer with ten bands and presets
- A backup of your library in a single file, which you can restore after reinstalling
- Playlist import from CSV and M3U files
- Discord status on computers: title, artist, cover and song time
- Automatic updates: Windows downloads the new version in the background, and other systems show a notification
- A version for Windows, macOS and Linux with keyboard shortcuts and drag and drop
- A separate version for Android TV and Google TV, made for the remote
- A new tablet layout with a sidebar and a two-column player
- Playback on your TV through Chromecast (Android) and AirPlay (iPhone)
- New animations, a room page and a TV picker page
- Synced lyrics from LRCLIB
- Music from SoundCloud, Audius and Internet Archive without an account, and from Jamendo after you paste a free key
- YouTube links in the official player, which may show ads

## Installation

- **Android 8.0 or later:** open the `.apk` file and allow installation from that source. The beta is signed with a test key, so you may have to uninstall it before the next version, which deletes your library. Save a backup in Settings first.
- **TV:** copy the APK from a USB drive or use an app such as Send files to TV.
- **Windows:** the installer has no paid signature, so Windows may show a blue SmartScreen window. Click "More info", then "Run anyway".
- **Mac:** drag FreeWave to the Applications folder. The app is not notarized by Apple, so after the first attempt to open it, allow it in System Settings under Privacy & Security.
- **Linux:** `sudo apt install ./FreeWave-0.3.8-beta-linux.deb`. Sound needs the FFmpeg libraries.
- **iPhone and iPad, iOS 16 or later:** the `.ipa` file is unsigned. Sign it with your own Apple ID, for example in AltStore or Sideloadly.

## Limitations

- Files from your phone don't play over Chromecast, only online music does
- Songs that SoundCloud offers only as a preview don't appear in the results
- Only email and password work in the SoundCloud sign-in window. With a Google, Apple or Facebook account, and on computers, you need to paste a token
- FreeWave connects to SoundCloud without the official API, so that part may stop working one day
- With spatial audio on, online tracks on computers take a moment longer to start, and Linux needs `ffmpeg`. On iPhone, music from SoundCloud sounds spatial only on headphones that support Apple's Spatial Audio
- On computers, long SoundCloud mixes start with a delay
