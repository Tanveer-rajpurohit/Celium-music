# Progress log

Newest session first. Each entry: what changed, what's verified, what's next, blockers.

## Status
- Current build: **0.13.0** (versionCode 14), app name **Sona**. Test steps were given in chat.
- Feature counts: see `features.json` (partial = verified on desktop/unit tests, phone pending).

---

## 2026-12-01: Session 3 (continued: account sync, fast start, light theme)
**Done:** light theme + sea-glass accent as the default, light app icon; Home in ~2 s (was 6 s: parallel artist fetches, OkHttp 16 per host, early publish, start at launch; HomeFeedTest); YouTube Music sign-in (Android login page, cookie in Keystore-encrypted storage, account lane with SAPISIDHASH, never `player`) syncing liked songs, library playlists and personal home shelves, likes sent back, 429 backoff, sign-out wipes only account data; Spotify connect (PKCE, own client ID, Android redirect `sona://spotify-callback`, desktop loopback `127.0.0.1:43821`) importing owned playlists (Feb 2026 `/items` API) and liked songs with cached YouTube matches, top artists into favourites, 6-hourly auto sync; schema v6 (sources + match cache, migration checked on a v5 database). Tests: AccountClientTest, SpotifyAccountTest, AccountSyncTest (sign in, sync, like back, sign out, against mocked servers). Widget redrawn to match the theme (light card with cover glow / blurred cover in dark, accent play button, progress strip, like, compact 4x1 and large 4x2+); checked only as a mock-up, no emulator here.

**Not verified here:** real Google login and Spotify (accounts.google.com, spotify.com blocked from the cloud box); needs the phone and the user's Spotify client ID. Desktop YouTube: no login page; library arrives via Phone & PC sync. Desktop secrets are an encrypted file, not the OS keychain (F067 partial).

---

## 2026-12-01: Session 3 (continued: APK 0.12.0)
**Done:** app icon from the pixel planet (Android adaptive + desktop); genre tiles use a real cover from each genre; cover pulse off by default; format line removed; Daily Mixes from taste clusters, Discover Weekly, Release Radar, More like, time-of-day, Forgotten favourites (TasteMixesTest); official audio track for music videos (F024); JSON backup/restore with merge or replace, no tokens (BackupTest); shared-element morph for the merged bar; Wi-Fi phone↔PC sync: UDP discovery, 6-digit pairing, two-way library merge, handoff both ways (SyncServerTest end to end on localhost).

**Declined:** JioSaavn streaming (needs breaking their link encryption; also not lossless). Last.fm dropped by the user.

---

## 2026-12-01: Session 3 (continued: APK 0.11.0)
**Done:** YouTube Music lyrics fallback (LyricsPageTest), equaliser + bass boost (Android audiofx; VLC presets on desktop), fade between songs (fade out/in, not overlap), ListenBrainz scrobbling with the user's token (ListenBrainzTest), Spotify playlist/album import from a public link via the embed page + YouTube Music matching (SpotifyImportTest), multi-select language editor, Connections settings page.

**Not verifiable here:** open.spotify.com and api.listenbrainz.org are blocked from the cloud box; both need the phone. **Not done:** true crossfade (two players), YouTube / Spotify account sign-in and sync, Last.fm (needs API key), Google Drive backup (needs OAuth client).

---

## 2026-12-01: Session 3 (continued: APK 0.10.0)
**Done:** Mira welcome; feed guard (no history-only pages, retries, last good pages; HomeFeedTest); no feed cache, skeleton until fresh; 50-song Quick picks pool rotating each Home visit; 10-minute background rebuild; orbit animation without recomposition; bottom bar merges with the mini player on scroll; tap tab to top; speed + skip silence; stream format line; downloads (schema v5, ranged guest downloads, local playback, Library tab, buttons, storage settings); Android widget; minimal Celium-style Settings.

