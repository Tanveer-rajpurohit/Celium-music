# Celium Music: specification

Version 0.1 · 2026-11-29 · Status: approved for scaffolding, no features built.
Background research: [docs/research/RESEARCH.md](docs/research/RESEARCH.md).

## 1. What we are building

A personal music app for **Android and desktop** (Windows first, then macOS and Linux). It feels like Apple Music and plays music from YouTube Music.

**Core promise:** open the app, see a great feed, play any song. **No account is needed for any of that.** Signing in to YouTube Music or importing from Spotify is optional and only brings in your own playlists, likes and library.

### Goals
1. **Works with zero accounts.** The default "Celium feed" shows good songs, new songs, charts and moods. Search and playback work as an anonymous guest.
2. **Never risk the user's account.** Playback always uses a guest identity issued by YouTube. The account is used only to read your library and playlists (the two-lane rule, §5).
3. **Fast.** Warm start shows Home in under 1 s. First sound plays under 1.5 s after a tap. Next track starts instantly.
4. **Apple-quality feel.** Real liquid glass (refraction), spring motion, distinct section layouts, Space Grotesk + Inter.
5. **Gets personal over time.** An on-device recommendation engine learns from what you play, whether or not you're signed in.

### Non-goals (excluded, see §9)

## 2. Users and scope

- **Users:** the two of us plus a few friends. Personal use, not on any store.
- **v1 scope (P0 + P1 in `features.json`):** guest playback, default feed, search, player, queue, library, playlists, YouTube Music account sign-in (read library), local recommendation engine, lyrics, liquid glass UI, mobile + desktop layouts, accessibility, errors and empty states.
- **v1.1 (P2):** Spotify import, downloads, desktop extras.
- **Later (P3):** the extra features from research §10.

## 3. Tech stack

| Layer | Choice | Why |
| --- | --- | --- |
| Language | Kotlin (Multiplatform) | We know it from Celium. Echo Music's YouTube code is Kotlin |
| UI | Compose Multiplatform (Android + desktop JVM) | One UI codebase. Proven by Echo's compose branch and SimpMusic |
| Glass | Kyant Backdrop `io.github.kyant0:backdrop` | Real refraction lens on Android and desktop |
| Architecture | MVI: one immutable `State` + one sealed `Event` per screen | Same as Celium `COMPOSE.md` |
| DI | Manual constructor injection (`AppContainer`); move to Koin only if it grows | Fewer dependencies, easy to follow |
| Network | Ktor client + kotlinx-serialization | Multiplatform |
| Database | SQLDelight (SQLite) | Multiplatform, typed SQL |
| Images | Coil 3 | Multiplatform, disk cache |
| Playback (Android) | Media3 ExoPlayer + MediaSessionService + SimpleCache | Background play, notification, cache |
| Playback (desktop) | VLCj behind a shared `AudioPlayer` interface | Celium desktop already uses VLC |
| YouTube | Own `sources/ytmusic` module, adapted from Echo Music's `innertube` (GPL-3.0) | Most up-to-date InnerTube client |
| Stream fallback | NewPipeExtractor (pure JVM) | Works on desktop where there is no WebView |
| Lyrics | LRCLIB, then BetterLyrics, then KuGou | Free, synced |
| Fonts | Space Grotesk (display), Inter (body), both under the SIL Open Font License | Distinct + readable |
| Build | Gradle with a version catalog (`gradle/libs.versions.toml`) | Pin exact versions when scaffolding |
| Android | minSdk 26, target latest. Full lens glass on 13+, blur on 12, tinted fallback below | |
| Desktop | JDK 21, packaged with Compose `nativeDistributions` (MSI first) | |
| License | GPL-3.0 (required because we reuse GPL code). Repo stays public | |

### Module layout
```
apps/android/        Android entry, MediaSessionService, ExoPlayer, Keystore
apps/desktop/        Desktop entry, window, VLCj player, OS media keys, keychain
shared/              commonMain UI, screens (MVI), theme, glass components, DB,
                     repositories, recommendation engine, AudioPlayer interface
sources/ytmusic/     InnerTube client, guest sessions, stream resolver, parsers
sources/spotify/     Spotify Web API import (PKCE) + track matcher
sources/lyrics/      LRCLIB / BetterLyrics / KuGou
docs/                research, decisions/ (ADRs), release notes
```

## 4. The default "Celium feed" (no account needed)

Every row comes from **guest** YouTube Music requests (verified in Echo Music: `browse` and `search` send no login unless you ask for it).

| Shelf | Source (guest) | Refresh |
| --- | --- | --- |
| Hero: today's pick | Top new release or trending track, with art and a colour gradient | Daily |
| Quick picks | Guest `FEmusic_home` quick-picks for the region; personal ones once there's history (§6) | 6 h |
| New releases | `FEmusic_new_releases_albums` | Daily |
| Top songs · {region} | `FEmusic_charts` (top songs) | Daily |
| Trending | `FEmusic_charts` (trending / videos), filtered to music | Daily |
| Moods & genres | `FEmusic_moods_and_genres`: tiles open mood playlists | Weekly |
| Fresh in {genre} | Genre playlists for 3 rotating genres | Daily |
| Global top | Global chart | Daily |
| Celium radio mixes | Radio (`next`) seeded from today's top chart songs, mixed and deduplicated | Daily |

- **Region** comes from the device locale and can be changed in Settings.
- **Optional onboarding:** pick a few genres or artists. It can be skipped and the feed still works. Picks seed the radio mixes.
- **Mix in personal shelves:** once there's local history, personal shelves (§6) slot in above the generic ones.
- **Quality filters on every shelf:** music only (no Shorts or podcasts), original audio, prefer the official song version over the music video, remove duplicates, at most 2 tracks per artist in a row.
- **Caching:** the feed is stored in the DB and shown instantly, then refreshed in the background (stale-while-revalidate).

