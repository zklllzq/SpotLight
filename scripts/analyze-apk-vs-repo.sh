#!/usr/bin/env bash
# 自动化：对比「历史 APK」与「当前仓库」—— native 版本、JNI 体积、jadx 反编译后 LlmTaskRouter 体量与关键 log 差异。
# 依赖：curl、unzip、python3；首次运行会下载 jadx 到 /tmp/jadx_install。
# 用法：
#   bash scripts/analyze-apk-vs-repo.sh "/path/to/LightSpot 1.3.7.apk"
#
set -euo pipefail
APK="${1:-}"
REPO_ROOT="$(cd "$(dirname "$0")/.." && pwd)"
if [[ -z "$APK" || ! -f "$APK" ]]; then
  echo "用法: $0 <apk路径>" >&2
  exit 1
fi

JADX_INSTALL="${JADX_INSTALL:-/tmp/jadx_install}"
JADX_VER="${JADX_VER:-1.5.2}"
if [[ ! -x "$JADX_INSTALL/bin/jadx" ]]; then
  mkdir -p "$(dirname "$JADX_INSTALL")"
  curl -sL -o "/tmp/jadx-${JADX_VER}.zip" "https://github.com/skylot/jadx/releases/download/v${JADX_VER}/jadx-${JADX_VER}.zip"
  unzip -q -o "/tmp/jadx-${JADX_VER}.zip" -d "$JADX_INSTALL"
fi

WORKDIR="${WORKDIR:-/tmp/lightspot_apk_analysis_$$}"
mkdir -p "$WORKDIR/unpacked"
unzip -q -o "$APK" -d "$WORKDIR/unpacked"

echo "========== 1) APK 元数据 =========="
if command -v aapt >/dev/null 2>&1; then
  aapt dump badging "$APK" 2>/dev/null | head -3 || true
else
  for d in "$HOME/Library/Android/sdk/build-tools"/*/aapt; do
    if [[ -x "$d" ]]; then "$d" dump badging "$APK" 2>/dev/null | head -3 && break; fi
  done
fi

echo
echo "========== 2) arm64 lib 体积与 libMNN 版本串 =========="
SO_DIR="$WORKDIR/unpacked/lib/arm64-v8a"
if [[ ! -d "$SO_DIR" ]]; then
  echo "无 lib/arm64-v8a（可能是 split）" >&2
else
  find "$SO_DIR" -maxdepth 1 -type f -name '*.so' -exec wc -c {} \;
  echo "--- strings libMNN (version line) ---"
  strings "$SO_DIR/libMNN.so" | grep -E '^[0-9]+\.[0-9]+\.[0-9]+$' | head -5 || true
  echo "--- strings liblightspot_mnn_jni (embedded x.y.z) ---"
  strings "$SO_DIR/liblightspot_mnn_jni.so" | grep -E '^[0-9]+\.[0-9]+\.[0-9]+$' | head -10 || true
fi

CUR_MNN="$REPO_ROOT/third_party/mnn/libs/arm64-v8a/libMNN.so"
if [[ -f "$CUR_MNN" ]]; then
  echo
  echo "========== 当前仓库 third_party libMNN.so 版本串 =========="
  strings "$CUR_MNN" | grep -E '^[0-9]+\.[0-9]+\.[0-9]+$' | head -5
fi

JNI_DBG=$(find "$REPO_ROOT/app/build/intermediates/cxx/Debug" -path '*/obj/arm64-v8a/liblightspot_mnn_jni.so' 2>/dev/null | head -1 || true)
if [[ -n "$JNI_DBG" && -f "$JNI_DBG" ]]; then
  echo
  echo "========== 当前本机 debug 产物 liblightspot_mnn_jni.so =========="
  ls -la "$JNI_DBG"
  echo "--- embedded x.y.z ---"
  strings "$JNI_DBG" | grep -E '^[0-9]+\.[0-9]+\.[0-9]+$|invalidateStale|npuHealth' | head -15 || true
fi

echo
echo "========== 3) jadx 反编译（仅 sources，约需数十秒）=========="
JOUT="$WORKDIR/decompiled"
rm -rf "$JOUT"
"$JADX_INSTALL/bin/jadx" -d "$JOUT" --show-bad-code --no-res "$APK" >/dev/null 2>&1 || true
OLD_ROUTER=$(find "$JOUT/sources" -path '*/com/xmankevin/lightspot/data/llm/LlmTaskRouter.java' | head -1)
NEW_ROUTER="$REPO_ROOT/app/src/main/java/com/xmankevin/lightspot/data/llm/LlmTaskRouter.kt"
if [[ -f "$OLD_ROUTER" && -f "$NEW_ROUTER" ]]; then
  echo "LlmTaskRouter 行数: APK(jadx)=$(wc -l < "$OLD_ROUTER")  仓库(kt)=$(wc -l < "$NEW_ROUTER")"
  echo "--- APK 中收藏一句话相关 log 片段（grep）---"
  rg 'generateFavoriteOneLineSummaryAndTags: parse failed' "$OLD_ROUTER" -n || true
  echo "--- 仓库中同系列 ---"
  rg 'generateFavoriteOneLineSummaryAndTags: parse failed' "$NEW_ROUTER" -n || true
fi

OLD_NATIVE=$(find "$JOUT/sources" -path '*/MnnNative.java' | head -1)
NEW_NATIVE="$REPO_ROOT/app/src/main/java/com/xmankevin/lightspot/native/MnnNative.kt"
if [[ -f "$OLD_NATIVE" && -f "$NEW_NATIVE" ]]; then
  echo "MnnNative 行数: APK(jadx)=$(wc -l < "$OLD_NATIVE")  仓库(kt)=$(wc -l < "$NEW_NATIVE")"
fi

echo
echo "========== 4) 完成；中间产物: $WORKDIR =========="
echo "可删除: rm -rf $WORKDIR"
exit 0