**Not done:** crossfade (needs a second player), more lyrics providers, YouTube/Spotify account sync, Spotify import, scrobbling, equaliser, Drive backup. Lossless stays excluded (SPEC §9).

---

## 2026-11-30: Session 3 (continued: APK 0.9.0, Sona redesign)
**User asked for:** imports past 100 songs, artist page from the player, less lag on first open, a feed that really refreshes, whole-playlist shuffle and an instant station shuffle that keeps original suggestions (A B A C), and a full redesign: Sona style for onboarding only, everything else like the Universe / Mira references, pixel sprites, no dot font, only song art in the player.

**Done**
- Fixes: playlist continuations (`browseAll`), shuffle the whole list, instant interleaved station shuffle, always-fresh Home + live Recently played, colour sampling off the UI thread, refresh on resume. Tests: ContinuationTest, updated PlayQueue/Playback tests.
- Redesign: app named Sona; dark lime palette, grain, Jersey 10 pixel titles (Doto removed); glass cards, lime pills, floating glass tab bar; Welcome/Language/Artist onboarding (Sona style, moodboard collage, B&W artist grid); Home with pixel orbit hero, glass mix cards, track rows with ♡, sprite moods; new player (song art only, cover tint, tappable artist); Search, Library, list pages, Queue, Settings restyled.

---

## 2026-11-30: Session 3 (continued: APK 0.8.0)
**User asked for:** feed song taps queueing only ~12 songs and shuffle just reordering them; queue should hold ~30 and grow one per song; playlists get suggestions at the end; Home should update as you listen, not once a day; then all remaining work (shaders etc.).

**Done**
- Stations: a single song tap starts a station (`QueueOrigin.Radio`), 30 ahead, topped up per song from a ranked pool; station shuffle fetches new related songs; lists get 30 suggestions when 2 are left. Tests: station size, related shuffle.
- Home rebuilds every 3 finished songs and when stale (30 min), guest pages cached 30 min, variety per rebuild.
- Animated mesh-glow shader (AGSL/SkSL, desktop test compiles it), screen transitions, full-screen karaoke lyrics.
- Not interested / Don't suggest artist, share link, import YouTube playlist by link, Your stats.
- Desktop: VLC playback (vlcj, untested here: no VLC on the cloud box), keyboard + media keys. CI uploads the APK and builds a Windows MSI. README.

**Not done:** downloads, Spotify import / YouTube sign-in, equaliser, widget, scrobbling, in-app updates.

---

## 2026-11-30: Session 3 (continued: APK 0.7.0, user feedback round)
**User asked for:** real artist photos in onboarding, search without the button, better onboarding/feed/artist/queue UI, no layout jumps when Home loads, ⋮ menus instead of row buttons, swipe without the other side flashing, Add to playlist from the queue/player, playlist swipe actions, no swipe in search, nicer switches, a real feed algorithm, Apple Music style, one glass design family, Echo-style customisation, and the reference colours (cool white, ocean blue-teal, magenta/indigo/sunset glows; no lime/yellow, no raw art colours).

**Done**
- `HomeFeed` builds Home in one go (saved copy shows instantly), `FeedRanker` ranks songs on the device, `SmartShuffle` spreads artists, autoplay re-ranked by taste. New shelves: daily mix, because you like X, new from your artists, recently played. Tests: FeedRankerTest (5), SmartShuffleTest (3).
- Design: `Glow` palette (ocean, magenta, indigo, sunset, sea glass) is the only colour source; art picks the nearest. One `ActionButton` (icon, no wrap), `ActionSheet` ⋮ menus, `CeliumSwitch`, `ListHeader`/`TopBar`, swipe fix.
- Screens rebuilt: Home, Search (live), Artist page, album/playlist/mix pages, Queue, Player actions, Library, onboarding (real photos, related artists), Settings with Appearance (theme incl. black, accent, match art, glass, player background, font, lyrics size, logo, breathing art, swipe, motion).

