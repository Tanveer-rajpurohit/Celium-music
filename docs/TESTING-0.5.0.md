# Celium Music 0.5.0: phone test checklist

Install the APK over the old one. Your queue, languages and guest session carry over.
Tick what works; for anything broken, send a screenshot with the step number.
About 15 minutes.

## 1. Restart remembers your music (F026)
1. Play any song, let it run past 1:00, then swipe the app away from recents.
2. Open the app again.
   - [ ] The bottom bar shows the same song: "Paused · tap ▶ to resume".
   - [ ] Tap ▶ and it continues from about where you left it, not from 0:00.

## 2. Swipe actions (F124)
1. On Home > Quick picks, swipe a song **right**.
   - [ ] A pink "Play next" strip shows while swiping, then "Playing next: …" appears at the bottom.
2. Open the player > Queue. Swipe an upcoming song **left**.
   - [ ] A red "Remove" strip shows, then "Removed from queue" with **Undo**.
   - [ ] Undo puts it back in the same place.

## 3. Full player (F023)
1. Tap the bottom bar, or swipe it up.
   - [ ] Big art, title, artist, ♡ Like, seek bar with times, ⏮ ⏯ ⏭, Shuffle, Repeat, Queue.
2. Drag the seek bar to the middle and let go.
   - [ ] Audio jumps there.
3. Swipe down on the player.
   - [ ] It closes.
4. Rotate the phone to landscape.
   - [ ] Art and controls sit side by side.

## 4. Tabs and Library (F052, F074–F078)
1. Use the bottom tabs: Home, Search, Library.
   - [ ] Each tab keeps its place when you come back. Tapping the current tab returns to its top.
2. Library > **+ New playlist** > name it "Test" > Create.
3. Long-press any song > **Add to playlist…** > Test.
   - [ ] "Added to playlist". Library > Test shows the song.
4. Inside Test, swipe the song left.
   - [ ] It's removed, and **Undo** brings it back.
5. Rename the playlist, then Delete it.
   - [ ] Both work and the changes stay after restarting the app.
6. Long-press a song > **Like**, or tap ♡ in the player.
   - [ ] It appears in Library > Liked songs.
7. Library > History.
   - [ ] Songs you played are listed under Today, with "skipped" on ones you skipped quickly.

## 5. Settings (F095, F092, F031)
Open it from the Settings button on Home or Library.
1. Languages: change them and tap Save.
   - [ ] Home refreshes with the new "… hits" mixes.
2. Region: pick India.
   - [ ] Charts on Home are for India.
3. Mobile data quality: set **Data saver**, then play a song on mobile data.
   - [ ] It plays. Diagnostics > Test playback shows a lower kbps.
4. Autoplay: turn it off and let a single song end.
   - [ ] Nothing plays after it.
5. About > Licenses.
   - [ ] The license text shows.

## 6. New look: fonts, light/dark, glass (F046–F049)
1. Check the headings ("Home", "Library").
   - [ ] They use the new Space Grotesk font. Lists use Inter.
2. Switch your phone between dark and light mode.
   - [ ] The app follows without restarting, and all text is readable in both.
3. Scroll Home so album art passes under the bottom bar and tabs.
   - [ ] On Android 13+, the bar and tabs look like glass: content bends and blurs behind them, not just a flat colour.
   - [ ] On Android 12 you get blur; on older versions a solid bar. Either is fine.

## 7. Still to confirm from before
- [ ] Lock the phone while playing: music continues, and the lock-screen ⏮ ⏯ ⏭ work.
- [ ] A song plays to the very end, then the next one starts by itself.
- [ ] Home in India: any junk left? List the titles.
- [ ] Do you see "From YouTube Music" or "Moods & genres" shelves?

## Known not done yet
- Drag to reorder the queue.
- Lyrics.
- Personal recommendations from your history (the data is being recorded now).
- Desktop sound (Windows player).
