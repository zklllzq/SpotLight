#!/usr/bin/env bash
# 后台同时开 **两个** logcat 进程，release / debug **各写一个文件**，互不混写，便于 A/B。
# 不假定应用已前台；你只操作手机即可。
#
# 用法：
#   ./scripts/start_logcat_dual_files.sh [--serial SERIAL]
# 输出：
#   build/logcat/lightspot_<ts>_release.pid / _debug.pid
#   build/logcat/lightspot_<ts>_release.log
#   build/logcat/lightspot_<ts>_debug.log
# 停：
#   kill "$(cat build/logcat/lightspot_<ts>_release.pid)"
#   kill "$(cat build/logcat/lightspot_<ts>_debug.pid)"
#
# 依赖：bash 3.2+ macOS OK；grep；adb logcat --uid=
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
SERIAL="${ADB_SERIAL:-}"
while [[ $# -gt 0 ]]; do
  case "$1" in
    -s|--serial) SERIAL="${2:?}"; shift 2 ;;
    *) echo "usage: $0 [--serial SN]" >&2; exit 2 ;;
  esac
done

ADB=(adb); [[ -n "$SERIAL" ]] && ADB=(adb -s "$SERIAL")
if ! grep -q $'\tdevice$' < <("${ADB[@]}" devices 2>/dev/null); then echo "adb: 无设备" >&2; exit 4; fi

REL_UID=""; DBG_UID=""
while IFS= read -r line; do
  [[ -z "$line" ]] && continue
  u="${line##*uid:}"; u="${u//$'\r'/}"
  if [[ "$line" == package:com.xmankevin.lightspot.debug* ]]; then DBG_UID="$u"
  elif [[ "$line" == package:com.xmankevin.lightspot\ uid:* ]]; then REL_UID="$u"
  fi
done < <("${ADB[@]}" shell cmd package list packages -U 2>/dev/null | grep -E '^package:com\.xmankevin\.lightspot')

[[ -z "$REL_UID" && -z "$DBG_UID" ]] && { echo "未解析到任一包 uid" >&2; exit 6; }

mkdir -p "$ROOT/build/logcat"
TS="$(date +%Y%m%d_%H%M%S)"
REL_LOG="$ROOT/build/logcat/lightspot_${TS}_release.log"
DBG_LOG="$ROOT/build/logcat/lightspot_${TS}_debug.log"
REL_PIDF="$ROOT/build/logcat/lightspot_${TS}_release.pid"
DBG_PIDF="$ROOT/build/logcat/lightspot_${TS}_debug.pid"

# 空文件占位 + header
{
  echo "# uid=$REL_UID pkg=com.xmankevin.lightspot"
} >"$REL_LOG"
{
  echo "# uid=$DBG_UID pkg=com.xmankevin.lightspot.debug"
} >"$DBG_LOG"

if [[ -n "$REL_UID" ]]; then
  nohup "${ADB[@]}" logcat --uid="$REL_UID" -v threadtime -b main -b system -b crash >>"$REL_LOG" \
    2>"$ROOT/build/logcat/lightspot_${TS}_release.err" &
  echo $! >"$REL_PIDF"
fi
if [[ -n "$DBG_UID" ]]; then
  nohup "${ADB[@]}" logcat --uid="$DBG_UID" -v threadtime -b main -b system -b crash >>"$DBG_LOG" \
    2>"$ROOT/build/logcat/lightspot_${TS}_debug.err" &
  echo $! >"$DBG_PIDF"
fi

echo "release_log=$REL_LOG release_pid=$(cat "${REL_PIDF:-}" 2>/dev/null || echo n/a)"
echo "debug_log =$DBG_LOG  debug_pid =$(cat "${DBG_PIDF:-}" 2>/dev/null || echo n/a)"
echo "stderr: ${TS}_release.err / ${TS}_debug.err"
