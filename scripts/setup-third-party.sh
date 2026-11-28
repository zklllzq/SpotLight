#!/usr/bin/env bash
# 自动化拉取端侧依赖：sqlite-vec（llama.cpp 已移除，改用 MNN-LLM）。
# 在项目根目录执行：bash scripts/setup-third-party.sh
# 版本钉在下面的 SQLITE_VEC_TAG / SQLITE_AMALG_ID；要升级就改这两个值。
set -e
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
THIRD_PARTY="$ROOT/third_party"

mkdir -p "$THIRD_PARTY"
cd "$THIRD_PARTY"

# Gradle 每次 preBuild 都会跑本脚本。版本以文件内容为准（头文件随仓库提交），已对齐时立即退出。
SQLITE_VEC_TAG="v0.1.10-alpha.4"
SQLITE_AMALG_ID="3540100"
ready() {
  [ -f "sqlite-vec/sqlite-vec.h" ] && [ -f "sqlite-vec/sqlite-vec.c" ] \
    && [ -f "sqlite-amalgamation/sqlite3.h" ] && [ -f "sqlite-amalgamation/sqlite3ext.h" ] \
    && grep -q '"3.54.1"' sqlite-amalgamation/sqlite3.h \
    && grep -q "$SQLITE_VEC_TAG" sqlite-vec/sqlite-vec.h
}
if ready; then
  echo "sqlite-vec ${SQLITE_VEC_TAG} and SQLite ${SQLITE_AMALG_ID} already prepared."
  exit 0
fi

if ! grep -q "$SQLITE_VEC_TAG" sqlite-vec/sqlite-vec.h 2>/dev/null || [ ! -f sqlite-vec/sqlite-vec.c ]; then
  echo "Preparing sqlite-vec ${SQLITE_VEC_TAG}..."
  rm -rf sqlite-vec
  git clone --depth 1 --branch "${SQLITE_VEC_TAG}" https://github.com/asg017/sqlite-vec.git
  if [ -f "sqlite-vec/sqlite-vec.h.tmpl" ]; then
    echo "Generating sqlite-vec.h..."
    VERSION="$(cat sqlite-vec/VERSION)"
    DATE="$(date -u +%Y-%m-%dT%H:%M:%SZ)"
    SOURCE="$(cd sqlite-vec && git log -n 1 --pretty=format:%H -- VERSION 2>/dev/null || echo '')"
    VERSION_MAJOR="$(echo "$VERSION" | cut -d. -f1)"
    VERSION_MINOR="$(echo "$VERSION" | cut -d. -f2)"
    VERSION_PATCH="$(echo "$VERSION" | cut -d. -f3 | cut -d- -f1)"
    sed -e "s|\${VERSION}|$VERSION|g" -e "s|\${DATE}|$DATE|g" -e "s|\${SOURCE}|$SOURCE|g" \
        -e "s|\${VERSION_MAJOR}|$VERSION_MAJOR|g" -e "s|\${VERSION_MINOR}|$VERSION_MINOR|g" -e "s|\${VERSION_PATCH}|$VERSION_PATCH|g" \
        < sqlite-vec/sqlite-vec.h.tmpl > sqlite-vec/sqlite-vec.h
  fi
fi
if [ ! -f "sqlite-vec/sqlite-vec.h" ] || [ ! -f "sqlite-vec/sqlite-vec.c" ]; then
  echo "Error: sqlite-vec ${SQLITE_VEC_TAG} 缺少 sqlite-vec.h 或 sqlite-vec.c" >&2
  exit 1
fi

if ! grep -q '"3.54.1"' sqlite-amalgamation/sqlite3.h 2>/dev/null; then
  SQLITE_AMALG_URL="https://sqlite.org/2026/sqlite-amalgamation-${SQLITE_AMALG_ID}.zip"
  echo "Downloading SQLite amalgamation ${SQLITE_AMALG_ID}..."
  STAGE="$(mktemp -d)"
  # sqlite.org 的 IPv6 会空响应或极慢，固定走 IPv4。
  curl -4 -fL --http1.1 --connect-timeout 20 --max-time 180 --retry 3 --retry-delay 2 \
    "$SQLITE_AMALG_URL" -o "$STAGE/amalg.zip"
  unzip -o "$STAGE/amalg.zip" -d "$STAGE"
  if [ ! -f "$STAGE/sqlite-amalgamation-${SQLITE_AMALG_ID}/sqlite3.h" ]; then
    echo "Error: SQLite 压缩包里没有 sqlite3.h" >&2
    rm -rf "$STAGE"
    exit 1
  fi
  rm -rf sqlite-amalgamation
  mkdir -p sqlite-amalgamation
  mv "$STAGE/sqlite-amalgamation-${SQLITE_AMALG_ID}/sqlite3.h" \
     "$STAGE/sqlite-amalgamation-${SQLITE_AMALG_ID}/sqlite3ext.h" \
     sqlite-amalgamation/
  rm -rf "$STAGE"
fi
if ! grep -q '"3.54.1"' sqlite-amalgamation/sqlite3.h; then
  echo "Error: sqlite3.h 不是 3.54.1" >&2
  exit 1
fi

echo "Done. Next: ./gradlew assembleDebug (CMake 会检测 third_party 并启用真实推理与 sqlite-vec 构建)."
