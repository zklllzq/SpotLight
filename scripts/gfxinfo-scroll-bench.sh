#!/usr/bin/env bash
# 滚动帧性能基准（v14713 交互场地基量化硬门 · tasks.md §2.11）
#
# 用途：在「改造前 / 改造后」用**完全相同**的滚动脚本采集 jank 帧数与帧耗时分位，
#      用于判定交互场注册表是否引入滚动掉帧。禁以降 blur / 关形变兜底（mem-076 / mem-087）。
#
# 用法：
#   scripts/gfxinfo-scroll-bench.sh --label baseline
#   scripts/gfxinfo-scroll-bench.sh --label after-field-registry
#   可选：--swipes N（默认 12）、--out <文件>、--pkg <包名>
#
# 输出：完整 dumpsys 落盘 + stdout 打印 METRIC 行供比对。

set -euo pipefail

PKG="com.xmankevin.lightspot.debug"
LABEL=""
SWIPES=12
OUT=""

while [[ $# -gt 0 ]]; do
  case "$1" in
    --pkg) PKG="$2"; shift 2 ;;
    --label) LABEL="$2"; shift 2 ;;
    --swipes) SWIPES="$2"; shift 2 ;;
    --out) OUT="$2"; shift 2 ;;
    *) echo "未知参数: $1" >&2; exit 2 ;;
  esac
done

if [[ -z "$LABEL" ]]; then
  echo "必须给 --label（如 baseline / after-field-registry）" >&2
  exit 2
fi

OUT="${OUT:-$HOME/Desktop/adb-logs/gfxinfo-${LABEL}-$(date +%Y%m%d-%H%M%S).txt}"
mkdir -p "$(dirname "$OUT")"

if ! adb shell pm path "$PKG" >/dev/null 2>&1; then
  echo "包未安装: $PKG" >&2
  exit 1
fi

# 临时锁竖屏：平板放桌上会在两次采集之间自转，横屏走双栏布局导致同一坐标落到详情栏（甚至 Y 超出横屏
# 高度滑到屏外，total=0 帧），前后数据不可比。
#
# **必须用 `cmd window`**：本机（OPD2515 / Android 16）`settings put system user_rotation` 只对桌面有效，
# 应用一进前台就翻回横屏（`mFixedToUserRotation=false`，机型允许应用自决方向）。
# `cmd window fixed-to-user-rotation enabled` + `user-rotation lock 0` 才能把前台应用也压成竖屏。
# 退出时（含失败/中断）还原原值。
ORIG_ACCEL="$(adb shell settings get system accelerometer_rotation 2>/dev/null | tr -d '\r' || true)"
ORIG_FIXED="$(adb shell cmd window fixed-to-user-rotation 2>/dev/null | tr -d '\r' || true)"
ORIG_WM_ROT="$(adb shell cmd window user-rotation 2>/dev/null | tr -d '\r' || true)"

restore_rotation() {
  if [[ "$ORIG_WM_ROT" == lock* ]]; then
    adb shell cmd window user-rotation "$ORIG_WM_ROT" >/dev/null 2>&1 || true
  else
    adb shell cmd window user-rotation free >/dev/null 2>&1 || true
  fi
  [[ -n "$ORIG_FIXED" ]] && adb shell cmd window fixed-to-user-rotation "$ORIG_FIXED" >/dev/null 2>&1 || true
  [[ "$ORIG_ACCEL" =~ ^[0-9]+$ ]] && adb shell settings put system accelerometer_rotation "$ORIG_ACCEL" >/dev/null 2>&1 || true
  echo "[bench] 已还原旋转设置（accelerometer_rotation=${ORIG_ACCEL:-未知} fixed-to-user-rotation=${ORIG_FIXED:-未知} user-rotation=${ORIG_WM_ROT:-未知}）"
}
trap restore_rotation EXIT

# 只锁传感器自转（基线即此条件）。`fixed-to-user-rotation` 是**仅在应用翻横屏时**才动用的兜底覆盖，
# 见下方启动后的方向校验——本机自然方向即竖屏，物理竖屏时无需覆盖，保持与基线同条件。
adb shell settings put system accelerometer_rotation 0 >/dev/null 2>&1 || true

