#!/usr/bin/env bash
# RSS 正文图媒体探测（v14803 P3）
# 对 FeedSources 预置 9 源拉 RSS、抽 img URL，HEAD/Range 嗅探 HEIC / gainmap / Motion。
#
# 用法:
#   ./scripts/audit-rss-media-urls.sh
#   ./scripts/audit-rss-media-urls.sh --check-baseline
#   ./scripts/audit-rss-media-urls.sh --articles-per-feed 5 --max-images-probe 12
#
# 产物: build/reports/rss-media-audit/report.{json,md}
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

PYTHON="${PYTHON:-python3}"
if ! command -v "$PYTHON" >/dev/null 2>&1; then
  echo "错误：未找到 python3，请安装 Python 3。" >&2
  exit 2
fi

exec "$PYTHON" "$ROOT/scripts/audit-rss-media-urls.py" \
  --baseline "$ROOT/scripts/rss-media-audit-baseline.json" \
  --output-dir "$ROOT/build/reports/rss-media-audit" \
  "$@"
