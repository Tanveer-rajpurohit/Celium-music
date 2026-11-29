# Progress log

Newest session first. Each entry: what changed, what's verified, what's next, blockers.

## Status
- Passing: **4 / 120**: F001 skeleton, F002 desktop opens on Home, F004 prerequisite messages, F008 guest-lane credential guard.
- Partial (verified on some platforms only): F005 CI (push runs green), F007 guest session (desktop verified, Android needs a device).
- Waiting: F003 (needs an Android phone), F006 (LICENSE/CREDITS done, needs the Settings > About screen).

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