# 尺寸取**截图真实像素**：`wm size` 给自然尺寸、`dumpsys window` 的 cur= 在多显示/平板上可能给另一个
# 显示的横向尺寸，两者都会算出错误坐标系。截图尺寸即当前显示态，唯一可靠。
screen_size() {
  local shot
  shot="$(mktemp -t gfxbench).png"
  adb exec-out screencap -p > "$shot"
  python3 - "$shot" <<'PY'
import struct, sys
with open(sys.argv[1], "rb") as f:
    head = f.read(33)
# PNG: 8B signature + 4B length + 'IHDR' + width(4B) + height(4B)
w, h = struct.unpack(">II", head[16:24])
print(f"{w}x{h}")
PY
  rm -f "$shot"
}

# 前台 Activity 字段名跨版本不一致：旧版 mResumedActivity，Android 14+ 为 topResumedActivity /
# ResumedActivity；再回退 window 的 mCurrentFocus。全程容错，命中不到只返回空串（不得因 set -e 早退）。
foreground_pkg() {
  local out
  out="$( { adb shell dumpsys activity activities 2>/dev/null || true; } | tr -d '\r' \
    | grep -Eo '(topResumedActivity|mResumedActivity|ResumedActivity)[=:][^}]*' \
    | grep -Eo '[a-zA-Z0-9_.]+/[a-zA-Z0-9_.]+' | head -1 || true)"
  if [[ -z "$out" ]]; then
    out="$( { adb shell dumpsys window 2>/dev/null || true; } | tr -d '\r' \
      | grep -Eo 'mCurrentFocus=[^}]*' \
      | grep -Eo '[a-zA-Z0-9_.]+/[a-zA-Z0-9_.]+' | head -1 || true)"
  fi
  printf '%s' "$out"
}

