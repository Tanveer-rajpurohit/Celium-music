# Celium Music: research

Date: 2026-11-29. Status: research only, nothing is built yet.

**Goal.** A personal music app for Android and desktop. It should feel like Apple Music. It brings together everything you have in YouTube Music and Spotify. It loads fast, plays at high quality, and uses real liquid glass (refraction), not plain frosted blur.

---

## 0. Decisions in short

| Question | Recommendation |
| --- | --- |
| Tech stack | **Kotlin Multiplatform + Compose Multiplatform** for Android, Windows, macOS and Linux. iOS can be added later from the same code. **Not Flutter** (reasons in section 6). |
| Liquid glass | **Kyant Backdrop** (`io.github.kyant0:backdrop`, Apache-2.0). It's a real refraction shader and works on Android, desktop, iOS and web. |
| Where audio comes from | YouTube Music through InnerTube, the same approach as Echo Music, Metrolist and SimpMusic. |
| Spotify | Used for **library import and metadata only**. Every track is matched to a YouTube Music track and played from there. We never stream audio from Spotify. |
| Lyrics | LRCLIB first, then fall back to others. |
| Font | **Space Grotesk** for display text, plus a calmer font for body text (section 6.3). |
| Plugins | Build the sources into the app behind one shared interface (modelled on Echo's API). Loading plugins at runtime can wait. |
| Account safety | **Two lanes:** the signed-in account only reads library, playlists and feed. Every song plays through an anonymous guest identity (section 7). |
| Feed | **Our own on-device recommendation engine** built from your listening history, fed by YouTube's radio/related endpoints, which work without signing in (section 8). |

---

## 1. Thirty AI-slop rules to avoid

"AI slop" means work that looks generated: generic, over-decorated, and nobody checked whether it actually works. These rules apply to design, writing and code.

### Design
1. **No purple-to-blue gradients** as the default "modern" look. Colour comes from the album art. The UI itself stays neutral.
2. **No glass on everything.** Glass goes only on controls that float over content: the tab bar, mini player, player controls and sheets. Lists and cards are solid.
3. **No uniform rounded-card grids.** Vary the shelves: hero, carousel, list, big tiles, quick picks. Each section should look intentionally different.
4. **No emoji used as icons**, and no mixed icon sets. Pick one family and use it everywhere.
5. **No drop shadow on every surface.** Show depth through layering and material.
6. **No random spacing.** Use a 4/8 pt scale. Every padding value comes from tokens.
7. **No more than about 3 font sizes per screen.** Hierarchy comes from weight and size, not colour.
8. **No grey placeholder boxes that pop in.** Show the dominant colour from the art first, then crossfade to the image.
9. **No spinners in the middle of the screen.** Show cached content right away and refresh it quietly.
10. **No bouncing on every element.** Motion should mean something (section 2.3).
11. **No light-mode-only or dark-mode-only screens.** Check contrast in both, including text that sits on glass.
12. **No layouts that are just a stretched phone screen** on desktop. Desktop gets a sidebar, hover states, keyboard shortcuts and a resizable queue panel.

### Writing
13. **No filler copy** like "Unleash your music journey" or "Seamlessly elevate…". Use plain labels: "Play", "Add to queue".
14. **No vague errors** ("Something went wrong"). Say what failed and what the user can do: "Couldn't load this song. Try another source."
15. **No faked features.** If a feature doesn't work yet, hide it. Don't show a stub.
16. **No fake numbers** ("10M+ songs", "99.9% uptime") anywhere in the app or README.
17. **No over-friendly assistant tone** in empty states. One short line is enough.

### Code
18. **No code we can't explain.** If neither of us understands a block, it doesn't get merged. Celium has the same rule in `AI-POLICY.md`.
19. **No copy-paste duplication across platforms.** Shared logic lives in `commonMain`.
20. **No god classes.** One ViewModel per screen, and MVI with one state class per screen, as in Celium's `COMPOSE.md`.
21. **No silent `catch (e: Exception) {}`.** Every failure gets logged and either shown to the user or recovered from.
22. **No hard-coded YouTube client versions scattered around the code.** Put them in one config file so they can be updated in one place.
23. **No unused dependencies** added "just in case". Every library should have a clear reason to be there.
24. **No speculative abstractions.** Write the interface when the second implementation arrives (sources are the one exception, see section 5).
25. **No comments that just repeat the code.** Comments explain *why*, for example why a client is skipped.
26. **No skipping, deleting or weakening tests** to make CI pass.
27. **No dead settings.** Every toggle must actually change behaviour.
28. **No unbounded caches, unbounded downloads or main-thread I/O.**
29. **No calling something "done" without testing it on a real device.** Run it on a phone and on Windows before saying it works.
30. **No large AI-written changes in one commit.** Keep commits small and focused, with a clear message.

---

## 2. Motion and design: getting the Apple feel

### 2.1 What Liquid Glass actually is (from Apple's WWDC25 "Meet Liquid Glass" session)
- **Lensing and refraction.** The glass bends what's behind it, strongest at the edges. Ordinary glassmorphism only blurs and scatters light. This is the visible difference between the two.
- **Specular highlights.** A thin bright rim that reacts to movement: drag, scroll and device tilt.
- **Adaptive tint.** The glass reads the brightness behind it and changes tint and contrast so labels stay readable. It can switch between light and dark on its own.
- **It stays out of the way.** Glass is a functional layer floating above the content. The content itself is never glass.
- **Motion and visuals are one thing.** Glass shapes morph. For example, a tab bar shrinks as you scroll and a button stretches into a menu.

### 2.2 How we build it
- **Kyant Backdrop** (github.com/Kyant0/AndroidLiquidGlass, Maven `io.github.kyant0:backdrop`, Apache-2.0). Since version 2.0 it targets Android, desktop JVM, iOS and wasm. The latest commit is from November 2026. Its model: the content is captured into a backdrop layer, and glass elements sample from that layer with a lens shader. It gives you primitives only. The catalog includes example `LiquidButton`, `LiquidSlider`, `LiquidToggle` and `LiquidBottomTabs` that we can learn from.
- **Android limits** (checked in its `Platform.kt`). Android 12+ gets blur through RenderEffect. **Android 13+ gets the full lens shader** through RuntimeShader. Older devices fall back to a plain tinted surface.
- **Where we use glass:** bottom tab bar, mini player, player control cluster, sheets and menus, the search field, the desktop sidebar header. That's all.
- **Performance rule.** Glass costs GPU time. Keep it to a few elements per screen and avoid it inside scrolling list items.

### 2.3 Motion rules
- Use **spring physics** (stiffness and damping) instead of fixed-duration easing. Interrupting an animation should feel natural.
- **Shared-element transitions:** the album art travels from the list into the player. Compose has `SharedTransitionLayout`.
- **Mini player to full player** is one continuous gesture that follows your finger and can be dragged back down.
- **Player background:** a slow, blurred, animated mesh made from the art colours, like Apple Music. Echo's compose branch has `WavyGrainyShader.kt` as a reference.
- **Lyrics:** the current line scales up a little and earlier lines fade. Word-by-word fill where the data supports it.
- Run at 120 Hz where supported. Animate with `graphicsLayer`, never by changing layout size every frame.

---

## 3. Good feed, top quality, very fast loading

### 3.1 Speed (target: home screen visible in under 1 s on a warm start, first sound in under 1.5 s)
1. **Local first.** Store everything (feed, library, playlists, lyrics) in a local DB (SQLDelight works on every platform) and render from the DB immediately. Refresh in the background (stale-while-revalidate). Celium already does this with its 6-hour feed cache.
2. **Load sources in parallel** and show each shelf as soon as it's ready. Celium does this too.
3. **Prefetch the next track.** While a song plays, resolve the next song's stream URL and fetch its first chunk. Pressing Next should start instantly.
4. **Cache resolved stream URLs** for each videoId until they expire. YouTube URLs carry an `expire=` parameter, usually about 6 h.
5. **Audio disk cache.** Media3 `SimpleCache` on Android with an LRU size limit. On desktop, use the same idea with our own cache. Replays cost nothing.
6. **Right-size images.** YouTube thumbnail URLs accept size parameters (`=w544-h544`). Request the size actually displayed. Extract the dominant colour once and store it.
7. **Startup.** Use Baseline Profiles and R8 on Android, and lazy initialisation for everything outside the first screen.
8. **Compose hygiene.** Stable keys in lazy lists, immutable state classes, no heavy work during composition.

### 3.2 Quality
- **What YouTube offers.** Opus (itag 251, about 160 kbps) and AAC (itag 140, 128 kbps) for everyone. Premium accounts can get higher-bitrate Opus (itag 774, about 256 kbps). Echo Music's `findFormat` picks the highest bitrate and prefers Opus. We should do the same, and the setting should allow different choices for Wi-Fi and mobile data.
- **Only the original audio track.** Echo filters on `isOriginal` to skip dubbed or auto-translated audio tracks.
- **Prefer the official song version** (ATV) over the music video (OMV) when both exist. Music videos often have intros or skits.
- **Loudness normalisation.** The YouTube player response includes `loudnessDb`. Apply gain so volume stays even between tracks.
- **Gapless playback and crossfade.**
- **About "320 kbps" and "lossless" extensions:** see section 7.4.

### 3.3 A good feed
- **The base is YouTube Music's personalised home** (requires a signed-in account), with our own layers on top:
  - **"Because you played X"** radios, built from local history.
  - **A Spotify taste layer.** Imported Spotify playlists and liked songs work as seeds and as shelves ("From your Spotify").
  - **Rediscover:** songs you played a lot months ago and haven't played lately.
  - **On-device "next up" logic**, like Echo Music's *Echo Brain*: keeps the queue going in a similar mood.
- **Remove duplicates across sources** (same ISRC, or the same normalised title, artist and duration). Filter out Shorts and non-music videos.
- Each shelf gets **its own layout** (rule 3).

---

## 4. The two Echo apps: what to learn and reuse

There are **two different projects called Echo**. Both are open source and both are written in Kotlin.

### 4.1 Echo by brahmkshatriya (github.com/brahmkshatriya/echo): the extension-based player
- **What it is:** an Android player where **every service is an extension**: YouTube Music, Spotify, local files, lyrics, trackers.
- **License:** the **Unabandon Public License**, which is GPL-3 plus a rule that derivative source must be public. Our repo is public, so we comply if we reuse code and keep the repo public with a GPL-3-compatible license.
- **What to take: the extension API design** (`common/` module). It splits capabilities into small interfaces: `HomeFeedClient`, `SearchFeedClient`, `TrackClient`, `AlbumClient`, `ArtistClient`, `PlaylistClient`, `PlaylistEditClient`, `LibraryFeedClient`, `RadioClient`, `LyricsClient`, `LoginClient`, `LikeClient`, `TrackerClient` (scrobbling), `DownloadClient`, `QuickSearchClient`. A source implements only the interfaces it supports. **This is the right shape for our multi-service design.**
- **Its `compose` branch** (updated October 2026) is a full rewrite in **Compose Multiplatform** targeting Android, desktop, iOS and web, using Kotlin 2.4 and Compose 1.13. This shows our chosen stack can carry a music app. UI pieces worth studying: `MiniPlayer`, `SquigglySlider`, `WavyGrainyShader`, `BetterNavDisplay`, `MorphingProgressIconButton`.
- **Watch out:** the public `echo-youtube-extension` repo is now just the template. The real extension code isn't public. A community wiki warns that Echo's Spotify extension **breaks Spotify's terms and has caused account bans in waves**.

### 4.2 Echo Music by iad1tya (github.com/EchoMusicApp/Echo-Music): the YouTube Music client
- **What it is:** an Android YouTube Music client, GPL-3.0. It's built on SimpMusic and Metrolist. The desktop version is a separate **Flutter** app.
- **What to take (code we can reuse directly under GPL-3):**
  - The **`innertube/` module**: the YouTube Music API client (search, browse, home, playlists, library, likes, queue, lyrics, suggestions).
  - **`YTPlayerUtils.kt`**, the most valuable file. It contains the stream resolution logic that keeps up with YouTube's changes:
    - It tries several **InnerTube clients** in order (TVHTML5, ANDROID_VR, IOS, VISIONOS…). It **skips WEB_REMIX for streams**, which returns cipher-protected formats, and uses it only for metadata.
    - **PoToken** generation (through a WebView on Android) plus a **cipher deobfuscator**.
    - It **checks the first 512 KB chunk** before handing the URL to the player, so a 403 moves straight to the next client.
    - Fallbacks after that: NewPipeExtractor, then the Piped API.
  - Lyrics modules: `lrclib`, `kugou`, `betterlyrics`, `paxsenixlyrics`.
  - Feature ideas: Echo Connect (pair phone and desktop over LAN, hand off playback), Odesli song.link sharing, pause on mute, resume on Bluetooth, Wi-Fi and mobile data quality settings.
- **Watch out:** the code has many feature modules and the `app/` module is large. Copy the pieces we need. Don't fork the whole app.

### 4.3 Other references
- **SimpMusic** (maxrave-dev/SimpMusic): a YouTube Music client for Android and desktop on **Compose Multiplatform**. It's the closest existing app to what we want. Study how it handles desktop playback and login (it uses a browser extension for desktop login).
- **Metrolist:** the upstream of much of Echo Music's player code.
- **Spotube** (KRTirtho/spotube, Flutter): pioneered "Spotify metadata, YouTube audio". Version 5 moved to metadata plugins (MusicBrainz and ListenBrainz).

---

## 5. Search and sources: YouTube Music without the bad parts, plus many services

### 5.1 How YouTube Music access works
There's no official API. Every client talks to **InnerTube**, the private API the YouTube Music website uses (`music.youtube.com/youtubei/v1/...`):
- `search`, `browse` (home, album, artist, playlist, library), `next` (radio and queue), `player` (stream formats), `music/get_search_suggestions`.
- **Sign-in** works by importing cookies from a WebView login. You then get your personal home feed, library, likes and history.

**"Without the bad parts":** no ads, background playback, no video unless you want it, no Shorts, real lyrics, a proper queue.

**The hard part is getting stream URLs.** In 2025–2026 YouTube made this harder: **PO tokens**, **SABR-only streaming** on some clients, and n-signature challenges. yt-dlp and NewPipe forks still break regularly. This is why Echo Music cycles through so many clients. **Plan for it:** keep stream resolution in its own module, keep client versions in one config file, and expect to update it every few weeks.

**On desktop** there's no Android WebView for PoTokens. Options: (a) rely on clients that don't need one (the ANDROID_VR or TVHTML5 path in Echo's chain), (b) embed a JS runtime or Chromium (JCEF/KCEF) to generate tokens, or (c) NewPipeExtractor, which is pure JVM and runs on desktop.

### 5.2 Spotify: get your collections in safely
- **Use the official Web API to read** your playlists, liked songs and saved albums, with your own Spotify developer app.
  - **Limits since February 2026:** a Development Mode app needs its **owner to have Spotify Premium** and allows **only 5 users**. That's fine for you and a friend. Extended quota is only for registered businesses with 250k+ monthly users.
- **Match every Spotify track to YouTube Music** by ISRC where available, otherwise by normalised title, artist and duration (±3 s). Store the mapping so each track is matched only once.
- **Never stream audio from Spotify.** Unofficial Spotify playback gets accounts banned.
- **Backup path** if Spotify's API gets worse: import an exported CSV (Exportify-style files) or a public playlist link.

### 5.3 Source design ("Celium sources")
Define our own `commonMain` interfaces modelled on Echo's split capabilities:

```
Source
├── HomeFeed, Search, QuickSearch, Track(stream), Album, Artist, Playlist, Radio
├── Library, Like, PlaylistEdit, Login
LyricsSource      (LRCLIB → BetterLyrics → KuGou)
MetadataSource    (Spotify import, MusicBrainz, Odesli)
TrackerSource     (Last.fm / ListenBrainz scrobbling)
```

Planned implementations, in order: **YouTube Music** (main), **local files**, **Spotify import**, **LRCLIB lyrics**, then **Last.fm / ListenBrainz**. Compile them into the app first. A runtime plugin system like Echo's can come later if we need it. Android loads DEX/APK and desktop would load JARs, so that work is real.

---

## 6. Super fast, real liquid glass, distinct sections, good fonts

### 6.1 Why Compose Multiplatform beats Flutter here
| | Compose Multiplatform | Flutter |
| --- | --- | --- |
| Liquid glass | **Kyant Backdrop: refraction lens on Android, desktop, iOS, web** | `liquid_glass_renderer` is **experimental**, Impeller only; Windows, Linux and web reported **unsupported** |
| Reuse from Echo, Metrolist, SimpMusic | **Direct.** It's all Kotlin, so the InnerTube, player and lyrics code drops straight in | Rewrite in Dart |
| Your experience | **You already wrote Celium in Kotlin** (MVI, Compose desktop, release CI) | New language |
| Proven for this kind of app | Echo (compose branch), SimpMusic, spmp | Spotube, Echo Music Desktop |
| Platforms | Android, Win/Mac/Linux (stable since 2023), iOS (stable since May 2025) | All |

**Conclusion: KMP + Compose Multiplatform.** Flutter's only real advantage here is a slightly more mature desktop ecosystem. Losing the liquid glass effect on Windows and rewriting all the YouTube code outweighs that.

**Playback per platform:** Android uses **Media3/ExoPlayer**, which gives background play, the media notification, Android Auto and caching. Desktop uses **VLCj** (Celium desktop already uses VLC) or an FFmpeg/GStreamer binding, behind a shared `Player` interface. Echo's compose branch uses its own `kmplayer` library, also worth a look.

### 6.2 Distinct section styles (each feels designed for its job)
- **Home:** full-width hero card (art + mesh gradient), then "Quick picks" as a dense 4-row grid, then big square carousels, then a "Rediscover" list with an oversized number style.
- **Search:** large glass search field, a genre/mood tile grid as the empty state, live results grouped as Top result / Songs / Albums / Artists.
- **Library:** segmented glass control (Playlists · Albums · Artists · Songs · Downloads), with a source badge (YT/Spotify/local) on every item.
- **Player:** edge-to-edge art with an animated background, glass control cluster, swipe up for lyrics or queue.
- **Desktop:** three panes (sidebar · content · queue/lyrics), compact density, keyboard shortcuts (space, ←/→, Ctrl+K search).

### 6.3 Fonts (both under the SIL Open Font License, free for apps)
- **Display:** **Space Grotesk**, for big titles, numbers and section headers. It has strong character, but don't use it for long text.
- **Body/UI:** **Inter** (or DM Sans, which Celium already ships) for lists, labels and lyrics. It's very readable at small sizes.
- Start with a type scale of Display 34 · Title 22 · Headline 17 · Body 15 · Caption 12, with tabular numbers for times.

---

## 7. Account safety: keep the account and playback in separate lanes

### 7.1 What the risk actually is
- **No public reports of Google accounts banned** for using Metrolist, InnerTune or Echo Music. Metrolist says it has received none, but it can't promise this will stay true (YouTube Vanced was shut down in 2022).
- **What actually happens in practice is IP- or visitor-level blocking**: "Sign in to confirm you're not a bot", 403 errors on streams, SABR-only responses. These hit the **device, IP and visitor ID**, not the account.
- **What Echo Music actually sends** (checked in `InnerTube.ytClient`, `YouTubeClient.kt`, `YTPlayerUtils.kt`):
  - It attaches the cookie only to clients marked `loginSupported`. Its two best stream clients (VISIONOS and ANDROID_VR 1.65.10) aren't marked, so they get **no cookie**.
  - But it gives them the **account's own `visitorData`** (saved at login), so those requests are still tied to the account.
  - Its **WEB_REMIX metadata request for every song carries the cookie**, and so does the TVHTML5 fallback.
  - It pings `videostatsPlaybackUrl`, so plays go into your YouTube history.
  - Net result: **every song played is linked to the account. We won't do that.**

### 7.2 The design: two lanes
| | **Account lane** (your real Google account) | **Playback lane** (anonymous guest) |
| --- | --- | --- |
| Used for | Library, playlists, likes, subscriptions, personal home feed, occasional edits (like, add to playlist) | **Every `player` request**, plus radio/related/search when the account isn't needed |
| Identity | Login cookie + `dataSyncId`, sent only with the **WEB_REMIX** client, the same one the website uses | **No cookie, no dataSyncId.** A random guest `visitorData` with its own PoToken |
| Volume | Low and human-paced: a feed refresh a few times a day, a library sync when opened, edits when you tap | Lazy: resolve a stream only when it's about to play (current + next song) |
| On failure | Back off and retry later. Never hammer | Switch client, then **rotate to a new guest visitor ID**, then fall back to NewPipeExtractor |

**The guest identity has to come from YouTube. We can't make it up.**
- `visitorData` is an encoded token issued by YouTube's servers. A random string we generate ourselves gets rejected.
- Getting a fresh one is a single cookie-less request (Echo's `YouTube.visitorData()` reads it from `sw.js_data`). We fetch one per guest session and store it.
- Echo Music measured it: **VISIONOS and ANDROID_VR 1.65.10 return full, playable streams with no login, but only when they're given a visitorData.** Without one they answer `LOGIN_REQUIRED`.
- IOS/IPADOS only serve about a 1 MiB preview (around 60 s), so they're last-resort clients.
- The guest visitorData must also match its PoToken and be used consistently in the header and the request body.
- These are Echo's November 2026 measurements. YouTube can change them at any time, so client choice stays in one config file.

**Rules that make this work:**
1. **The cookie never goes on a playback request.** Enforce it in code: the playback lane's HTTP client has no cookie store at all.
2. **Look exactly like a real client.** Copy the official headers and client versions (from one config file). No custom `User-Agent` like "CeliumMusic".
3. **No shared server or proxy.** Each install talks to YouTube from its own device. A central server would make every user look like one bot and link everyone together.
4. **Cache aggressively** (section 3.1) so we ask YouTube for less: resolved stream URLs until they expire, audio on disk, feeds in the DB.
5. **Never bulk-resolve streams.** Importing a 500-song playlist means 500 metadata rows, not 500 `player` calls.
6. **Store the cookie encrypted** (Android Keystore, or the OS keychain on desktop) and never log it.
7. **Optional, off by default: "Send my listening to YouTube".** This would make YouTube's own home feed learn from you, but it links playback to the account again. We don't need it if our own recommendation engine (section 8) is good.

### 7.3 Trade-offs of anonymous playback
- **Max quality is about 160 kbps Opus** (itag 251). The about-256 kbps Premium stream needs the account, so we give it up for safety.
- **Some videos refuse guests** (age-restricted, some region-locked or members-only). We show a clear "This song needs sign-in" message with a one-time "Play with my account" button. Off by default.
- **YouTube's own home feed stops learning from your listening**, because plays aren't reported. That's exactly why we build our own engine.
- **It's separate but not anonymous.** Both lanes share the device's IP, so Google could still link them in theory. The split mainly makes sure bot checks and throttling land on a throwaway guest ID instead of your account.

---

## 8. Our own recommendation engine (Spotify/Apple Music-style, runs on the device)

**Key point: YouTube's recommendation endpoints work without signing in.** Radio/automix (`next` with a seed), related tracks, artist pages and charts all work anonymously. So we can build a personal feed from **our own listening data** without sending any of it to YouTube.

### 8.1 Signals (stored locally, in the DB)
- Every play event: track, artist, album, source, timestamp, **how much was heard**, how it started (tapped, autoplay, search).
- **Strong positive:** like, add to playlist, repeat, completed play, searched for it.
- **Negative:** skipped in the first 30 s, "not interested", removed from playlist.
- **Seeds:** imported YouTube Music library + Spotify playlists, liked songs and top artists.

### 8.2 Taste profile
- **Affinity score for each artist and track** with time decay (half-life about 30 days), so recent taste counts more and old phases fade.
- Group artists into **2–6 taste clusters** by how often they're played together (same session or same playlist). These become the "Daily Mix" style shelves.
- Context: time of day and weekday ("morning" vs "late night" listening).

### 8.3 Finding new songs (candidates)
1. **Radio from your top tracks** (anonymous `next`): the main discovery source.
2. **New releases** from artists above an affinity threshold. Check their artist pages once a day ("Release Radar").
3. **Related artists** of your clusters, for discovery ("Discover Weekly").
4. **Charts and moods** for the region, used sparingly so things don't go stale.
5. **Your own forgotten favourites** (high affinity long ago, not played lately).

### 8.4 Ranking
```
score = affinity(artist, track) + freshness + context_match
        − played_recently − skip_penalty − overplayed_artist
```
- **Diversity rule:** no more than 2 songs by the same artist in a row in any shelf.
- **About 70% familiar, 30% new** in mixes. Tune it later from skip rates.
- Remove duplicates by ISRC or normalised title + artist + duration. Drop Shorts and non-music videos.

### 8.5 Shelves this produces
| Shelf | Built from |
| --- | --- |
| Quick picks | Top affinity × context (time of day) |
| Daily Mix 1–N | One per taste cluster: familiar + radio candidates |
| New for you | New releases from followed/high-affinity artists |
| Discover | Related artists' tracks you've never played |
| On repeat | Most played in the last 30 days |
| Rediscover | Old favourites not played in 60+ days |
| Your YouTube Music | Personal home feed from the account lane, refreshed a few times a day |
| From Spotify | Imported playlists matched to YouTube |

### 8.6 When it refreshes
- **Daily background job** (WorkManager on Android, scheduled task on desktop) rebuilds the candidate pool and the shelves, then stores the result in the DB, so Home opens instantly.
- **Small live updates:** liking or skipping changes the queue and Quick picks straight away.
- Start with the simple formula above. Consider embeddings or learned ranking only once we have weeks of real listening data.

---

## 9. Engineering foundations (the "proper professional" part)
- Same layout as Celium: `apps/android`, `apps/desktop`, `shared/` (UI + logic), `sources/` (one module per service), `docs/`.
- MVI with one state class per screen, Koin or a simple DI setup, SQLDelight, Ktor, kotlinx-serialization.
- CI: build plus unit tests on every PR. Signed release workflow (reuse Celium's `celium-release.yml` approach with separate `android-v*` / `desktop-v*` tags).
- A `CHANGELOG.md` and decision records in `docs/decisions/` (the "professional log").


## 10. Extra features (after the core works)
- **Unified library:** one view with source badges (YT/Spotify/local) and merged duplicates.
- **Lyrics:** synced, word-by-word, translation, and a full-screen karaoke mode.
- **Offline downloads** of playlists and albums, with smart storage limits.
- **Phone ↔ desktop handoff and sync** over LAN (Echo Connect idea). Later, an optional sync through a private GitHub gist or our own small server.
- **Scrobbling** to Last.fm / ListenBrainz, plus a yearly "Wrapped"-style recap from local history.
- **Sleep timer, equaliser, crossfade, gapless, playback speed for podcasts.**
- **Widgets** (Android home screen), a desktop **mini player** window, and media keys plus OS media controls (SMTC on Windows, MPRIS on Linux).
- **Song recognition** (Shazam-like). Echo Music has a `shazamkit` module.
- **Share via song.link** (Odesli) so friends can open songs in any app.
- **Smart playback:** pause when the volume is muted, resume when Bluetooth headphones reconnect, different quality settings for Wi-Fi and mobile data.

## Sources
- Echo (extension player): github.com/brahmkshatriya/echo, plus its `compose` branch and `echo-extension-template`
- Echo Music: github.com/EchoMusicApp/Echo-Music (read `innertube/`, `YTPlayerUtils.kt`, `AudioQuality`), plus its `320kbs-extension` and `lossless-extension` READMEs
- Kyant Backdrop: github.com/Kyant0/AndroidLiquidGlass, Maven `io.github.kyant0:backdrop`
- Flutter liquid_glass_renderer: pub.dev/packages/liquid_glass_renderer
- Apple "Meet Liquid Glass", WWDC25: developer.apple.com/videos/play/wwdc2025/219
- Compose Multiplatform 1.8.0 (iOS stable): blog.jetbrains.com/kotlin/2025/05/compose-multiplatform-1-8-0-released
- Spotify Development Mode changes: techcrunch.com/2026/02/06/spotify-changes-developer-mode-api-to-require-premium-accounts-limits-test-users
- YouTube SABR / PO token breakage: github.com/yt-dlp/yt-dlp/issues/16082, github.com/yt-dlp/yt-dlp/issues/13968
- Metrolist (no-ban statement, now on desktop and iOS): github.com/MetrolistGroup/Metrolist
- SimpMusic: github.com/maxrave-dev/SimpMusic · Spotube: github.com/KRTirtho/spotube
- LRCLIB: lrclib.net/docs
