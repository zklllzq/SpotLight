#!/usr/bin/env bash
# Release 冷启动耗时测试（口径固定，跨次可比）：
#   每次 am force-stop → 等 3 秒 → am start -W → 等 5 秒；默认 10 次。
#   冷启动耗时 = 首页就绪（HomeReady）：首页首帧 reportFullyDrawn，读系统日志「Fully drawn <组件>: +Nms」，
#   起点与 am start -W 相同。TotalTime 只到应用首帧（品牌启动页），仅作参考。
#   结果写 ~/Desktop/adb-logs/release-coldstart-YYYYMMDD-HHMM.txt（每行 run=N LaunchState= HomeReady= TotalTime= WaitTime=，
#   文件头 # 行记录设备 / 版本）。同设备各份记录逐次列出。禁止把这些次数合并成一条再比。
#   旧记录没有 HomeReady：品牌启动页之前首帧就是首页，按 TotalTime 计；文件头带 home_ready=unavailable 的记录不参与对比。
#
# 用法：
#   ./scripts/coldstart-release.sh                       # 10 次；同设备各份记录逐次列出，不合并
#   ./scripts/coldstart-release.sh --runs 20
#   ./scripts/coldstart-release.sh --no-compare
#   ./scripts/coldstart-release.sh --compare a.txt b.txt # 只与指定历史记录对比
#   ./scripts/coldstart-release.sh --out-dir <目录>      # 结果写到别处（不进历史，如刷新 baseline profile 时的采集）
#   ANDROID_SERIAL=<serial> ./scripts/coldstart-release.sh
#
# 前提：release 已用 scripts/install-release.sh 安装（带 .dm）；屏幕亮且已解锁。不满足即退出，不操作设备界面。
# 跨设备的记录不可比：对比时只取文件头 serial 与本机一致、或无文件头的旧记录。
set -euo pipefail

PKG="com.xmankevin.lightspot"
ACTIVITY="$PKG/.MainActivity"
RUNS=10
COMPARE=1
COMPARE_FILES=()
OUT_DIR="$HOME/Desktop/adb-logs"

while [[ $# -gt 0 ]]; do
  case "$1" in
    --runs) RUNS="$2"; shift 2 ;;
    --no-compare) COMPARE=0; shift ;;
    --out-dir) OUT_DIR="$2"; shift 2 ;;
    --compare) shift; while [[ $# -gt 0 && "$1" != --* ]]; do COMPARE_FILES+=("$1"); shift; done ;;
    -h|--help) sed -n '2,19p' "$0"; exit 0 ;;
    *) echo "未知参数：$1" >&2; exit 2 ;;
  esac
done

[[ "$RUNS" =~ ^[0-9]+$ && "$RUNS" -ge 1 ]] || { echo "--runs 须为正整数" >&2; exit 2; }

DEVICES=$(adb devices | awk 'NR>1 && $2=="device"{print $1}')
[[ -n "$DEVICES" ]] || { echo "没有已连接设备" >&2; exit 1; }
if [[ -z "${ANDROID_SERIAL:-}" && $(echo "$DEVICES" | wc -l | tr -d ' ') -gt 1 ]]; then
  echo "连接了多台设备，请用 ANDROID_SERIAL 指定：$DEVICES" >&2; exit 1
fi
SERIAL="${ANDROID_SERIAL:-$DEVICES}"
export ANDROID_SERIAL="$SERIAL"

PKG_INFO=$(adb shell dumpsys package "$PKG" | tr -d '\r')
VERSION=$(echo "$PKG_INFO" | awk -F= '/versionName=/{print $2; exit}')
UPDATED=$(echo "$PKG_INFO" | awk -F= '/lastUpdateTime=/{print $2; exit}')
[[ -n "$VERSION" ]] || { echo "设备上没有 $PKG（先 ./scripts/install-release.sh --build）" >&2; exit 1; }