assert_foreground() {
  local stage="$1" fg
  fg="$(foreground_pkg || true)"
  if [[ "$fg" != "$PKG"/* ]]; then
    echo "[bench] 采集无效（阶段 ${stage}）：前台不是目标应用，实际为 '${fg:-未知}'" >&2
    echo "[bench] 常见原因：滑动触发了系统手势离开应用、或应用未成功启动" >&2
    return 1
  fi
  echo "[bench] 前台校验通过（阶段 ${stage}）：${fg}"
}

# 锁屏挡在应用之上时，dumpsys 仍会把 MainActivity 报成前台，但 input swipe 全部喂给 keyguard，
# 结果是 total=0 帧的空数据。adb 无法解带密码的锁屏，只能提前拦下让人工解锁。
assert_unlocked() {
  local locked
  locked="$(grep -m1 -o 'mDreamingLockscreen=[a-z]*' < <(adb shell dumpsys window 2>/dev/null) | cut -d= -f2)"
  if [[ "$locked" == "true" ]]; then
    echo "[bench] 设备处于锁屏，滑动会被 keyguard 吞掉（total=0 帧）。请人工解锁后重跑。" >&2
    exit 3
  fi
}

echo "[bench] pkg=$PKG label=$LABEL swipes=$SWIPES"
assert_unlocked

adb shell am force-stop "$PKG"
adb shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1
sleep 6
assert_foreground "启动后"

# 方向必须在**应用启动之后**才算数：本机（OPD2515）在启动应用的瞬间会翻回横屏，若沿用启动前测得的
# 竖屏尺寸算坐标，Y 起点会超出横屏高度 → 滑到屏幕外 → total=0 帧，数据全废（曾误判为「列表滚到底」）。
# 逐个候选 user_rotation 试到真竖屏为止；试不出来就报错退出，绝不用横屏数据冒充竖屏基线。
# 已是竖屏（本机自然方向）→ 不动任何旋转覆盖，与基线同条件
SIZE="$(screen_size)"
W="${SIZE%x*}"
H="${SIZE#*x}"
if [[ "$H" -gt "$W" ]]; then
  echo "[bench] 启动后即竖屏（${W}x${H}），未动旋转覆盖（与基线同条件）"
else
  echo "[bench] 启动后为横屏（${W}x${H}），启用 fixed-to-user-rotation 兜底压成竖屏"
  adb shell cmd window fixed-to-user-rotation enabled >/dev/null 2>&1 || true
  W=""; H=""
fi

for rot in 0 1 3 2; do
  [[ -n "$W" ]] && break
  adb shell cmd window user-rotation lock "$rot" >/dev/null 2>&1 || true
  sleep 2.5
  SIZE="$(screen_size)"
  W="${SIZE%x*}"
  H="${SIZE#*x}"
  if [[ "$H" -gt "$W" ]]; then
    echo "[bench] 竖屏确认：user-rotation lock ${rot} display=${W}x${H}"
    break
  fi
  echo "[bench] user-rotation lock ${rot} 仍为横屏（${W}x${H}），换下一个候选"
  W=""; H=""
done
if [[ -z "$W" ]]; then
  echo "[bench] 采集无效：无法锁到竖屏，横屏双栏数据与竖屏基线不可比" >&2
  exit 1
fi
assert_foreground "锁竖屏后"

# X 取宽度 25%：竖屏单栏落在资讯流内（横屏双栏会落到详情栏，列表不滚）
X=$((W * 25 / 100))
# 起止点都避开底部手势区与顶部状态栏，防止把系统返回/最近任务手势当成滚动
Y_FROM=$((H * 70 / 100))
Y_TO=$((H * 38 / 100))
DUR=300
ORIENT="portrait"
echo "[bench] display=${W}x${H} orient=${ORIENT} swipe=x${X} ${Y_FROM}->${Y_TO}"

# 清零统计，只统计滚动区间
adb shell dumpsys gfxinfo "$PKG" reset >/dev/null

for _ in $(seq 1 "$SWIPES"); do
  adb shell input swipe "$X" "$Y_FROM" "$X" "$Y_TO" "$DUR"
  sleep 0.45
done
sleep 1

# 滚完仍须在应用内，否则中途离开过应用，数据不可比
assert_foreground "滚动后"

adb shell dumpsys gfxinfo "$PKG" framestats > "$OUT" 2>&1
adb exec-out screencap -p > "${OUT%.txt}.png" 2>/dev/null || true
echo "[bench] 全量落盘: $OUT"
echo "[bench] 收尾截图: ${OUT%.txt}.png（须人工确认停在含 chip 的可滚动列表）"

python3 - "$OUT" "$LABEL" "${W}x${H}" "${X},${Y_FROM}->${X},${Y_TO}@${DUR}ms" "$SWIPES" <<'PY'
import re, sys
path, label, display, gesture, swipes = sys.argv[1:6]
text = open(path, errors="replace").read()

def one(pattern, cast=str):
    m = re.search(pattern, text)
    return cast(m.group(1)) if m else None

total = one(r"Total frames rendered:\s*(\d+)", int)
janky = one(r"Janky frames:\s*(\d+)", int)
janky_pct = one(r"Janky frames:\s*\d+\s*\(([\d.]+)%\)", float)
p50 = one(r"50th percentile:\s*(\d+)ms", int)
p90 = one(r"90th percentile:\s*(\d+)ms", int)
p95 = one(r"95th percentile:\s*(\d+)ms", int)
p99 = one(r"99th percentile:\s*(\d+)ms", int)
missed_vsync = one(r"Number Missed Vsync:\s*(\d+)", int)
slow_ui = one(r"Number Slow UI thread:\s*(\d+)", int)
slow_draw = one(r"Number Slow Draw:\s*(\d+)", int)

print(f"METRIC label={label} total={total} janky={janky} jankyPct={janky_pct} "
      f"p50={p50} p90={p90} p95={p95} p99={p99} "
      f"missedVsync={missed_vsync} slowUi={slow_ui} slowDraw={slow_draw}")
# 对比「改造后」时须核对 display / gesture / swipes 三项与基线完全一致，否则数据不可比
w, h = (int(v) for v in display.split("x"))
orient = "landscape" if w > h else "portrait"
print(f"PARAMS label={label} display={display} orient={orient} gesture={gesture} swipes={swipes}")
if total is not None and total < 200:
    print(f"WARN label={label} 仅渲染 {total} 帧，列表很可能未真正滚动（坐标落在非滚动区？），"
          f"该次数据不可用于前后对比")
PY
