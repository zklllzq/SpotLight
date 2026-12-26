#!/usr/bin/env bash
# 持续抓取 com.xmankevin.lightspot（release）进程所属 UID 的全部 logcat（多 buffer、全级别）。
# 用法: ./scripts/logcat-release-background.sh
# 停止: kill "$(cat logs/logcat_release_*.pid)" 或 pkill -f "adb logcat.*--uid="

set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT/logs"

PKG="com.xmankevin.lightspot"
STAMP="$(date +%Y%m%d_%H%M%S)"
LOGFILE="logcat_release_${STAMP}.log"
PIDFILE="logcat_release_${STAMP}.pid"

if ! grep -qE '^\S+\s+device' < <(adb devices); then
  echo "错误: 未检测到已连接且可用的 adb 设备。" >&2
  exit 1
fi

APP_UID="$(adb shell cmd package list packages -U "$PKG" 2>/dev/null | sed -n 's/.*uid:\([0-9]*\).*/\1/p' | head -1)"
if [[ -z "$APP_UID" ]]; then
  echo "错误: 未安装 release 包 $PKG，无法解析 UID。" >&2
  exit 1
fi

{
  echo "=== LightSpot release logcat (host) ==="
  echo "started_local: $(date -Iseconds)"
  echo "device_model: $(adb shell getprop ro.product.model 2>/dev/null | tr -d '\r')"
  echo "android_release: $(adb shell getprop ro.build.version.release 2>/dev/null | tr -d '\r')"
  echo "package: $PKG"
  echo "app_uid: $APP_UID"
  echo "buffers: all (main,system,radio,events,crash,default,kernel if available)"
  echo "format: threadtime"
  echo "filter: --uid=$APP_UID  '*:V' (该 UID 下全部级别与标签)"
  echo "========================================"
} >>"$LOGFILE"

# 后台持续写入；*:V 需引号防止 shell 展开
nohup adb logcat -b all -v threadtime --uid="$APP_UID" '*:V' >>"$LOGFILE" 2>&1 &
echo $! >"$PIDFILE"

echo "已启动后台 logcat"
echo "  日志: $ROOT/logs/$LOGFILE"
echo "  PID 文件: $ROOT/logs/$PIDFILE (kill \$(cat 该文件) 可停止)"
echo "  app_uid: $APP_UID"
