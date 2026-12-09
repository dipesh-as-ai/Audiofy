# Audiofy: free offline music app for Android

**Every song. Offline. In seconds.**

This is the official GitHub repository of **Audiofy**, with every release, the latest APK and the project's issues and discussions. Website: [dipesh-as-ai.github.io/Audiofy](https://dipesh-as-ai.github.io/Audiofy/).

Search any song or paste any playlist link. Audiofy downloads every track to your Android phone, with titles, artists and cover art, so your music plays anywhere: subway, flight, dead zone.

Free · No account · No ads · Android 8.0+

## ⬇️ Download

**[Download Audiofy.apk (latest)](https://github.com/dipesh-as-ai/Audiofy/releases/latest/download/Audiofy.apk)**

Website: **https://dipesh-as-ai.github.io/Audiofy/** · All versions, release notes and checksums: [Releases](https://github.com/dipesh-as-ai/Audiofy/releases)

## Install

1. Open the download link above **on your Android phone**.
2. Open the downloaded `Audiofy.apk`. If asked, allow **Install unknown apps** for your browser. Android asks this for any app installed outside the Play Store.
3. Tap **Install**, open Audiofy, and search your first song.

**Updating:** download the latest APK and install it over the old one. Your library and playlists stay.

## Features

- **Starts from your taste:** on first open, pick your languages (Hindi / Bollywood, Punjabi, South Indian, International / English, K-Pop, Japanese / Anime) and a few favourite artists. Recommendations and the songs that play next stay in your languages, plus the ones you mostly listen to. Change it any time in Settings
- **Home made for you:** your 6 most-played playlists on top (Liked Songs first), then *Made for you*, *New songs for you* from your favourite artists, and songs like the ones you played
- **No slop:** karaoke, type beats, hour-long loops, jukeboxes, reactions, ringtones, Shorts and slowed/sped-up copies never show up in recommendations
- **Stream any song:** play it right away without downloading. Heart it, add it to any playlist, or download it whenever you like
- **Similar songs up next:** a song played on its own is followed by related songs, without end. Playlists still play in order
- **Under the lyrics:** *Other versions* of the playing song (original, slowed, sped up, remix, live) and *Similar songs*: different songs only, never slowed or sped-up copies
- **Explore that learns you:** picks from the song you're playing, the one before and your favourites, sorted into Hindi, English, Phonk and more. Songs you've heard never come back, refresh brings new ones, and it keeps loading as you scroll. **View all** on any row opens an endless list of songs like it. Category chips (Pop, Hip-Hop, Bollywood, Punjabi, Lo-fi, Chill, Workout, Party, Romance, Sad, Focus, Phonk, K-Pop, EDM, Rock) show the top songs and playlists of each, with no slowed or reverb copies
- **Search that knows you:** half-typed words complete to what people mean ("peo" finds "People"), unrelated results drop out, and your favourite artists, past searches and picks come first
- **Whole playlists, one tap:** paste a link and every track downloads in parallel (up to 5 at once). Cancel any download, or keep downloads to Wi-Fi only
- **Offline library:** files land in `Music/Audiofy`, organized by playlist, fully tagged
- **Your Library:** your playlists, All songs, Downloaded, On this phone, and browsing by artist and album. Make your own playlists, drag songs into any order, and play or shuffle in one tap. Sort All songs, Downloaded and On this phone by title, artist, date added, plays or length
- **Search that checks your library first:** songs already on your phone show at the top, and Hinglish spellings or small typos ("kesaria", "arjit") still find the song
- **Plays well offline:** recently streamed songs are kept on the phone (up to 512 MB), and with no connection playback waits instead of skipping
- **Lyrics you can trust:** only lyrics of the exact song and artist, in the song's own language; tap refresh if they're ever wrong
- **Back up your library:** save your playlists, likes and languages to a file, and restore them on a new phone or after a reinstall
- **Share playlists and songs:** send a link, and your friend gets the exact same songs in one tap
- **Updates inside the app:** one tap downloads, checks and installs the newest version
- **Lyrics for almost every song:** synced lyrics that scroll with the music, even for sped-up and Nightcore versions
- **Seven looks:** Purple, Midnight, Paper, Forest and Mint in frosted glass, plus solid Forest (green + black) and solid Midnight (white + black) with flat colours
- **Equalizer**, sleep timer, lock-screen and Bluetooth controls, background playback
- Picks up the music already on your phone too

## Is it safe?

- Asks only for what a music player needs: audio/storage access, notifications, network.
- No trackers, no analytics, no account. Reviews, bug reports and crash reports are sent **only when you tap Send**, with just the app version, Android version and phone model attached.
- Once a day the app checks GitHub for a newer release so it can show an Update button. It sends nothing about you.
- Every release is signed with the same key, and the APK's **SHA-256** is published in the release notes. To verify:
  - Windows: `certutil -hashfile Audiofy.apk SHA256`
  - macOS/Linux: `shasum -a 256 Audiofy.apk`
- Signing certificate SHA-256: `3292a0d5b323571c2f838942c83af137efbb1722d4f31fd9f3a0716e01897529`

## Feedback

- In the app: **Settings → About & feedback** (no account needed)
- Bugs and ideas: [GitHub Issues](https://github.com/dipesh-as-ai/Audiofy/issues/new/choose) · Questions: [Discussions](https://github.com/dipesh-as-ai/Audiofy/discussions)
- Growth numbers: [metrics/](metrics/README.md)

## Build from source

Requires JDK 17 and the Android SDK.

```bash
cd android
./gradlew assembleDebug          # debug build
./gradlew testDebugUnitTest      # unit tests
```

Release builds are signed with a private key, which `android/keystore.properties` (not in git) points at.

---

Download only music you have the right to. Audiofy is an independent app and is not affiliated with any music service.
