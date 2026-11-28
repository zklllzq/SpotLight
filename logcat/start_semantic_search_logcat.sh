#!/usr/bin/env bash
# 在「已连接设备」且 adb 在 PATH 的终端中执行，实时抓取语义搜索相关日志并写入文件。
# 用法: ./start_semantic_search_logcat.sh  或  bash start_semantic_search_logcat.sh

set -e
DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
LOG_FILE="$DIR/semantic_search_$(date +%Y%m%d_%H%M%S).log"

echo "Clearing logcat buffer..."
adb logcat -c
echo "Logcat started. Saving to: $LOG_FILE"
echo "Filter: LightSpot/SemanticSearch, LightSpot/Search (Debug). Press Ctrl+C to stop."
adb logcat -v time "LightSpot/SemanticSearch:D" "LightSpot/Search:D" "*:S" 2>&1 | tee "$LOG_FILE"
