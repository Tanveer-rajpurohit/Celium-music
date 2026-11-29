#!/usr/bin/env bash
# Launch the desktop app on a virtual display, screenshot it, close it like a user, check the exit code.
#   scripts/desktop-smoke.sh [screenshot.png] [seconds-to-wait]
# Needs: Xvfb, openbox, wmctrl, xdotool, ImageMagick (import).
set -euo pipefail
cd "$(dirname "$0")/.."
OUT="${1:-build/smoke/desktop.png}"
WAIT="${2:-240}"
mkdir -p "$(dirname "$OUT")"

DISPLAY_NUM=":99"
Xvfb "$DISPLAY_NUM" -screen 0 1440x900x24 >/dev/null 2>&1 &
XVFB_PID=$!
trap 'pkill -P $$ openbox 2>/dev/null || true; kill $XVFB_PID 2>/dev/null || true' EXIT
export DISPLAY="$DISPLAY_NUM"
sleep 1
openbox >/dev/null 2>&1 &

./init.sh > build/smoke/desktop.log 2>&1 &
APP_PID=$!

WID=""
for _ in $(seq 1 "$WAIT"); do
  WID=$(xdotool search --name "Celium Music" 2>/dev/null | head -1 || true)
  [[ -n "$WID" ]] && break
  sleep 1
done
[[ -n "$WID" ]] || { echo "error: window did not appear"; kill $APP_PID; exit 1; }
sleep 3
import -window root "$OUT"
echo "ok: window $WID, screenshot $OUT"

# Ask the window manager to close the window (same as clicking X).
wmctrl -i -c "$WID"
for _ in $(seq 1 15); do kill -0 $APP_PID 2>/dev/null || break; sleep 1; done
if kill -0 $APP_PID 2>/dev/null; then echo "error: app still running after close"; kill $APP_PID; exit 1; fi
set +e; wait $APP_PID; CODE=$?; set -e
echo "ok: app exited with code $CODE"
exit $CODE