**Verified:** all unit tests; desktop screenshots of onboarding, Home, player. Photos, audio and lyrics need the phone (blocked from the cloud box). Checklist: `docs/TESTING-0.7.0.md`.

**Next:** animated shader glows, desktop playback (F018), downloads, Spotify/YouTube import.

---

## 2026-11-29: Session 3 (overnight batch, APK 0.6.0)
**User asked for:** player colours from the album art, real shuffle (new random order when it ends), see what plays next, tabs hide on scroll, swipe with a limit that springs back, favourite-artist onboarding with suggestions, consistent buttons with less bottom space, and the remaining features.

**Done**
- Swipe rows: rubber-band limit at 32% width, action at 22%, spring back on release. Quick picks are tap-only. Pill buttons share one style (shadow + rim); tabs slide away while scrolling down.
- Player rewrite: glow from cover colours (Coil bitmap, 24x24 sample, hue buckets, cached), one transport row (shuffle, prev, ring play, next, repeat), Up next pill, sleep timer chips, lyrics card, max width 560 dp.
- Shuffle starts on a random song; repeat-all with shuffle reshuffles at the end.
- Onboarding step 2: favourite artists with per-language suggestions plus guest search; "Made for you" shelf from them; editable in Settings.
- Search: live suggestions (250 ms debounce) and recent searches with Clear all.
- Lyrics from LRCLIB (get, then search), synced line highlight, tap to seek, "No lyrics" state.
- On-device recommender: personal Quick picks, On repeat, Rediscover from play history.
- Sleep timer (minutes or end of song, 10 s fade), queue reorder buttons, offline tag on Home.

**Verified:** full build + all unit tests; desktop screenshots of player (sleep chip, Up next, lyrics empty state) and search suggestions. Covers, lyrics and audio hosts are blocked from the cloud box, so colours, real lyrics and playback need the phone.

**Next:** design v2 motion and shaders (mesh-gradient/heat-glow backgrounds, grain, staggered entrances, shared-element art), desktop playback (F018), downloads, Spotify/YouTube library import.

---

## 2026-11-29: Session 2 (end: batch 0.5.0 built; design v2 brief for next session)
**Done in this batch (APK 0.5.0 built, checklist in `docs/TESTING-0.5.0.md`)**
- Queue and position remembered across restarts (F026). Swipe right = Play next, left = Remove with Undo (F124).
- Full player with seek bar (F023). Bottom tabs + Library: likes, local playlists, history, play events (F052, F074–F078).
- Settings: languages, region, Wi-Fi/mobile quality caps, volume levelling, autoplay, licenses (F095, F092, F031).
- Design v1 from the user's references (rondesignlab): grey studio background, white pills, art-blurred glow cards, lime tag, ring play button, glass tab bar/mini player (Kyant Backdrop), line icons, Space Grotesk/Inter/Doto fonts.

**Build environment note (cloud box only)**
- Maven Central here returns random false 404s (~50%). Fix: local retrying mirror `scratchpad/mirror/mirror.py` (port 8099) + `~/.gradle/init.d/local-mirror.gradle.kts` (routes Central/Google through it; Google limited to androidx/com.android/com.google). Start the mirror before building: `nohup python3 -I <scratchpad>/mirror/mirror.py <scratchpad>/mirror/cache &`. Nothing in the repo depends on it. CI on GitHub is unaffected.
- `pluginManagement` no longer lists the Gradle plugin portal.

**User feedback on design v1 → brief for design v2 (do this next)**
- v1 is "clean but has no taste". The user wants it end to end like the references, especially the **dark, moody ones**: deep blue/teal, a blurred hooded figure or photo behind floating glass, pink/orange heat glows, glass pills with real depth.
- Dot-matrix (Doto) only as an occasional accent, not forced everywhere.
- **Motion-led design**, studio level: spring physics, shared-element art transitions, parallax, cards that tilt and lift, a breathing glow behind the player, staggered shelf entrances.
- **Shaders:** animated mesh-gradient / heat-glow backgrounds with AGSL RuntimeShader on Android 13+ and Skia SkSL on desktop (same shader source through Compose `RuntimeShader`/`ShaderBrush`); grain/noise overlay; fallbacks below API 33. Study how top studios do it before building.
- Glass language must match the references: thick translucent pills, inner highlight rim, refraction.
- The user asked to compact the session before starting this.