# 只取首条状态行后立刻停。ColorOS 的 dumpsys power 后面挂很长的唤醒锁历史，
# 整段读进变量再 echo 会因过大失败，开头的 Awake 被当成没读到，误报「屏幕未点亮」。
# 这几条都是读到目标行就停。pipefail 开着时，上游 adb 被提前关掉会以 141 退出，把整个脚本带走。
set +o pipefail
WAKE=$(adb shell dumpsys power | tr -d '\r' | awk '/mWakefulness=/ && !/Changing/{print; exit}')
GUARD=$(adb shell dumpsys window | tr -d '\r' | awk '/isKeyguardShowing=/{print; exit}')
DEXOPT=$(adb shell dumpsys package dexopt | tr -d '\r' | awk -v p="[$PKG]" '$0 ~ "^ *\\" p {f=1; next} f && /status=/{print; exit}' | sed 's/^ *//')
set -o pipefail
[[ "$WAKE" == *"mWakefulness=Awake"* ]] || { echo "屏幕未点亮（读到：${WAKE:-无}）：请点亮并解锁后重试" >&2; exit 1; }
[[ "$GUARD" != *"isKeyguardShowing=true"* ]] || { echo "处于锁屏：请解锁后重试" >&2; exit 1; }

MODEL=$(adb shell getprop ro.product.model | tr -d '\r')
SDK=$(adb shell getprop ro.build.version.sdk | tr -d '\r')

mkdir -p "$OUT_DIR"
OUT="$OUT_DIR/release-coldstart-$(date +%Y%m%d-%H%M).txt"
{
  echo "# device=$MODEL serial=$SERIAL sdk=$SDK"
  echo "# package=$PKG versionName=$VERSION lastUpdateTime=$UPDATED"
  echo "# dexopt=$DEXOPT"
  echo "# method=force-stop,sleep3,am start -W,sleep5,Fully drawn runs=$RUNS"
} > "$OUT"

