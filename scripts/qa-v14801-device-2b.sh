#!/usr/bin/env bash
# v14801 manual-qa 2B：后台内嵌视频 pause + sw600 大屏（Android 17 真机）
set -euo pipefail

S="${ADB_SERIAL:-3B164D00Z7M00000}"
PKG="com.xmankevin.lightspot.debug"
ACT="$PKG/com.xmankevin.lightspot.MainActivity"
LOG_DIR="${HOME}/Desktop/adb-logs"
LOG="${LOG_DIR}/v14801-manual-qa-2b.log"
# 短链即可（MainActivity QA 钩子会规范化到 feed 缓存 canonical link）
ARTICLE_LINK='https://www.ifanr.com/1676318'
RESULT="${LOG_DIR}/v14801-manual-qa-2b.result"

mkdir -p "$LOG_DIR"
: >"$LOG"
: >"$RESULT"

adb -s "$S" shell input keyevent KEYCODE_WAKEUP
adb -s "$S" shell svc power stayon usb
adb -s "$S" shell settings put system screen_off_timeout 600000

echo "=== 2B QA $(date -Iseconds) serial=$S ===" | tee -a "$LOG"

# ── A. ON_STOP → coordinator release（模拟内嵌视频 owner）──
echo "--- A embedded pause wiring ---" | tee -a "$LOG"
adb -s "$S" logcat -c
adb -s "$S" shell am force-stop "$PKG"
adb -s "$S" shell am start -n "$ACT" >/dev/null
sleep 4
adb -s "$S" shell am broadcast -a com.xmankevin.lightspot.action.QA_ARM_EMBEDDED_VIDEO "$PKG" >/dev/null
sleep 1
adb -s "$S" shell input keyevent KEYCODE_HOME
sleep 3
adb -s "$S" logcat -d -v threadtime -b all >"${LOG_DIR}/qa-2b-a.log" 2>/dev/null || true
cat "${LOG_DIR}/qa-2b-a.log" >>"$LOG"
if grep -q 'pauseEmbeddedVideoOnAppBackground: owner=qa-manual-embedded' "${LOG_DIR}/qa-2b-a.log" \
  && grep -q 'QA_EMBEDDED_VIDEO_RELEASE_CALLBACK' "${LOG_DIR}/qa-2b-a.log"; then
  echo "A_PASS coordinator_on_stop_release" | tee -a "$RESULT"
else
  echo "A_FAIL coordinator_on_stop_release" | tee -a "$RESULT"
fi