---

## 2026-11-29: Session 2 (continued: better default feed, APK 0.4.0)
**User feedback:** the India default feed was "brainrot", not music. Also wants swipe right = play next, swipe left = remove. Added as F121–F124.

**Done**
- `isOfficial` on songs: ATV/OMV, or an artist link to a real YouTube Music artist page (user uploads come from personal channels). `MusicQuality.isGoodMusic` also drops shorts/reactions/slowed/8D/nightcore and compilations (mashup, jukebox, full album, collection, skit, lo-fi, remix). Applied to every feed shelf and to autoplay.
- `LanguageMixes`: "{Language} hits" built from seed artists' pages (credited songs only, no live versions, interleaved, max 4 per artist). Artist ids are looked up once and cached in `setting`. Seed list in `Languages.ALL` (9 languages).
- Region defaults (IN: Hindi + Punjabi + English) and a first-launch language picker.
- Quick picks now comes from the language mixes first; trending only tops it up.
- Autoplay falls back to feed songs when a radio has no official music.
- New `setting` table with migration `1.sqm` (v1 -> v2), tested by upgrading a v1 database.
- Commits are now authored by Tanveer-rajpurohit with Claude as committer (repo git config), so they stay Verified. The 14 earlier commits stay as Claude (a force-push to re-credit them was blocked). The local re-credited copy is on the local-only branch `backup/recredit-local`.

**Notes from the cloud box:** search filters (songs/albums/featured playlists) return nothing from this IP, and artist pages come back cut down (no Top songs). Curated playlists (F122) can only be checked on a phone.

**Next:** F124 swipe actions, remembering the queue and position after restart (F026), full player screen (F023).

---

## 2026-11-29: Session 2 (continued: queue + background playback, APK 0.3.0)
**Done**
- `PlayQueue` (immutable): start/playNext/add/remove/move/jump, repeat off/all/one, shuffle that keeps the current song and can be undone. 8 tests.
- `PlaybackController`: queue-driven playback, stream cache with expiry, early lookup of the next song, skips songs that can't play, autoplay radio when the queue ends (filtered: no podcasts, >10 min mixes, jukebox/mashup, duplicates; max 2 same artist in a row). 7 tests (the tests use their own scope because `advanceUntilIdle()` ignores `backgroundScope`).
- `RadioParser` + `GuestBrowse.radio()` (guest `next` endpoint, RDAMVM playlist). Fixture `radio_next.json`.
- Android: `PlaybackService` (Media3 MediaSessionService). One app-wide ExoPlayer with audio focus, pause on headphone unplug, network wake lock. The session's ForwardingPlayer sends Next/Previous to our queue.
- UI: now-playing bar with ⏮ ⏯ ⏭ and progress; Queue screen (shuffle, repeat, jump, remove); long-press → Play next / Add to queue; album/playlist tap plays from that song; Shuffle button on lists.
- APK 0.3.0 sent.

**Needs phone check:** background play with the screen off, notification/lock-screen buttons, autoplay quality on a home network.

---