## 5. The two-lane rule (security-critical)

| | Account lane | Playback lane |
| --- | --- | --- |
| What | Library, playlists, likes, personal YT home, edits the user taps | **Every `player` request**, plus guest browse/search/radio |
| Identity | Cookie + SAPISIDHASH + dataSyncId, WEB_REMIX client only | **No cookie.** A guest `visitorData` issued by YouTube + its PoToken |
| HTTP client | `AccountHttpClient` (cookie store) | `GuestHttpClient`: **no cookie store exists**, enforced by a unit test |
| Volume | Human-paced: sync on open, feed refresh at most every 6 h | Lazy: current + next track only |

- **Guest sessions:** fetch a fresh `visitorData` from YouTube with a cookie-less request and pair it with a PoToken. Rotate to a new session on repeated 403s, `LOGIN_REQUIRED` or bot checks, and at least every 24 h.
- **Stream client order:** VISIONOS, then ANDROID_VR (current pin), then TVHTML5 guest, then NewPipeExtractor, with IOS last (preview only). Lives in a single `ClientConfig` file.
- **Probe the first chunk** before handing a URL to the player. A 403 moves to the next client.
- **Age-restricted or sign-in-only songs:** show "This song needs sign-in". There's an off-by-default per-song "Play with my account" button.
- **Never report plays to YouTube** in v1.

## 6. Recommendation engine (on device)

- **Signals:** `PlayEvent` (ms heard, completed, skipped < 30 s, start reason), likes, playlist adds, searches, "not interested".
- **Affinity:** score per artist and track with a 30-day half-life decay.
- **Clusters:** 2–6 taste clusters from co-play.
- **Candidates:** radio from top tracks, new releases by high-affinity artists, related artists, charts, forgotten favourites.
- **Rank:** `affinity + freshness + context − recent − skips − overplayed`. Mixes are about 70% familiar and 30% new.
- **Personal shelves:** Quick picks (personal), Daily Mix 1–N, New for you, Discover, On repeat, Rediscover.
- **Rebuild schedule:** a daily background rebuild (WorkManager / desktop scheduler) plus live queue updates on like or skip.
- **Starting state:** with no history, the engine uses onboarding picks, then the default feed.

## 7. Data model (SQLDelight)

| Table | Key fields |
| --- | --- |
| `track` | id (videoId), title, artistIds, albumId, durationMs, thumbnailUrl, dominantColor, isExplicit, isVideo, isrc? |
| `artist` | id (channel/browseId), name, thumbnailUrl |
| `album` | id (browseId), title, artistIds, year, thumbnailUrl |
| `playlist` | id, title, source (`local`/`ytmusic`/`spotify`), remoteId?, thumbnailUrl, updatedAt |
| `playlist_track` | playlistId, trackId, position, addedAt |
| `library_item` | itemType, itemId, source, savedAt |
| `like` | trackId, likedAt, syncedToRemote |
| `play_event` | id, trackId, startedAt, msPlayed, completed, skippedEarly, startReason |
| `affinity` | entityType (`artist`/`track`), entityId, score, updatedAt |
| `feed_shelf` | id, kind, title, position, builtAt, expiresAt |
| `feed_item` | shelfId, itemType, itemId, position |
| `guest_session` | id, visitorData, poToken, createdAt, lastUsedAt, blockedAt? |
| `stream_cache` | trackId, itag, url, expiresAt, guestSessionId |
| `account` | id, displayName, avatarUrl, dataSyncId, cookieRef (pointer to encrypted store, **never the cookie itself**), lastSyncAt |
| `source_mapping` | sourceType, sourceId, trackId, confidence, matchedAt |
| `lyrics_cache` | trackId, provider, synced, lrcText, fetchedAt |
| `queue_item` | position, trackId, origin |
| `setting` | key, value |

## 8. Security and privacy

- **Cookie storage:** the YouTube cookie lives in Android Keystore-backed encrypted storage or the desktop OS keychain (Windows Credential Manager / macOS Keychain / Secret Service). Never in the DB, prefs or logs.
- **Separate HTTP clients** for the two lanes. A test fails the build if the guest client can send a `cookie` or `Authorization` header.
- **Log redaction:** `sig`, `signature`, `pot`, `n`, `SAPISID`, cookies and tokens are stripped from logs and crash reports.
- **Spotify:** OAuth PKCE (no client secret shipped). The user supplies their own Spotify client ID. Tokens go in the same encrypted store.
- **No telemetry**, no analytics, no backend server, no proxy. The app talks only to YouTube, Spotify, the lyrics providers and GitHub (update check).
- **Release builds:** the update check uses HTTPS only. Release APKs and installers are signed. Signing keys are never committed.
- **Sign out** wipes the cookie, dataSyncId and account-lane caches. Local history stays unless the user clears it.

## 9. Excluded

- Lossless/Qobuz or JioSaavn "320 kbps" add-ons, or any paid-service ripping.
- Streaming audio from Spotify (import metadata only).
- Reporting plays to YouTube history in v1.
- Video playback in v1 (audio only).
- iOS and web apps in v1 (the architecture keeps iOS possible).
- Any shared backend, proxy or cloud account system.
- Ads, tracking, analytics.
- Runtime-loaded plugins (sources are compiled in).

## 10. Definition of done (per feature)

A feature only counts as done when its `features.json` steps pass end to end on a **real Android device and on Windows desktop** (or the platforms it lists). Errors and empty states have to be handled, there must be no new warnings, the tests pass, and `PROGRESS.md` is updated.
