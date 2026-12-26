#!/usr/bin/env bash
# LightSpot：On-device Perfetto（替代 legacy systrace），用于与同 URL 文章做 A/B：网络/解析/缓存 vs 渲染。
#
# 用法示例：
#   chmod +x scripts/record_perfetto_article_ab.sh
#   ./scripts/record_perfetto_article_ab.sh [--serial SERIAL] [--seconds 25]
#
# 录制前先在本机想好「同 URL」复现路径（manifest 无 http deep link）：
#   - 两端先收藏同一篇文章，或
#   - 用搜索/历史进入固定 link，或
#   - 两台安装下保证 feed 第一条为同一源后点进（弱一致）。
#
# 脚本只负责：开始 perfetto → 你手动完成「冷启 / 点进文章 / 等正文稳定」→ 时间到自动落盘并 adb pull。
#
# 分析：用 https://ui.perfetto.dev 打开 .perfetto-trace，搜进程 com.xmankevin.lightspot / .debug，
#      再搜切片 LS.（见 app .../util/PerfTrace.kt）。
#
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

SERIAL=""
DURATION_SEC=25
LABEL=""
while [[ $# -gt 0 ]]; do
  case "$1" in
    -s|--serial) SERIAL="${2:?}"; shift 2 ;;
    --seconds) DURATION_SEC="${2:?}"; shift 2 ;;
    --label) LABEL="${2:?}"; shift 2 ;;
    -h|--help)
      echo "Usage: $0 [--serial ADB_SERIAL] [--seconds N] [--label NAME]"
      exit 0
      ;;
    *)
      echo "unknown arg: $1" >&2
      exit 2
      ;;
  esac
done

ADB=(adb)
[[ -n "$SERIAL" ]] && ADB=(adb -s "$SERIAL")

if ! grep -q $'\tdevice$' < <("${ADB[@]}" devices 2>/dev/null); then
  echo "adb: 无可用设备" >&2
  exit 4
fi

TS="$(date +%Y%m%d-%H%M%S)"
NAME="lightspot_ab${LABEL:+_${LABEL}}_${TS}.perfetto-trace"
# adb shell(uid=2000) 对 /sdcard 无写权（errno 13）；traced 产物只落 /data/misc/perfetto-traces
REMOTE="/data/misc/perfetto-traces/${NAME}"
LOCAL="${ROOT}/build/perfetto/${NAME}"
mkdir -p "$(dirname "$LOCAL")"

echo "==> remote: $REMOTE (${DURATION_SEC}s)"
echo "    现在开始：你完成一次「与 1.3.7 / debug 约定相同」的打开同文操作；时间到即结束。"
echo ""

# 各 ROM 对 perfetto 参数支持略有差异；以下为较通用集合（偏 UI + 调度 +  binder + 图形栈）
# 若失败：在设备上改用「开发者选项 → 系统跟踪」选应用后录屏式采集（更稳）。
"${ADB[@]}" shell "perfetto -o ${REMOTE} -t ${DURATION_SEC}s sched freq idle am wm gfx view binder hal dalvik ss input res memory"

echo "==> adb pull -> $LOCAL"
"${ADB[@]}" pull "$REMOTE" "$LOCAL" || {
  echo "pull 失败：试手动 adb pull $REMOTE" >&2
  exit 5
}
"${ADB[@]}" shell "rm -f ${REMOTE}" >/dev/null 2>&1 || true

echo "OK: $LOCAL"
echo "用浏览器打开 https://ui.perfetto.dev 拖入该文件；Process Track 里找你的包名，Timeline 搜 LS. 或 ArticleDebug / Choreographer / RenderThread."
