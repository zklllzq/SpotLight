#!/usr/bin/env bash
# 仅采集 LightSpot Release 与 Debug 两个包名对应 UID 的 logcat（避免系统无关日志淹没）。
# Release: com.xmankevin.lightspot   Debug: com.xmankevin.lightspot.debug
#
# 用法：
#   ./scripts/logcat_release_debug.sh [--serial SERIAL] [--clear] [--out path]
# 不写 --out 则打印到 stdout（可自己重定向）。
#
# 依赖：设备已安装两包之一或两者；adb logcat 支持 --uid=逗号列表（近期 platform-tools）。
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
SERIAL="${ADB_SERIAL:-}"
CLEAR=0
OUT=""

while [[ $# -gt 0 ]]; do
  case "$1" in
    -s|--serial) SERIAL="${2:?}"; shift 2 ;;
    --clear) CLEAR=1; shift ;;
    --out) OUT="${2:?}"; shift 2 ;;
    -h|--help)
      echo "Usage: $0 [--serial SERIAL] [--clear] [--out file.log]"
      exit 0
      ;;
    *) echo "unknown: $1" >&2; exit 2 ;;
  esac
done

ADB=(adb)
[[ -n "$SERIAL" ]] && ADB=(adb -s "$SERIAL")

if ! "${ADB[@]}" devices 2>/dev/null | grep -q $'\tdevice$'; then
  echo "adb: 无已连接设备" >&2
  exit 4
fi

REL_UID=""
DBG_UID=""
while IFS= read -r line || [[ -n "${line:-}" ]]; do
  [[ -z "${line:-}" ]] && continue
  uid="${line##*uid:}"
  uid="${uid//$'\r'/}"
  if [[ "$line" == package:com.xmankevin.lightspot.debug* ]]; then
    DBG_UID="$uid"
  elif [[ "$line" == package:com.xmankevin.lightspot\ uid:* ]]; then
    REL_UID="$uid"
  fi
done < <("${ADB[@]}" shell cmd package list packages -U 2>/dev/null | grep -E '^package:com\.xmankevin\.lightspot')

if [[ -z "$REL_UID" && -z "$DBG_UID" ]]; then
  echo "未在设备上解析到 com.xmankevin.lightspot 或 .debug 的 uid（是否已安装？）" >&2
  exit 6
fi

UIDS=()
[[ -n "$REL_UID" ]] && UIDS+=("$REL_UID")
[[ -n "$DBG_UID" ]] && UIDS+=("$DBG_UID")
UID_ARG=$(IFS=,; echo "${UIDS[*]}")

echo "# logcat uid filter: release_uid=${REL_UID:-?} debug_uid=${DBG_UID:-?}" >&2
echo "# packages: com.xmankevin.lightspot , com.xmankevin.lightspot.debug" >&2

if [[ "$CLEAR" -eq 1 ]]; then
  "${ADB[@]}" logcat -c || true
  echo "# buffer cleared" >&2
fi

if [[ -n "$OUT" ]]; then
  mkdir -p "$(dirname "$OUT")"
  echo "# writing: $OUT" >&2
  "${ADB[@]}" logcat --uid="$UID_ARG" -v threadtime -b main -b system -b crash | tee -a "$OUT"
else
  exec "${ADB[@]}" logcat --uid="$UID_ARG" -v threadtime -b main -b system -b crash
fi
