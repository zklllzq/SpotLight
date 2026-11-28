#!/usr/bin/env bash
# 合并新生成的 baseline-prof.txt 前快速校验热点类是否存在。
# 用法:
#   ./scripts/check-baseline-prof.sh [PATH_TO_PROFILE.txt]
#   BASE=new.txt OLD=app/src/main/baseline-prof.txt ./scripts/check-baseline-prof.sh --diff
#
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
DEFAULT_PROFILE="$ROOT/app/src/main/baseline-prof.txt"

REQUIRED=(
  "ArticleDetailOverlayKt"
  "ArticleScreenKt"
  "HomeScreenKt"
  "HomeScreenComponentsKt"
  "NavTransitions"
  "ArticleBlockListKt"
)

diff_two() {
  local old="${OLD:-$DEFAULT_PROFILE}"
  local new="${NEW:-}"
  if [[ -z "$new" || ! -f "$new" ]]; then
    echo "用法: OLD=path/to/old NEW=path/to/new $0 --diff" >&2
    exit 2
  fi
  echo "=== diff -u (旧 → 新)，重点看 +L… 增删 ===" >&2
  diff -u "$old" "$new" || true
  echo "" >&2
  echo "--- NEW 文件中 REQUIRED 命中 ---" >&2
  for key in "${REQUIRED[@]}"; do
    if grep -q "Lcom/.*${key}[;/]" "$new" 2>/dev/null || grep -qF "${key}" "$new"; then
      echo "  OK  ${key}" >&2
    else
      echo "  !!  missing pattern for ${key}" >&2
    fi
  done
}

check_file() {
  local f="$1"
  if [[ ! -f "$f" ]]; then
    echo "文件不存在: $f" >&2
    exit 1
  fi
  local missing=()
  for key in "${REQUIRED[@]}"; do
    # hand-maintained baseline uses lines like Lcom/.../ArticleScreenKt;
    if ! grep -qE "(Lcom/.*/)?${key}[;/]|/${key};" "$f"; then
      missing+=("$key")
    fi
  done
  if [[ ${#missing[@]} -gt 0 ]]; then
    echo "FAIL: 下列热点类名未在 $f 中出现:" >&2
    printf '  - %s\n' "${missing[@]}" >&2
    exit 1
  fi
  echo "OK: $f 含 ArticleDetailOverlayKt / ArticleScreenKt / HomeScreenKt 等校验项。"
}

if [[ "${1:-}" == "--diff" ]]; then
  diff_two
  exit 0
fi

PROFILE="${1:-$DEFAULT_PROFILE}"
check_file "$PROFILE"
