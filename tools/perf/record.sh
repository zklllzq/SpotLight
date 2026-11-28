#!/usr/bin/env bash
# LightSpot 文章页转场 Perfetto 录制脚本
# 用法: tools/perf/record.sh [duration_sec] [tag]
set -euo pipefail

DUR_SEC="${1:-15}"
TAG="${2:-article}"
PKG="com.xmankevin.lightspot.debug"
ACT="com.xmankevin.lightspot.MainActivity"

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
CONFIG="$SCRIPT_DIR/config.pbtxt"
TRACES="$SCRIPT_DIR/traces"
mkdir -p "$TRACES"

TS="$(date +%Y%m%d-%H%M%S)"
OUT_DEVICE="/data/misc/perfetto-traces/lightspot-$TS.perfetto-trace"
OUT_LOCAL="$TRACES/lightspot-$TAG-$TS.perfetto-trace"

if ! adb get-state >/dev/null 2>&1; then
  echo "[err] 没检测到 adb 设备" >&2
  exit 1
fi

echo "[i] 替换 config 里的 duration_ms=${DUR_SEC}000"
TMP_CONFIG="$(mktemp)"
sed -E "s/^duration_ms:[[:space:]]*[0-9]+/duration_ms: ${DUR_SEC}000/" "$CONFIG" > "$TMP_CONFIG"

echo "[i] 推送 config 到设备"
adb push "$TMP_CONFIG" /data/local/tmp/lightspot-perfetto.pbtxt >/dev/null
rm -f "$TMP_CONFIG"

echo "[i] 冷启动 $PKG/$ACT"
adb shell am force-stop "$PKG" || true
adb shell am start -n "$PKG/$ACT" >/dev/null
sleep 3

echo "[i] 启动 perfetto 采集 ${DUR_SEC}s → $OUT_DEVICE"
echo "[!] 现在请在手机上点进一篇重正文，滑一下再回退"
echo "    倒计时 3s → 开始..."
for i in 3 2 1; do echo "    $i"; sleep 1; done

# 在后台跑 perfetto，避免 adb shell 长连接被截断
adb shell "cat /data/local/tmp/lightspot-perfetto.pbtxt | perfetto --txt -c - -o $OUT_DEVICE"

echo "[i] 采集完成，拉取 trace"
adb pull "$OUT_DEVICE" "$OUT_LOCAL" >/dev/null
adb shell rm -f "$OUT_DEVICE"

SIZE=$(du -h "$OUT_LOCAL" | awk '{print $1}')
echo "[ok] 保存到 $OUT_LOCAL ($SIZE)"
echo "$OUT_LOCAL" > "$TRACES/.latest"

echo
echo "[i] 自动分析 → $SCRIPT_DIR/analyze.sh \"$OUT_LOCAL\""
"$SCRIPT_DIR/analyze.sh" "$OUT_LOCAL"
