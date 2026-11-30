# Celium Music 0.7.0: phone test checklist

Install over 0.6.0. Likes, playlists, history and queue carry over.
To see the new onboarding: Settings > Your music > Change artists (or clear app data for the full first-run flow).
Tick what works. For anything broken, send a screenshot with the step number. About 20 minutes.

## 1. New colours (your reference)
- [ ] Background is cool white/grey. No lime or yellow anywhere.
- [ ] Accent (active tab, Play buttons, switches) is ocean blue-teal.
- [ ] Big cards and the player use only these glows: ocean, magenta-pink, indigo, sunset-orange, sea glass.
- [ ] Settings > Appearance > Accent colour: try Magenta, then back to Ocean. It changes instantly.

## 2. Home
1. Open the app.
   - [ ] Home appears straight away (saved copy), then refreshes once. Shelves don't pop in one by one or jump.
2. **Top picks for you**: cards with a 2×2 album collage and a coloured band.
   - [ ] Tap a card: a page opens with the songs, Play and Shuffle.
   - [ ] The ring ▶ on a card plays it directly.
3. **Quick picks**: rows of 4 with square art and a ⋮ button.
   - [ ] Tap "Quick picks ›" to see the full list; "▶ Play" plays all.
4. After playing a few songs: **Recently played** shows them; later **Your daily mix**, **Because you like X**, **New from your artists** appear.

## 3. Onboarding (Settings > Change artists, or first run)
- [ ] Language step: colour tiles in each script (हिन्दी, ਪੰਜਾਬੀ…), tick on picked ones.
- [ ] Artist step: real artist photos load in round bubbles.
- [ ] Tap an artist: 2–3 similar artists appear right after it.
- [ ] Search box finds any artist as you type (e.g. "sidhu").
- [ ] After Done, Home is ready (built while you picked).

## 4. Search
- [ ] Results appear while typing; no Search button needed. ✕ clears the field.
- [ ] Results: Top result card, Songs, Artists, Albums & playlists.
- [ ] Empty search shows Recent chips and Browse genre tiles.
- [ ] No swipe actions on search results.

## 5. ⋮ menus (instead of rows of buttons)
- [ ] Tap ⋮ on any song: sheet slides up with Play next, Add to queue, Add to playlist, Like, Start radio, Go to artist, Go to album.
- [ ] Add to playlist opens the playlist list directly; New playlist… works.

## 6. Queue
- [ ] Now playing card with a big **Add to playlist** button and Like.
- [ ] Shuffle / Repeat are icon buttons that light up when on.
- [ ] Each row has ⋮ (Move up, Move down, Remove). No three buttons per row.
- [ ] Autoplay songs are in their own "Autoplay · similar songs" section.
- [ ] Swipe right = play next; swipe left = remove with Undo.

## 7. Swipe feel
- [ ] Drag a row and let go: it slides back without the other side's colour flashing.
- [ ] Settings > Appearance > Swipe actions off: rows no longer swipe.

## 8. Playlist page
- [ ] Big cover (collage), name, song count, equal Play / Shuffle buttons.
- [ ] ⋮ at the top: Rename, Delete.
- [ ] Swipe right = Play next; swipe left = Remove from playlist (Undo works).

## 9. Artist page
- [ ] Full-width photo fading into the page, big name, ring ▶.
- [ ] Play / Shuffle buttons, Top songs (5, tap the title for all), albums, singles, "Fans might also like" circles.

## 10. Player
- [ ] Background glow from the curated colours (matches the cover's mood).
- [ ] Row under the controls: Like, Playlist, Queue. ⋮ next to the title opens the song menu.
- [ ] Settings > Appearance > Player background: Art glow / Blurred art / Plain all work.

## 11. Shuffle and autoplay
- [ ] Shuffle a playlist with several songs per artist: the same artist doesn't play twice in a row.
- [ ] Let the queue run out: autoplay songs fit your taste; songs you skipped a lot don't come back.

## 12. Settings > Appearance
- [ ] Theme: Light, Dark, Black (AMOLED), Follow system.
- [ ] Match album art: accent follows the playing song.
- [ ] Glass: Off / Subtle / Full. Font: Space Grotesk / Inter / System. Lyrics size.
- [ ] Switches spring across smoothly.
- [ ] Choices are kept after restarting the app.

## Not done yet
- Desktop sound (Windows build shows the UI but can't play).
- Downloads, Spotify / YouTube library import.
- Animated shader backgrounds (the glows are static gradients for now).
