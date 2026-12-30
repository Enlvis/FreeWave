# FreeWave Privacy Policy

## In short

FreeWave has no servers of its own, no ads and no analytics. The people who make it don't receive your data.

## What stays on your device

Your songs, favorites, playlists, uploaded covers, listening history, downloaded lyrics, chosen language, equalizer settings, Jamendo key, Invidious server address and, if you sign in, your SoundCloud session and account name. The add music window reads the list of files only to show it to you. On a phone you remove them by uninstalling the app, and on a computer by deleting the .freewave folder in your home directory.

## Backup and import

You save the backup yourself, wherever you choose, and the app never sends it anywhere. It holds everything from the previous section, including your history and Jamendo key, but not your SoundCloud session. Still, don't share it publicly. When you import a playlist, titles and artists that aren't in your library go to SoundCloud and Audius as searches and, if you add its key, to Jamendo. Details of videos from YouTube links come from YouTube.

## Online music

Home downloads a list of popular songs from Audius. When you search, your query goes to SoundCloud, Audius, Internet Archive and, if you add its key, Jamendo. Services you play from or load covers from also see your IP address.

## Recommendations

The app learns on your device which genres and artists you like. It never sends that history anywhere. Audius only receives requests for popular songs in those genres and by those artists, and SoundCloud receives a request for songs similar to one you play from it. You can clear what it learned in Settings.

## SoundCloud account

You don't need to sign in to listen. If you do, you type your password on SoundCloud's own page and FreeWave doesn't see it. The app keeps the oauth_token session cookie on your device and sends it only to api-v2.soundcloud.com, to get your account name, likes and playlists. It changes nothing in your account. Signing out in Settings deletes the session from the device, while songs and playlists you already have stay.

## Rooms

A room connects devices through public Nostr relays that don't belong to FreeWave. Names, titles and commands are encrypted with the room code, so a relay can't read them. It sees your IP address and that you are connected to some room. People with the code see your name and what is playing. Messages are not stored.

## Lyrics

When you open lyrics, or the player on a TV, the app sends the title and artist to lrclib.net. The service also sees your IP address.

## YouTube, Spotify and Invidious

YouTube links, and SoundCloud links that can't join the queue, play in those services' own players, which may show ads and use cookies. The YouTube player uses YouTube API Services, under youtube.com/t/terms and policies.google.com/privacy. Spotify and YouTube links open those services. If you add an Invidious server, it receives your searches and IP address.

## TVs

The list of Chromecast TVs comes from Google Play services, which look for them on your Wi-Fi under Google's terms. The TV you choose receives the song's address, title, artist and cover. On iPhone, AirPlay does this.

## Discord

On a computer the app gives the running Discord app the title, artist and cover of the song and the number of people in the room, or just that FreeWave is open when no music plays. Discord shows this in your status. You can turn this off in Settings. Without Discord nothing is sent.

## Updates

When it starts, the app checks GitHub for a new version and downloads it from there. GitHub sees your IP address when it does.

## Permissions

The app uses the internet. On Android it asks for access to your music when you open the add music window, and keeps a playback service so it can play in the background. It opens only the pictures you choose.

## Contact

Questions and reports: github.com/Enlvis/FreeWave/issues. Don't paste tokens there. As of December 30, 2026.
