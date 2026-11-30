# Celium Music 0.8.0: phone test checklist

Install over 0.7.0 (your data carries over). About 15 minutes. For anything broken, send a screenshot with the step number.

## 1. Stations (tap a song in the feed)
1. On Home, tap any single song (Quick picks, Recently played, a chart).
   - [ ] It plays, and Queue shows about **30** related songs under "Autoplay · similar songs".
2. Skip to the next song a few times.
   - [ ] The queue stays at about 30: one new song arrives for each one played.
3. Turn **Shuffle** on (player or queue).
   - [ ] Upcoming songs change to **new** related songs in random order, not the same list reordered.
   - [ ] The same artist doesn't play twice in a row.

## 2. Playlists and albums
1. Play a playlist or album with Play.
   - [ ] Songs play in order. Shuffle mixes that playlist only.
2. Let it reach its last 2 songs.
   - [ ] 30 suggestions get added after it, and the queue keeps going.

## 3. Home follows your listening
- [ ] After about 3 full songs, go back to Home: Recently played / Quick picks reflect them (updates quietly, no jumping).
- [ ] Open Home again after 30+ minutes: the picks are different from before.

## 4. Animated glow
- [ ] The player background slowly moves (soft colour blobs, fine grain). Android 13+ only; older phones get a still glow.
- [ ] Settings > Appearance > Reduce motion: the glow stops moving.

## 5. Screen motion
- [ ] Opening an album, artist or playlist slides in; Back slides out.
- [ ] The player rises from the bottom and drops back down.

## 6. Full-screen lyrics
1. In the player, scroll to Lyrics and tap **Full screen**.
   - [ ] Big lyrics on the moving glow, the current line bright and centred, following the song.
   - [ ] Scroll by hand: it stops following for a few seconds, then catches up.
   - [ ] Tap a line: the song jumps there. ⏮ ⏯ ⏭ work.

## 7. Not interested and sharing
1. ⋮ on a suggested song > **Not interested**.
   - [ ] It disappears from upcoming suggestions and doesn't come back on Home.
2. ⋮ > **Don't suggest {artist}**.
   - [ ] That artist stops appearing in suggestions. (Undo: Settings > Storage > Reset "Not interested".)
3. ⋮ > **Copy share link**, paste it in a chat.
   - [ ] A song.link URL that opens the song in any music app.

## 8. Library extras
1. Library > Playlists > **Import from link**. Paste a YouTube Music playlist link (Share > Copy link).
   - [ ] "Imported … · N songs" and the playlist appears with its songs.
   - [ ] A non-playlist link gives a clear message.
2. Library > **Your stats**.
   - [ ] Minutes, songs, plays; top artists and top songs; 7 days / 30 days / year / all time switch.

## 9. Desktop (Windows, optional)
1. Download `celium-music-windows-msi` from the latest GitHub Actions run, install VLC (64-bit), then Celium.
   - [ ] Songs play. Space = play/pause, Ctrl+→ / Ctrl+← = next/previous, media keys work.
   - [ ] Without VLC, the player says to install VLC.

## Not done
- Downloads for offline listening.
- Spotify import and YouTube account sign-in (playlist links work without an account).
- Equaliser, widget, Last.fm.
