#!/usr/bin/env bash
# Release 真机：AI 速览能力 toggle 复测 + log 验收
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
PKG="com.xmankevin.lightspot"
TS="$(date +%Y%m%d-%H%M%S)"
OUT="${HOME}/Desktop/LightSpot-release-capability-toggle-${TS}.txt"
ADB=(adb)
SERIAL="${ADB_SERIAL:-}"
if [[ -n "$SERIAL" ]]; then ADB=(adb -s "$SERIAL"); fi

tap_by_text() {
  local needle="$1"
  local xml="/sdcard/lightspot_ui.xml"
  "${ADB[@]}" shell uiautomator dump "$xml" >/dev/null 2>&1 || true
  "${ADB[@]}" pull "$xml" /tmp/lightspot_ui.xml >/dev/null 2>&1 || true
  local coords
  coords="$(python3 - "$needle" <<'PY'
import re, sys, xml.etree.ElementTree as ET
needle = sys.argv[1]
try:
    root = ET.parse("/tmp/lightspot_ui.xml").getroot()
except Exception:
    sys.exit(1)
for node in root.iter("node"):
    a = node.attrib
    hay = (a.get("text", "") + " " + a.get("content-desc", "")).strip()
    if needle not in hay:
        continue
    b = a.get("bounds", "")
    m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", b)
    if not m:
        continue
    x = (int(m.group(1)) + int(m.group(3))) // 2
    y = (int(m.group(2)) + int(m.group(4))) // 2
    print(f"{x} {y}")
    sys.exit(0)
sys.exit(1)
PY
)" || return 1
  read -r x y <<<"$coords"
  "${ADB[@]}" shell input tap "$x" "$y"
  sleep 0.8
}

log_section() { echo ""; echo "===== $* ====="; }

{
  log_section "meta"
  echo "timestamp: $(date -Iseconds)"
  echo "device: $("${ADB[@]}" shell getprop ro.product.model | tr -d '\r')"
  echo "package: $PKG"
  echo "output: $OUT"

  log_section "prepare"
  "${ADB[@]}" shell am force-stop "$PKG"
  "${ADB[@]}" logcat -c || true
  APP_UID="$("${ADB[@]}" shell cmd package list packages -U "$PKG" 2>/dev/null | sed -n 's/.*uid:\([0-9]*\).*/\1/p' | head -1)"
  echo "app_uid: $APP_UID"

  log_section "launch_home"
  "${ADB[@]}" shell am start -n "$PKG/.MainActivity" -a android.intent.action.MAIN -c android.intent.category.LAUNCHER
  sleep 8

  log_section "navigate_ai_capability_settings"
  tap_by_text "设置" || tap_by_text "Settings" || true
  sleep 2
  tap_by_text "AI 能力" || tap_by_text "能力管理" || true
  sleep 2

  log_section "disable_article_quick_read"
  tap_by_text "AI 速览" || tap_by_text "文章决策" || true
  sleep 1
  tap_by_text "不运行" || true
  sleep 6

  log_section "re_enable_article_quick_read"
  tap_by_text "AI 速览" || tap_by_text "文章决策" || true
  sleep 1
  tap_by_text "无网络时使用端侧" || tap_by_text "始终使用端侧" || tap_by_text "不使用端侧" || true
  sleep 2

  log_section "back_to_home"
  "${ADB[@]}" shell input keyevent KEYCODE_BACK
  sleep 1
  "${ADB[@]}" shell input keyevent KEYCODE_BACK
  sleep 1
  tap_by_text "资讯" || tap_by_text "首页" || true
  sleep 15

  log_section "logcat_filtered"
  if [[ -n "$APP_UID" ]]; then
    "${ADB[@]}" logcat -d --uid="$APP_UID" -v threadtime 2>/dev/null \
      | rg -i "ForegroundCapabilityLifecycle|AiInsightBatch|ForegroundBatchWorkSession|InferenceTaskCoordinator|stopForCapability|resumeAfterCapability|evictTasksForDisabled|evictPerItem|completeTerminal|submitBatchForeground|listPendingInsight|enqueueHomeInbox|startBatchWorker|stopForCapabilityDisabled|onCapabilityDisabled|onCapabilityReEnabled|purgeCapabilityDisabled" \
      || true
  else
    "${ADB[@]}" logcat -d -v threadtime 2>/dev/null \
      | rg -i "ForegroundCapabilityLifecycle|AiInsightBatch|stopForCapability|evictTasksForDisabled|completeTerminal|listPendingInsight|startBatchWorker" \
      || true
  fi

  log_section "acceptance_grep"
  LOG="$("${ADB[@]}" logcat -d --uid="$APP_UID" -v threadtime 2>/dev/null || true)"
  echo "stopForCapabilityDisabled: $(echo "$LOG" | rg -c "stopForCapabilityDisabled" || echo 0)"
  echo "onCapabilityDisabled: $(echo "$LOG" | rg -c "onCapabilityDisabled" || echo 0)"
  echo "onCapabilityReEnabled: $(echo "$LOG" | rg -c "onCapabilityReEnabled" || echo 0)"
  echo "completeTerminal: $(echo "$LOG" | rg -c "completeTerminal" || echo 0)"
  echo "submitBatchForegroundStats: $(echo "$LOG" | rg -c "submitBatchForegroundStats" || echo 0)"
  echo "evictTasksForDisabledCapability: $(echo "$LOG" | rg -c "evictTasksForDisabledCapability" || echo 0)"
  echo "resumeAfterCapabilityReEnabled: $(echo "$LOG" | rg -c "resumeAfterCapabilityReEnabled" || echo 0)"
  echo "purgeCapabilityDisabledStubs: $(echo "$LOG" | rg -c "purgeCapabilityDisabledStubs" || echo 0)"
  echo "listPendingInsightGenerationItems.*pending=0: $(echo "$LOG" | rg -c "listPendingInsightGenerationItems:.*pending=0" || echo 0)"
  echo "listPendingInsightGenerationItems (non-zero pending lines):"
  echo "$LOG" | rg "listPendingInsightGenerationItems" || echo "(none)"
  echo "startBatchWorker:"
  echo "$LOG" | rg "startBatchWorker" || echo "(none)"
} | tee "$OUT"

echo ""
echo "LOG_FILE: $OUT"
