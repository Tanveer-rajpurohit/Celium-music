# Celium Music 0.6.0: phone test checklist

Install over 0.5.0. Your queue, likes, playlists and history carry over.
Tick what works. For anything broken, send a screenshot with the step number.
About 20 minutes.

## 1. Swipe has a limit and springs back
1. Home > Quick picks is now tap-only. Open Library > any playlist, or the Queue.
2. Drag a song slowly left and keep dragging.
   - [ ] It stops moving at about a third of the width (it feels stretchy, not endless).
   - [ ] Let go before the halfway mark: it springs back and nothing happens.
   - [ ] Drag past the mark and let go: the action runs, then the row springs back.

## 2. Buttons and spacing
- [ ] All round buttons (Search, Settings, player controls) look like the same glass style.
- [ ] Pill buttons (Play, Shuffle, Save) have the same shape and shadow everywhere.
- [ ] No big empty area at the bottom of Home, Library or the player.

## 3. Tabs hide while you scroll
1. On Home, scroll down.
   - [ ] The tab bar slides away and only the mini player stays.
2. Scroll up a little.
   - [ ] The tabs come back.

## 4. Player follows the album art
1. Play songs with very different covers (a bright pop cover, a dark rap cover).
   - [ ] The player background takes its colours from each cover and changes when the song changes.
2. Check the controls row: Shuffle, ⏮, ▶ (ring), ⏭, Repeat in one line.
   - [ ] Nothing is cut off, on both portrait and landscape.

## 5. Shuffle really shuffles
1. Open a playlist or album and tap **Shuffle**.
   - [ ] The first song is not always the first one in the list, and the order is random.
2. In the player, turn Repeat to **all** with Shuffle on, and skip to the end of the queue.
   - [ ] It starts again in a **new** random order, not the same one.
3. Turn Shuffle off.
   - [ ] Upcoming songs go back to the original order.

## 6. What's playing next
1. In the player, look under the controls.
   - [ ] An **Up next** pill shows the next song and how many are queued.
2. Tap it.
   - [ ] The queue opens. Use the ↑ ↓ buttons to move a song.
   - [ ] The new order is what actually plays.

## 7. Sleep timer
1. In the player, tap **Sleep timer** > **15**.
   - [ ] The chip shows "Sleep: 15 min" and counts down.
2. Tap it again > **Song end**.
   - [ ] Music fades out and stops when the current song ends. **Off** cancels it.

## 8. Lyrics
1. Play a well-known song (for example a Sidhu Moose Wala or Arijit Singh hit).
   - [ ] Scroll down in the player: a Lyrics card shows the words.
   - [ ] If the lyrics are synced, the current line is highlighted and moves with the song.
   - [ ] Songs with no lyrics say "No lyrics for this song." instead of loading forever.

## 9. Favourite artists (onboarding)
1. Settings > Favourite artists > **Change favourite artists**.
   - [ ] Suggestions show for your languages (Punjabi shows Sidhu Moose Wala, Karan Aujla, and others).
   - [ ] You can search and add any artist.
2. Tap **Continue with N** and go back to Home (it reloads by itself).
   - [ ] A **Made for you** shelf appears with songs from those artists.

## 10. Search
1. Search tab > type "sidhu".
   - [ ] Suggestions appear as you type.
2. Search for something, go back, open Search again.
   - [ ] Your recent searches are listed. **Clear all** removes them.

## 11. Personal shelves
After you have played 8 or more songs fully over a day or two:
- [ ] Home shows **Quick picks** made from your history, and **On repeat** once you replay songs.
- [ ] Songs you skip early twice stop showing in Quick picks.

## 12. Offline
1. Turn on airplane mode and open Home.
   - [ ] A lime "Offline · showing saved feed" tag shows, and the saved feed is still there.
   - [ ] Playing a song gives a clear error, not a frozen screen.

## Still to confirm from 0.5.0
- [ ] Lock-screen ⏮ ⏯ ⏭ work, and music continues with the screen off.
- [ ] A song plays to the end and the next one starts by itself.
- [ ] Any junk left on the India Home feed? List the titles.

## Not done yet
- Desktop sound (the Windows build shows the UI but can't play yet).
- Downloads for offline listening.
- Spotify and YouTube library import.
- Animated shader backgrounds (planned next).
