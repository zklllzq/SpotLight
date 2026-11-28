#!/usr/bin/env bash
# 跑 trace_processor 对 perfetto trace 做 LS.* 与帧级分析
# queries.sql 用 `-- @@ title` 分块；本脚本按块分别调用 trace_processor
set -euo pipefail

TRACE="${1:-}"
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
TP_DIR="$SCRIPT_DIR/bin"
TP="$TP_DIR/trace_processor"
QUERIES="$SCRIPT_DIR/queries.sql"
TRACES="$SCRIPT_DIR/traces"

if [[ -z "$TRACE" ]]; then
  if [[ -f "$TRACES/.latest" ]]; then
    TRACE="$(cat "$TRACES/.latest")"
  else
    echo "[err] 请指定 trace 文件，或先运行 record.sh" >&2
    exit 1
  fi
fi

if [[ ! -f "$TRACE" ]]; then
  echo "[err] trace 不存在: $TRACE" >&2
  exit 1
fi

mkdir -p "$TP_DIR"
if [[ ! -x "$TP" ]]; then
  echo "[i] 下载 trace_processor"
  curl -fL -o "$TP" https://get.perfetto.dev/trace_processor
  chmod +x "$TP"
fi

REPORT="${TRACE%.perfetto-trace}.analysis.txt"
: > "$REPORT"

echo "[i] 按块执行查询: $QUERIES" | tee -a "$REPORT"

# 用 awk 把 queries.sql 按 "-- @@ title" 切块
TMPDIR="$(mktemp -d)"
trap 'rm -rf "$TMPDIR"' EXIT

awk -v outdir="$TMPDIR" '
  BEGIN { n = 0 }
  /^-- @@ / {
    n++
    title = substr($0, 7)
    titles[n] = title
    file = sprintf("%s/block_%02d.sql", outdir, n)
    files[n] = file
    next
  }
  n > 0 { print >> files[n] }
  END {
    for (i = 1; i <= n; i++) {
      print titles[i] > (outdir "/title_" sprintf("%02d", i) ".txt")
    }
    print n > (outdir "/count.txt")
  }
' "$QUERIES"

N="$(cat "$TMPDIR/count.txt")"
echo "[i] 共 $N 块" | tee -a "$REPORT"

for i in $(seq 1 "$N"); do
  IDX=$(printf '%02d' "$i")
  TITLE="$(cat "$TMPDIR/title_$IDX.txt")"
  BLOCK="$TMPDIR/block_$IDX.sql"
  {
    echo
    echo "═══════════════════════════════════════════════════════════════"
    echo "$i) $TITLE"
    echo "═══════════════════════════════════════════════════════════════"
  } | tee -a "$REPORT"
  "$TP" -q "$BLOCK" "$TRACE" 2>/dev/null | tee -a "$REPORT" || {
    echo "[warn] 块 $i 执行失败" | tee -a "$REPORT"
  }
done

echo
echo "[ok] 完整报告: $REPORT"
echo "[i] 可视化: https://ui.perfetto.dev  导入: $TRACE"