## 2026-11-29: Session 2 (continued: default feed + search, APK 0.2.0)
**Done**
- `BrowseParser`: lenient InnerTube parser (carousels, lists, grids, playlists, search cards/sections, mood buttons). Drops podcasts, episodes and user profiles. Tested on 6 recorded guest responses in `sources/ytmusic/src/desktopTest/resources/fixtures/`.
- `GuestBrowse`: guest browse and search (WEB_REMIX, no cookie).
- `DefaultFeed` (SPEC §4): explore + charts + new releases, plus optional new-albums/moods pages (they 404 from some networks). Fetched in parallel, shelves emitted as ready, top chart playlist picked by score (not "Live" or genre charts). Max 2 same artist in a row and max 3 per shelf, de-duplicated across shelves. 8 tests.
- `TitleCleaner`: display-only removal of "(Official Music Video)", "| Visualizer" and similar.
- UI (simple for now; real design is F046+): Home feed shelves, album/playlist/artist/mood page, guest search, now-playing bar, back stack. Coil 3 for images.
- Debug APK 0.2.0 sent to the user.

**Notes**
- The guest home (`FEmusic_home`) for a new visitor is podcasts + a taste builder, so it's not used.
- On the cloud box, image hosts are blocked (art shows grey) and the user prefers not to approve more env changes from mobile. Don't request env changes; verify visuals on the phone.
- User feedback: current UI is fine as a placeholder; the full design pass comes later.

---

## 2026-11-29: Session 2 (continued: Diagnostics + phone APK)
**Done**
- `StreamResolver` (sources/ytmusic): tries `ClientConfig.GUEST_STREAM_CLIENTS` in order with the guest visitorData. Picks the highest-bitrate original audio (Opus wins ties). Probes the first 512 KB plus a late range at 1.1 MB (catches preview-only streams). Rotates the guest session once on a bot check. Reports every attempt. 11 tests, including one checking that no player body contains `onBehalfOfUser`.
- `AudioPlayer` interface: `ExoAudioPlayer` (Media3) on Android. Desktop is a stub until F018 (VLC).
- Debug-only **Diagnostics** screen (Home > Diagnostics): guest session, playback test on 3 songs with per-client results, live player state, network log with header names only.
- First theme tokens in `ui/theme/Tokens.kt` (colours, 4/8 spacing, 34/22/17/15/12 type).
- Bugs found through the screen and fixed: "The page needs to be reloaded" was read as an age gate ("p-age"), and probe failures showed as `-1` instead of the reason.

**Findings from the cloud box (desktop, Linux)**
- Guest `player` works: VISIONOS, ANDROID_VR and IOS all return OK with itag 251 (Opus). TVHTML5 returns "The page needs to be reloaded".
- The stream servers (`rrN---sn-xxxx.googlevideo.com`) change per request and can't be allowed one by one, so audio can only be confirmed on a real device. (Added `rr4---sn-2imeyn7r.googlevideo.com` to the env once; the next request used a different host.)

