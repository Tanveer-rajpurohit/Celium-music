# Celium Music: project rules

Kotlin Multiplatform + Compose Multiplatform music app (Android + desktop) that plays YouTube Music as a guest.
Read `SPEC.md` first. Background: `docs/research/RESEARCH.md`.

## Every session
1. Read `PROGRESS.md` (last session + next step) and `features.json`.
2. Pick **one** feature: highest priority, lowest id, status `failing`.
3. Build it, then run **all** its steps end to end on each listed platform.
4. Only then set `"status": "passing"` (or `"partial"` if only some platforms were checked). Never edit steps to make a feature pass.
5. Update `PROGRESS.md` and make one focused commit per feature.

## Hard rules
- **Two-lane rule:** the YouTube cookie is **never** sent on a `player` request. Playback uses `GuestHttpClient` (no cookie store) with a YouTube-issued guest `visitorData`. The account lane is used only for library, playlists, likes and the personal feed.
- The app must fully work with **no account**: feed, search, playback.
- YouTube client names/versions live **only** in `sources/ytmusic/.../ClientConfig.kt`.
- Never log cookies, SAPISID, `sig`, `pot`, `n` or tokens. Never commit secrets or signing keys.
- MVI: one immutable `State` + one sealed `Event` per screen. Shared logic in `commonMain`, no Android classes there.
- Use only theme tokens for colours, spacing and type. Glass is only on floating controls (tab bar, mini player, player controls, sheets, search field).
- Excluded (see SPEC §9): lossless/Qobuz/JioSaavn add-ons, Spotify audio streaming, reporting plays to YouTube, video, backend servers.
- No AI slop (research §1): no filler copy, no fake features or numbers, no silent `catch`, no code you can't explain, no unused deps.
- Errors say what failed and what to do. Every list has an empty state.
- Commit author is Tanveer-rajpurohit and committer is Claude (repo git config `author.*` / `user.*`), so GitHub shows both and commits stay Verified. End messages with the session's Co-Authored-By/Claude-Session lines. No model names in code.

## Commands
```
./init.sh                 # run desktop app
./init.sh android         # build, install, launch debug app on a connected device
./init.sh test            # all unit tests
./init.sh check           # verify prerequisites
CELIUM_DEBUG_NETWORK=1 CELIUM_DATA_DIR=/tmp/cm ./init.sh   # desktop with network log + throwaway data
scripts/desktop-smoke.sh  # headless desktop run: screenshot, close, exit code (needs Xvfb, openbox, wmctrl, xdotool)
scripts/mark.py "feature title words" partial linux-desktop "note"   # update features.json (match by title, not a guessed id)
./gradlew build           # full build
./gradlew :shared:test    # shared logic tests
./gradlew :sources:ytmusic:test
./gradlew :apps:desktop:packageMsi
```
