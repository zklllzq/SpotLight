#!/usr/bin/env bash
# 拉取 LightSpot Power/Thermal 遥测日志到 macOS 本地（基于 UID，非 PID）。
# 默认按 tag `LightSpot/Power` 过滤；--all 拉全量应用日志。
#
# 用法：
#   ./scripts/pull-power-thermal-log.sh --out ~/Desktop/power-thermal.txt -T "07-26 18:00:00.000"
#   ./scripts/pull-power-thermal-log.sh --out ~/Desktop/full.txt -T "07-26 18:00:00.000" --all
#
# 选项：
#   --out PATH        输出文件路径（必填）
#   -T "MM-DD HH:MM:SS.mmm"  logcat 起始时间窗（必填，避免拉全历史）
#   --all             拉全量应用日志（不过滤 tag）
#   -s/--serial SERIAL  指定设备 serial
#
# 依赖：设备已安装 com.xmankevin.lightspot 或 .debug；adb logcat 支持 --uid=。
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
SERIAL="${ADB_SERIAL:-}"
OUT=""
T_ARG=""
TAG_FILTER="LightSpot/Power"
ALL=0

while [[ $# -gt 0 ]]; do
  case "$1" in
    -s|--serial) SERIAL="${2:?}"; shift 2 ;;
    --out) OUT="${2:?}"; shift 2 ;;
    -T) T_ARG="${2:?}"; shift 2 ;;
    --all) ALL=1; shift ;;
    -h|--help)
      echo "Usage: $0 --out PATH -T \"MM-DD HH:MM:SS.mmm\" [--all] [-s SERIAL]"
      exit 0
      ;;
    *) echo "unknown: $1" >&2; exit 2 ;;
  esac
done

[[ -n "$OUT" ]] || { echo "--out 必填" >&2; exit 2; }
[[ -n "$T_ARG" ]] || { echo "-T 必填（时间窗，避免拉全历史）" >&2; exit 2; }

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

mkdir -p "$(dirname "$OUT")"

if [[ "$ALL" -eq 1 ]]; then
  echo "# pulling ALL app logs (uid=$UID_ARG) from $T_ARG to $OUT" >&2
  "${ADB[@]}" logcat -d --uid="$UID_ARG" -v threadtime -b main -b system -b crash \
    -T "$T_ARG" | tee "$OUT"
else
  echo "# pulling tag=$TAG_FILTER (uid=$UID_ARG) from $T_ARG to $OUT" >&2
  "${ADB[@]}" logcat -d --uid="$UID_ARG" -v threadtime -b main -b system -b crash \
    -T "$T_ARG" "*:S" "$TAG_FILTER:I" | tee "$OUT"
fi

LINES=$(wc -l < "$OUT" | tr -d ' ')
echo "# done: $LINES lines -> $OUT" >&2
