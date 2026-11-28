#!/usr/bin/env bash
# Start adb logcat in background, fully detached from the parent shell.
# Writes pid to lightspot-logcat.pid and log to lightspot-release-logcat.txt.
set -euo pipefail
cd "$(dirname "$0")/.."
LOG="$(pwd)/lightspot-release-logcat.txt"
PIDF="$(pwd)/lightspot-logcat.pid"
if [[ -f "$PIDF" ]]; then
  kill "$(cat "$PIDF")" 2>/dev/null || true
fi
adb logcat -c >/dev/null 2>&1 || true
: > "$LOG"
nohup adb logcat -v threadtime >>"$LOG" 2>&1 </dev/null &
echo $! > "$PIDF"
disown
echo "logcat pid=$(cat "$PIDF") log=$LOG"
