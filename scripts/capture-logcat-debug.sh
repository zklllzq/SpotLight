#!/usr/bin/env bash
# 只记录 debug 包进程日志：先 adb logcat -c，再 adb logcat --pid=…
# 用法：
#   bash scripts/capture-logcat-debug.sh              # 前台
#   bash scripts/capture-logcat-debug.sh --daemon     # 后台（nohup）
#   bash scripts/capture-logcat-debug.sh --launch     # 清空后尝试拉起 App 再等 PID
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
LOGDIR="$ROOT/logs"
mkdir -p "$LOGDIR"

PKG="com.xmankevin.lightspot.debug"
MAIN_ACTIVITY="com.xmankevin.lightspot.MainActivity"

need_adb() {
  command -v adb >/dev/null 2>&1 || { echo "adb not in PATH" >&2; exit 1; }
  adb get-state >/dev/null 2>&1 || { echo "adb: no device/emulator" >&2; exit 1; }
}

wait_pkg_pid() {
  local _i
  for _i in $(seq 1 160); do
    local pid
    pid="$(adb shell pidof -s "$PKG" 2>/dev/null | tr -d '\r\n' || true)"
    if [[ -n "$pid" ]]; then
      echo "$pid"
      return 0
    fi
    sleep 0.25
  done
  return 1
}

run_capture() {
  local out="$1"
  local launch_flag="$2"
  local persistent="${3:-0}"
  need_adb
  adb logcat -c
  if [[ "$launch_flag" == "1" ]]; then
    adb shell am start -n "${PKG}/${MAIN_ACTIVITY}" >/dev/null 2>&1 || true
    sleep 1
  fi
  local pid=""
  if ! pid="$(wait_pkg_pid)"; then
    echo "error: ${PKG} 无进程。先打开光点 Debug 或加 --launch" >&2
    exit 1
  fi
  {
    echo "=== $(date -u +"%Y-%m-%dT%H:%M:%SZ") pkg=${PKG} pid=${pid} ==="
  } >>"$out"
  if [[ "$persistent" != "1" ]]; then
    exec adb logcat --pid="$pid" -v threadtime >>"$out" 2>&1
  fi
  # 守护模式：进程退出后自动重绑 PID，避免冷启动/杀进程丢日志
  local last_pid="$pid"
  while true; do
    adb logcat --pid="$last_pid" -v threadtime >>"$out" 2>&1 || true
    sleep 0.5
    if ! pid="$(wait_pkg_pid)"; then
      sleep 1
      continue
    fi
    if [[ "$pid" != "$last_pid" ]]; then
      last_pid="$pid"
      {
        echo "=== $(date -u +"%Y-%m-%dT%H:%M:%SZ") pkg=${PKG} pid=${pid} (rebind) ==="
      } >>"$out"
    fi
  done
}

if [[ "${1:-}" == "--__capture" ]]; then
  run_capture "${2:?}" "${3:?}" "${4:-0}"
fi

LAUNCH=0
DAEMON=0
usage() {
  sed -n '2,7p' "$0" | sed 's/^# //'
  exit 0
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    --daemon|-d) DAEMON=1; shift ;;
    --launch|-l) LAUNCH=1; shift ;;
    -h|--help) usage ;;
    *)
      echo "unknown arg: $1 (use --help)" >&2
      exit 1
      ;;
  esac
done

need_adb
TS="$(date +%Y%m%d-%H%M%S)"
OUT="$LOGDIR/lightspot-debug-logcat-${TS}.log"

if [[ "$DAEMON" -eq 1 ]]; then
  nohup "$0" --__capture "$OUT" "$LAUNCH" 1 >>"$LOGDIR/lightspot-logcat-daemon-nohup.log" 2>&1 &
  worker="$!"
  echo "$worker" >"$LOGDIR/.lightspot-logcat-daemon.pid"
  echo "$OUT" >"$LOGDIR/.lightspot-logcat-latest.path"
  echo "daemon_pid=${worker} log=${OUT}"
  exit 0
fi

run_capture "$OUT" "$LAUNCH"
