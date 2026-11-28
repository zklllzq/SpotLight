#!/usr/bin/env bash
# 文件行数 × git 触及次数相关性。热点榜不得再出现新的 >1200 行文件。
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"
python3 - <<'PY'
import math, subprocess
from pathlib import Path

root = Path("app/src/main/java/com/xmankevin/lightspot")
files = [p for p in root.rglob("*.kt") if p.is_file()]
rel = [str(p.relative_to(root)).replace("\\", "/") for p in files]
lines = {r: sum(1 for _ in open(root / r, encoding="utf-8", errors="replace")) for r in rel}

log = subprocess.check_output(
    ["git", "log", "--pretty=format:", "--name-only", "--", str(root)],
    text=True,
)
churn = {r: 0 for r in rel}
prefix = "app/src/main/java/com/xmankevin/lightspot/"
for line in log.splitlines():
    line = line.strip()
    if not line.startswith(prefix) or not line.endswith(".kt"):
        continue
    r = line[len(prefix):]
    if r in churn:
        churn[r] += 1

pairs = [(lines[r], churn[r], r) for r in rel if churn[r] > 0]
n = len(pairs)
xs = [p[0] for p in pairs]
ys = [p[1] for p in pairs]
mean_x = sum(xs) / n
mean_y = sum(ys) / n
num = sum((x - mean_x) * (y - mean_y) for x, y in zip(xs, ys))
den_x = math.sqrt(sum((x - mean_x) ** 2 for x in xs))
den_y = math.sqrt(sum((y - mean_y) ** 2 for y in ys))
corr = (num / (den_x * den_y)) if den_x and den_y else float("nan")
print(f"files_with_churn={n} corr(lines,commits)={corr:.4f}")
print("top-20 by commits:")
for commits, line_count, path in sorted(((c, l, r) for l, c, r in pairs), reverse=True)[:20]:
    flag = "  >1200" if line_count > 1200 else ""
    print(f"  {commits:4d} commits  {line_count:5d} lines  {path}{flag}")
over = [r for r, nlines in lines.items() if nlines > 1200]
if over:
    print("FAIL files >1200:")
    for r in over:
        print(f"  {lines[r]} {r}")
    raise SystemExit(1)
print("OK no file >1200")
PY
