#!/usr/bin/env bash
# 一键拉取设备日志到仓库 logs/ — 禁止只看 ring 缓冲就报「空」。
# 用法：bash scripts/dump-logcat-now.sh [--serial SN] [--lines N]
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
LOGDIR="$ROOT/logs"
mkdir -p "$LOGDIR"

SERIAL="${ADB_SERIAL:-}"
LINES=15000
while [[ $# -gt 0 ]]; do
  case "$1" in
    -s|--serial) SERIAL="${2:?}"; shift 2 ;;
    -n|--lines) LINES="${2:?}"; shift 2 ;;
    -h|--help)
      sed -n '2,4p' "$0" | sed 's/^# //'
      exit 0
      ;;
    *) echo "unknown: $1" >&2; exit 1 ;;
  esac
done

ADB=(adb)
[[ -n "$SERIAL" ]] && ADB=(adb -s "$SERIAL")

if ! "${ADB[@]}" get-state >/dev/null 2>&1; then
  echo "error: adb 无设备" >&2
  exit 1
fi

TS="$(date +%Y%m%d-%H%M%S)"
RING="$LOGDIR/lightspot-ring-dump-${TS}.log"
PIDLOG="$LOGDIR/lightspot-pid-dump-${TS}.log"
APPLOG="$LOGDIR/lightspot-inference-disk-${TS}.log"
SUMMARY="$LOGDIR/lightspot-dump-${TS}-summary.txt"

PKG="com.xmankevin.lightspot.debug"

# 尽量拉大 ring，避免「刚操作完 buffer 已被冲掉」
"${ADB[@]}" logcat -G 32M >/dev/null 2>&1 || true

{
  echo "=== LightSpot log dump ${TS} ==="
  echo "device=$("${ADB[@]}" get-serialno 2>/dev/null || echo unknown)"
  echo "ring_lines=$LINES buffers=main,system,crash"
} >"$SUMMARY"

"${ADB[@]}" logcat -d -b main -b system -b crash -v threadtime -t "$LINES" >"$RING" 2>&1 || true
RING_LINES=$(wc -l <"$RING" | tr -d ' ')
RING_MATCH=$(rg -i "lightspot|LlmTask|InferenceTask|mnn_jni|InferencePerf" "$RING" 2>/dev/null | wc -l | tr -d ' ' || echo 0)
echo "ring_file=$RING ring_lines=$RING_LINES inference_related_lines=$RING_MATCH" >>"$SUMMARY"

PID="$("${ADB[@]}" shell pidof -s "$PKG" 2>/dev/null | tr -d '\r\n' || true)"
if [[ -n "$PID" ]]; then
  "${ADB[@]}" logcat -d --pid="$PID" -v threadtime -t "$LINES" >"$PIDLOG" 2>&1 || true
  PID_LINES=$(wc -l <"$PIDLOG" | tr -d ' ')
  echo "pid_file=$PIDLOG pid=$PID pid_lines=$PID_LINES" >>"$SUMMARY"
else
  echo "pid_file=(app not running) pkg=$PKG" >>"$SUMMARY"
fi

# debug 包磁盘推理日志：run-as 读内部 filesDir；失败再试 Download 镜像
DISK_INTERNAL="files/inference_debug.log"
DISK_DOWNLOAD="/sdcard/Download/lightspot_inference_debug.log"
DISK_EXPORT_ACTION="com.xmankevin.lightspot.action.DEBUG_EXPORT_INFERENCE_LOG"
DISK_EXPORT_COMPONENT="${PKG}/com.xmankevin.lightspot.debug.DebugTtsReceiver"
DISK_SOURCE=""

pull_disk_log() {
  rm -f "$APPLOG"
  if "${ADB[@]}" exec-out run-as "$PKG" cat "$DISK_INTERNAL" >"$APPLOG" 2>/dev/null && [[ -s "$APPLOG" ]]; then
    DISK_SOURCE="run-as:$DISK_INTERNAL"
    return 0
  fi
  rm -f "$APPLOG"
  if "${ADB[@]}" pull "$DISK_DOWNLOAD" "$APPLOG" >/dev/null 2>&1 && [[ -s "$APPLOG" ]]; then
    DISK_SOURCE="$DISK_DOWNLOAD"
    return 0
  fi
  rm -f "$APPLOG"
  return 1
}

if ! pull_disk_log; then
  "${ADB[@]}" shell am broadcast -a "$DISK_EXPORT_ACTION" -n "$DISK_EXPORT_COMPONENT" >/dev/null 2>&1 || true
  sleep 0.8
  pull_disk_log || true
fi

if [[ -f "$APPLOG" && -s "$APPLOG" ]]; then
  APP_LINES=$(wc -l <"$APPLOG" | tr -d ' ')
  echo "disk_file=$APPLOG disk_lines=$APP_LINES disk_source=${DISK_SOURCE:-unknown}" >>"$SUMMARY"
else
  echo "disk_file=(not found — 需 debug 包运行过推理；run-as $DISK_INTERNAL 或 $DISK_DOWNLOAD)" >>"$SUMMARY"
fi

LATEST_DAEMON="$LOGDIR/.lightspot-logcat-latest.path"
if [[ -f "$LATEST_DAEMON" ]]; then
  DAEMON_LOG="$(cat "$LATEST_DAEMON")"
  if [[ -f "$DAEMON_LOG" ]]; then
    echo "daemon_capture=$DAEMON_LOG daemon_lines=$(wc -l <"$DAEMON_LOG" | tr -d ' ')" >>"$SUMMARY"
  fi
fi

echo "--- recent inference (ring) ---" >>"$SUMMARY"
rg -i "InferenceTask|LlmTaskRouter|OnDeviceTaskQueue|ensureEngineLoaded|loadModel|taskStarted|taskEnqueued|tokens_s|Main Lite|forced CPU|generateWithTimeout" "$RING" 2>/dev/null | tail -40 >>"$SUMMARY" || echo "(no inference matches in ring dump)" >>"$SUMMARY"

echo "--- recent inference (disk) ---" >>"$SUMMARY"
if [[ -f "$APPLOG" ]]; then
  tail -40 "$APPLOG" >>"$SUMMARY" 2>/dev/null || true
fi

cat "$SUMMARY"
echo ""
echo "SUMMARY_FILE=$SUMMARY"
