# Celium Music

A music app for Android and desktop that plays YouTube Music **as a guest**: feed, search and playback work with no account. Built with Kotlin Multiplatform and Compose Multiplatform. GPL-3.0.

## What it does
- **Home** built on your device: Top picks (language mixes, Made for you, Your daily mix, Because you like…), Quick picks, Recently played, New from your artists, charts, moods. Ranked from your listening; nothing is sent anywhere.
- **Stations:** tap any song and it keeps playing related songs (about 30 queued, one added per song). Shuffle in a station brings in new related songs; in a playlist it shuffles the playlist and spreads artists apart.
- **Search as you type**, artist pages, albums, playlists.
- **Library:** likes, local playlists, history, listening stats, import a YouTube / YouTube Music playlist from its link.
- **Player:** animated art-coloured glow, synced lyrics (LRCLIB), sleep timer, queue with ⋮ actions, swipe right = play next, swipe left = remove.
- **Appearance settings:** light / dark / black, accent colours or "match album art", glass level, player background, fonts, lyrics size.

Your Google account is never used for playback. Not affiliated with Google or YouTube.

## Install
- **Android (8.0+):** download `celium-music-android-debug` from the latest successful [Actions](../../actions) run and install the APK.
- **Windows:** download `celium-music-windows-msi` from the same run. Desktop playback needs [VLC media player](https://www.videolan.org/vlc/) (64-bit) installed.

## Build from source
Requirements: JDK 21, Android SDK (API 37) for the Android app.

```
./init.sh check            # verify prerequisites
./init.sh                  # run the desktop app
./init.sh android          # build, install and launch on a connected device
./init.sh test             # unit tests
./gradlew :apps:android:assembleDebug
./gradlew :apps:desktop:packageMsi   # Windows installer (run on Windows)
```

Project docs: `SPEC.md` (what and why), `PROGRESS.md` (session log), `features.json` (feature checklist), `CREDITS.md` (third-party code and licences).

## Desktop shortcuts
Space play/pause · Ctrl+→ next · Ctrl+← previous · Ctrl+↑/↓ seek ±10 s · keyboard media keys.
