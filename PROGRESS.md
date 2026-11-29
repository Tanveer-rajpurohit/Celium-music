# Progress log

Newest session first. Each entry: what changed, what's verified, what's next, blockers.

## Status
- Features passing: **0 / 120** (P0 0/65 · P1 0/31 · P2 0/10 · P3 0/14)
- App code: **not started**. `./init.sh` reports that the scaffold is missing until F001 is done.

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