# ── B. 真文章内嵌 mp4：打开 → 滚到视频 → 点播放 → 切后台 ──
echo "--- B inline mp4 background pause ---" | tee -a "$LOG"
adb -s "$S" logcat -c
adb -s "$S" shell am force-stop "$PKG"
adb -s "$S" shell am start -n "$ACT" --es qa_open_article_link "$ARTICLE_LINK" >/dev/null
sleep 22
VIDEO_TAPPED=0
for scroll_idx in $(seq 1 12); do
  adb -s "$S" shell uiautomator dump /sdcard/qa-video-ui.xml >/dev/null 2>&1 || true
  adb -s "$S" pull /sdcard/qa-video-ui.xml "${LOG_DIR}/qa-video-ui.xml" >/dev/null 2>&1 || true
  PLAY_TAP=$(python3 - <<'PY'
import re, sys
from pathlib import Path
p = Path.home() / "Desktop/adb-logs/qa-video-ui.xml"
if not p.exists():
    sys.exit(0)
xml = p.read_text(encoding="utf-8", errors="ignore")
best = None
for desc in ("播放", "视频封面"):
    for m in re.finditer(
        rf'content-desc="{re.escape(desc)}"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',
        xml,
    ):
        x1, y1, x2, y2 = map(int, m.groups())
        h = y2 - y1
        if h < 180 or y1 < 400:
            continue
        if best is None or h > best[0]:
            best = (h, (x1 + x2) // 2, (y1 + y2) // 2)
if best:
    print(f"{best[1]} {best[2]}")
PY
)
  if [ -n "$PLAY_TAP" ]; then
    read -r TAP_X TAP_Y <<<"$PLAY_TAP"
    adb -s "$S" shell input tap "$TAP_X" "$TAP_Y"
    sleep 2
    adb -s "$S" shell input tap "$TAP_X" "$TAP_Y"
    VIDEO_TAPPED=1
    echo "B_INFO video_tapped scroll=$scroll_idx at=$TAP_X,$TAP_Y" | tee -a "$RESULT"
    break
  fi
  adb -s "$S" shell input swipe 720 2400 720 900 280
  sleep 0.45
done
if [ "$VIDEO_TAPPED" -eq 0 ]; then
  echo "B_FAIL video_cover_not_found" | tee -a "$RESULT"
fi
sleep 12
adb -s "$S" logcat -d -v threadtime >"${LOG_DIR}/qa-2b-b-pre.log" 2>/dev/null || true
adb -s "$S" logcat -c
adb -s "$S" shell am start -a android.intent.action.MAIN -c android.intent.category.HOME >/dev/null 2>&1 || true
sleep 3
adb -s "$S" logcat -d -v threadtime >"${LOG_DIR}/qa-2b-b-post.log" 2>/dev/null || true
cat "${LOG_DIR}/qa-2b-b-pre.log" "${LOG_DIR}/qa-2b-b-post.log" >>"$LOG"
if [ "$VIDEO_TAPPED" -eq 1 ] && grep -q 'ExoPlayerImpl' "${LOG_DIR}/qa-2b-b-pre.log"; then
  echo "B_PASS exoplayer_started" | tee -a "$RESULT"
else
  echo "B_WARN exoplayer_started_missing" | tee -a "$RESULT"
fi
if grep -q 'pauseEmbeddedVideoOnAppBackground:' "${LOG_DIR}/qa-2b-b-post.log"; then
  if grep -q 'pauseEmbeddedVideoOnAppBackground: owner=' "${LOG_DIR}/qa-2b-b-post.log" \
    && ! grep -q 'pauseEmbeddedVideoOnAppBackground: owner=null' "${LOG_DIR}/qa-2b-b-post.log"; then
    echo "B_PASS on_stop_pause_owner" | tee -a "$RESULT"
  elif grep -q 'SurfaceView\[com.xmankevin.lightspot.debug' "${LOG_DIR}/qa-2b-b-post.log"; then
    echo "B_PASS on_stop_surface_released" | tee -a "$RESULT"
  else
    echo "B_WARN on_stop_pause_owner_null" | tee -a "$RESULT"
  fi
else
  echo "B_FAIL on_stop_pause_log" | tee -a "$RESULT"
fi

# ── C. sw600 模拟：竖屏 Home + 横屏双窗格 ──
echo "--- C sw600 layout ---" | tee -a "$LOG"
ORIG_SIZE=$(adb -s "$S" shell wm size | tr -d '\r' | awk '/Physical size/{print $3}')
ORIG_DENSITY=$(adb -s "$S" shell wm density | tr -d '\r' | awk '/Physical density/{print $3}')
adb -s "$S" shell wm size 3000x2400
adb -s "$S" shell wm density 400
adb -s "$S" shell settings put system accelerometer_rotation 0
adb -s "$S" shell settings put system user_rotation 0
adb -s "$S" shell am force-stop "$PKG"
adb -s "$S" shell am start -n "$ACT" >/dev/null
sleep 6
adb -s "$S" shell uiautomator dump /sdcard/qa-sw600-port.xml >/dev/null 2>&1 || true
adb -s "$S" pull /sdcard/qa-sw600-port.xml "${LOG_DIR}/qa-sw600-port.xml" >/dev/null 2>&1 || true
adb -s "$S" shell settings put system user_rotation 1
sleep 4
adb -s "$S" shell uiautomator dump /sdcard/qa-sw600-land.xml >/dev/null 2>&1 || true
adb -s "$S" pull /sdcard/qa-sw600-land.xml "${LOG_DIR}/qa-sw600-land.xml" >/dev/null 2>&1 || true
# 恢复显示（reset 避免 override 残留）
adb -s "$S" shell wm size reset
adb -s "$S" shell wm density reset
if [ -n "${ORIG_SIZE:-}" ] && [ "$ORIG_SIZE" != "reset" ]; then
  adb -s "$S" shell wm size "$ORIG_SIZE" || true
fi
if [ -n "${ORIG_DENSITY:-}" ] && [ "$ORIG_DENSITY" != "reset" ]; then
  adb -s "$S" shell wm density "$ORIG_DENSITY" || true
fi
adb -s "$S" shell settings put system user_rotation 0
adb -s "$S" shell settings put system accelerometer_rotation 1

C_PORT_OK=0
C_LAND_OK=0
if [ -f "${LOG_DIR}/qa-sw600-port.xml" ] && grep -q 'com.xmankevin.lightspot.debug' "${LOG_DIR}/qa-sw600-port.xml"; then
  C_PORT_OK=1
fi
if [ -f "${LOG_DIR}/qa-sw600-land.xml" ] && grep -qiE 'NavigationRail|资讯|稍后读|设置' "${LOG_DIR}/qa-sw600-land.xml"; then
  C_LAND_OK=1
fi
if [ "$C_PORT_OK" -eq 1 ] && [ "$C_LAND_OK" -eq 1 ]; then
  echo "C_PASS sw600_portrait_and_landscape" | tee -a "$RESULT"
else
  echo "C_FAIL sw600_portrait_ok=$C_PORT_OK landscape_rail_ok=$C_LAND_OK" | tee -a "$RESULT"
fi

echo "--- summary ---" | tee -a "$LOG"
cat "$RESULT" | tee -a "$LOG"
echo "LOG=$LOG"
echo "RESULT=$RESULT"