# 本次启动的首页就绪耗时：系统在 reportFullyDrawn 后打「ActivityTaskManager: Fully drawn <组件>: +Nms」
# （ColorOS 不写 wm_activity_fully_drawn_time 事件）。该行不带 ActivityRecord，按时间认：
# 取本次 wm_activity_launch_time 之后的第一条；没有则记 NA。threadtime 前 18 位定宽，同年内可按字符串比较。
# 日志来自每次启动前开的实时抓取（见循环）：系统日志缓冲小、ColorOS 写得多，事后 logcat -d 会被冲掉。
# 解析一律 LC_ALL=C：别的应用写进日志的非法 UTF-8 字节不得中断管道。
# $1 = 本次 am start 之前的设备时间；$2 = 本次实时抓取的日志文件。
home_ready_ms() {
  set +o pipefail
  local not_before="$1" log="$2" launch_at
  launch_at=$(LC_ALL=C tr -d '\r' < "$log" | LC_ALL=C awk -v c="$ACTIVITY" -v nb="$not_before" '
    t == "" && index($0, "wm_activity_launch_time: ") && index($0, "," c ",") && substr($0, 1, 18) >= nb { t = substr($0, 1, 18) }
    END { print t }')
  if [[ -z "$launch_at" ]]; then echo NA; set -o pipefail; return; fi
  LC_ALL=C tr -d '\r' < "$log" | LC_ALL=C awk -v c="$ACTIVITY" -v since="$launch_at" '
    !found && index($0, "Fully drawn " c ": +") && substr($0, 1, 18) >= since {
      d = substr($0, index($0, ": +") + 3); ms = 0
      if (match(d, /^[0-9]+s/)) { ms += substr(d, 1, RLENGTH - 1) * 1000; d = substr(d, RLENGTH + 1) }
      if (match(d, /^[0-9]+ms/)) { ms += substr(d, 1, RLENGTH - 2) }
      found = 1
    }
    END { print found ? ms : "NA" }'
  set -o pipefail
}

echo "设备 $MODEL ($SERIAL) · $PKG $VERSION · $DEXOPT"
LOGCAT_LOG="$(mktemp -t coldstart-logcat.XXXXXX)"
LOGCAT_PID=""
stop_logcat() {
  if [[ -n "$LOGCAT_PID" ]]; then
    kill "$LOGCAT_PID" 2>/dev/null || true
    wait "$LOGCAT_PID" 2>/dev/null || true
    LOGCAT_PID=""
  fi
}
trap 'stop_logcat; rm -f "$LOGCAT_LOG"' EXIT
MISSING=0
for i in $(seq 1 "$RUNS"); do
  adb shell am force-stop "$PKG"
  sleep 3
  START_AT="$(adb shell "date '+%m-%d %H:%M:%S'" | tr -d '\r').000"
  # 先开实时抓取再启动：启动前已在缓冲里的行随首段导出，之后的行实时写入，不会被缓冲冲掉。
  adb logcat -v threadtime -b main,system,events > "$LOGCAT_LOG" 2>/dev/null &
  LOGCAT_PID=$!
  if [[ "${COLDSTART_FORCE_CANDYBAR_LANDSCAPE:-}" == 1 ]]; then
    R=$(adb shell am start -W -n "$ACTIVITY" --ez qa_force_candybar_landscape true 2>&1 | tr -d '\r')
  else
    R=$(adb shell am start -W -n "$ACTIVITY" 2>&1 | tr -d '\r')
  fi
  S=$(echo "$R" | awk -F': ' '/LaunchState/{print $2}')
  T=$(echo "$R" | awk -F': ' '/TotalTime/{print $2}')
  W=$(echo "$R" | awk -F': ' '/WaitTime/{print $2}')
  sleep 5
  stop_logcat
  H=$(home_ready_ms "$START_AT" "$LOGCAT_LOG")
  [[ "$H" == "NA" ]] && MISSING=$((MISSING + 1))
  echo "run=$i LaunchState=$S HomeReady=$H TotalTime=$T WaitTime=$W" | tee -a "$OUT"
done
echo "已保存：$OUT"
if [[ "$MISSING" -gt 0 ]]; then
  echo "有 $MISSING 次没读到首页就绪（5 秒内未 reportFullyDrawn，或实时抓取没收到本次启动日志），这些次不计入对比" >&2
fi

[[ "$COMPARE" -eq 1 ]] || exit 0

if [[ ${#COMPARE_FILES[@]} -eq 0 ]]; then
  while IFS= read -r f; do [[ "$f" != "$OUT" ]] && COMPARE_FILES+=("$f"); done \
    < <(find "$OUT_DIR" -maxdepth 1 -name 'release-coldstart-*.txt' 2>/dev/null | sort)
fi

python3 - "$OUT" "$SERIAL" "${COMPARE_FILES[@]}" <<'PY'
import os, re, statistics as st, sys

new_file, serial, *baselines = sys.argv[1:]

def load(path):
    text = open(path).read()
    header = re.search(r'^# device=.*serial=(\S+)', text, re.M)
    if re.search(r'^# home_ready=unavailable', text, re.M):
        return (header.group(1) if header else None), [], []
    runs = re.findall(r'^run=\d+ LaunchState=(\w*)(?: HomeReady=(\w+))? TotalTime=(\d+)', text, re.M)
    has_home = any(home for _, home, _ in runs)
    times, states = [], []
    for state, home, total in runs:
        value = home if has_home else total
        if value.isdigit():
            times.append(int(value))
            states.append(state)
    return (header.group(1) if header else None), times, states

def row(name, times, states):
    rest = times[1:] or times
    cold = f"{states.count('COLD')}/{len(states)}" if states else "-"
    print(f"{name:<30} {st.mean(times):7.1f} {st.median(times):7.1f} {min(times):5d} {max(times):5d} "
          f"{times[0]:6d} {st.mean(rest):9.1f} {cold:>6}")

print("\n冷启动耗时 = 首页就绪（旧记录为 TotalTime，当时首帧即首页）")
print(f"{'记录':<28} {'均值':>6} {'中位数':>5} {'最快':>4} {'最慢':>4} {'首次':>5} {'去首次均值':>6} {'COLD':>6}")
skipped = []
for path in baselines:
    dev, times, states = load(path)
    if not times:
        continue
    if dev is not None and dev != serial:
        skipped.append(os.path.basename(path))
        continue
    row(os.path.basename(path).removeprefix("release-coldstart-").removesuffix(".txt"), times, states)

_, new_times, new_states = load(new_file)
if not new_times:
    print("\n本次没有可用的首页就绪数据（HomeReady 全为 NA）")
    sys.exit(1)
row("本次 " + os.path.basename(new_file).removeprefix("release-coldstart-").removesuffix(".txt"), new_times, new_states)

if skipped:
    print(f"\n跳过其它设备的记录：{', '.join(skipped)}")
PY