**Device test result (user's Android phone, mobile data, 18:37):** guest playback **works**.
- Blinding Lights and Shape of You: `VISIONOS: OK · itag 251 · probe HTTP 206 · late 206`, audio/webm 135–151 kbps, played 30 s+ with pause/resume working.
- Network log: `sw.js_data`, `player` and `googlevideo` requests carry only Origin/Referer/User-Agent (+ Range, X-Goog-Visitor-Id, X-YouTube-Client-*). No cookie or Authorization.
- `loudness n/a`: VISIONOS responses don't include `playerConfig.audioConfig.loudnessDb`. Handle this in F025 (loudness normalisation): look for another field or measure it.
- F007 now passing. F009 partial (still to confirm a full play-through and the start time).

---

## 2026-11-29: Session 2 (continued: F002–F008)
**Done**
- F002: Home screen placeholder. `scripts/desktop-smoke.sh` runs `./init.sh` on Xvfb + openbox, screenshots it, closes it via the window manager and checks for exit code 0.
- F004: `init.sh` reports a bad `JAVA_HOME`, a missing SDK, missing adb or no device.
- F005: `.github/workflows/ci.yml` runs `./gradlew build` on PRs and `ccr-*`/main pushes. First real run green (about 5 min).
- F006 (part): GPL-3.0 `LICENSE` (copied from Celium) and `CREDITS.md`.
- F007/F008: guest lane in `sources/ytmusic`: `ClientConfig`, `GuestHttpClient` (no cookie store + `NoCredentialsGuard`), `VisitorData`, `GuestSessionManager`, `Redact`, `NetworkLog`. SQLDelight `guest_session` table in `:shared`. `AppContainer` creates a guest session at launch.
- `scripts/mark.py` updates features.json. New status `partial` = verified on some platforms only.

**Important finding: playback can't be tested from this cloud machine**
- From here, YouTube returns `UNPLAYABLE "This video is not available"` for **every** client (VISIONOS, ANDROID_VR 1.65.10, TVHTML5, IOS, WEB_REMIX), even for top songs. Data-center IPs are blocked for `player`.
- Guest **search and browse work** from here (charts, home, search return full data), so feed and search features can be built and checked live.
- Audio streams come from `*.googlevideo.com`, which this environment cannot allow (wildcards are refused).
- So F009+ (stream resolution, playback) can be built and unit-tested with recorded responses here, but **must be confirmed on a real phone/PC on a home network**.

**Next:** F009 stream resolver (with recorded player responses as test fixtures), then the feed (F028+) and search (F035+), which can be verified live here.

---

## 2026-11-29: Session 2 (F001 skeleton)
**Done: F001 Gradle multiplatform skeleton (passing)**
- Gradle 9.9.3 wrapper, Kotlin 2.4.21, Compose Multiplatform 1.12.2, AGP 9.5.3. All pinned in `gradle/libs.versions.toml`.
- Modules: `apps/android` (AGP 9, built-in Kotlin), `apps/desktop` (Compose desktop), `shared` + `sources/{ytmusic,spotify,lyrics}` (KMP: `jvm("desktop")` + `com.android.kotlin.multiplatform.library`).
- `init.sh check` now also checks for the Android SDK (`ANDROID_HOME` or `local.properties`).
- Verified: a fresh clone with `ANDROID_HOME` set runs `./gradlew build` successfully (both apps, all tests, lint). There are no inline versions in module builds.

**Environment**
- Created a "Celium" cloud environment that allows `dl.google.com` (Google Maven + SDK) and `music.youtube.com`.
- Android SDK installed at `/opt/android-sdk` (platform 37, build-tools 37). `local.properties` is git-ignored.
- One Gradle deprecation warning (`Configuration.setVisible`) comes from a plugin, not our scripts.

**Next:** F002 (desktop window opens on Home), F003 (Android install; needs a real device).

---

## 2026-11-29: Session 1 (planning)
**Done**
- Research: `docs/research/RESEARCH.md` covers the stack, liquid glass, Echo / Echo Music analysis, YouTube + Spotify access, the two-lane account safety rule and the recommendation engine.
- `SPEC.md`: scope, stack, default no-account feed, two-lane rule, data model, security, exclusions.
- `features.json`: 120 features with end-to-end steps, all `failing`.
- `CLAUDE.md` (rules + commands), `PROGRESS.md`, `init.sh`.

**Decisions**
- Kotlin Multiplatform + Compose Multiplatform. Not Flutter, because there's no liquid glass on Windows and we'd have to rewrite the YouTube code.
- Playback is always guest. The account is only used to read the library and playlists.
- The default feed is built from guest YouTube Music browse (home, charts, new releases, moods) so it works with zero accounts.
- The license will be GPL-3.0 (we reuse Echo Music's GPL code).

**Next**
- F001: Gradle multiplatform skeleton. Pin versions, create the modules from SPEC §3.
- Then F002/F003 (init.sh runs the desktop and Android apps), then the playback-lane features F007–F016.

**Open questions / risks**
- PoToken generation on desktop (no WebView): test whether the VISIONOS / ANDROID_VR guest path needs one. Otherwise fall back to NewPipeExtractor (F016).
- YouTube client versions are gated server-side and change often. Keep `ClientConfig.kt` easy to update.
