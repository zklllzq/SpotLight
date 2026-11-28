#!/usr/bin/env bash
# 自动化拉取并编译 MNN-LLM 框架（3.6.2）
# 在项目根目录执行：bash scripts/setup-mnn-llm.sh
# 可选：bash scripts/setup-mnn-llm.sh --update  更新已有依赖到 3.6.2 并 re-apply LightSpot 补丁
# 可选：bash scripts/setup-mnn-llm.sh --rebuild  删除已编 .so 并强制重新编译
set -e
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
THIRD_PARTY="$ROOT/third_party"
MNN_DIR="$THIRD_PARTY/mnn"
MNN_LIBS_DIR="$THIRD_PARTY/mnn/libs/arm64-v8a"
MNN_TAG="3.6.2"
MNN_FORK_BRANCH="lightspot/mnn-3.6.2"
MNN_ENCODER_PATCH="$SCRIPT_DIR/patches/mnn-llm-encoder-${MNN_TAG}.patch"
UPDATE_MODE=false
REBUILD_MODE=false
[ "${1:-}" = "--update" ] && UPDATE_MODE=true
[ "${1:-}" = "--rebuild" ] && REBUILD_MODE=true

# KleidiAI v1.16.0 SME2 头文件哨兵：解压不完整时 CMake 会误判 kai/ 已存在而跳过下载
KLEIDIAI_COMMIT_SHA="1.16.0"
KLEIDIAI_SENTINEL_REL="kai/ukernels/matmul/pack/kai_lhs_quant_pack_qai8dxp_f32.h"

apply_lightspot_llm_encoder_patch() {
  if [ ! -f "$MNN_ENCODER_PATCH" ]; then
    echo "Error: LightSpot encoder patch missing: $MNN_ENCODER_PATCH"
    exit 1
  fi
  cd "$MNN_DIR"
  if git apply --reverse --check "$MNN_ENCODER_PATCH" 2>/dev/null; then
    echo "LightSpot llm encoder patch already applied."
    return 0
  fi
  echo "Applying LightSpot llm encoder patch for MNN ${MNN_TAG}..."
  if ! git apply "$MNN_ENCODER_PATCH"; then
    echo "Error: failed to apply $MNN_ENCODER_PATCH (llm.cpp/hpp conflict with upstream ${MNN_TAG})"
    exit 1
  fi
}

ensure_kleidiai_deps() {
  local deps_dir="$1"
  local src_dir="$deps_dir/kleidiai-${KLEIDIAI_COMMIT_SHA}"
  local sentinel="$src_dir/$KLEIDIAI_SENTINEL_REL"
  if [ -d "$src_dir" ] && [ ! -f "$sentinel" ]; then
    echo "Incomplete KleidiAI extract at $src_dir (missing SME2 headers); removing for re-download..."
    rm -rf "$src_dir" "$deps_dir/v${KLEIDIAI_COMMIT_SHA}.tar.gz"
  fi
}

verify_kleidiai_deps() {
  local deps_dir="$1"
  local sentinel="$deps_dir/kleidiai-${KLEIDIAI_COMMIT_SHA}/$KLEIDIAI_SENTINEL_REL"
  if [ ! -f "$sentinel" ]; then
    echo "Error: KleidiAI SME2 headers missing after CMake configure: $sentinel"
    echo "Try: bash scripts/setup-mnn-llm.sh --rebuild"
    exit 1
  fi
}

# 检查 ANDROID_NDK 环境变量；若未设置则尝试从 local.properties 的 sdk.dir 推导
if [ -z "${ANDROID_NDK:-}" ]; then
  SDK_DIR=""
  if [ -f "$ROOT/local.properties" ]; then
    SDK_DIR="$(grep '^sdk\.dir=' "$ROOT/local.properties" | head -n 1 | cut -d'=' -f2- | tr -d '\r' | sed 's/^[[:space:]]*//;s/[[:space:]]*$//' || true)"
  fi
  if [ -z "${SDK_DIR:-}" ] && [ -n "${ANDROID_HOME:-}" ]; then
    SDK_DIR="$ANDROID_HOME"
  fi
  # 允许从外部传入 ANDROID_NDK_VERSION；否则尝试读取本项目 ndkVersion（已在 app/build.gradle.kts 固定）
  ANDROID_NDK_VERSION="${ANDROID_NDK_VERSION:-30.0.16248370}"
  if [ -n "${SDK_DIR:-}" ] && [ -d "${SDK_DIR}/ndk/${ANDROID_NDK_VERSION}" ]; then
    export ANDROID_NDK="${SDK_DIR}/ndk/${ANDROID_NDK_VERSION}"
    echo "ANDROID_NDK is not set; inferred ANDROID_NDK=${ANDROID_NDK}"
  fi
fi

if [ -z "${ANDROID_NDK:-}" ]; then
  echo "Error: ANDROID_NDK environment variable is not set and could not be inferred."
  echo "Please set it to your Android NDK path, e.g.:"
  echo "  export ANDROID_NDK=\"/Users/<you>/Library/Android/sdk/ndk/30.0.16248370\""
  exit 1
fi

if [ ! -d "$ANDROID_NDK" ]; then
  echo "Error: ANDROID_NDK directory does not exist: $ANDROID_NDK"
  exit 1
fi

mkdir -p "$THIRD_PARTY"
cd "$THIRD_PARTY"

# Clone MNN（固定 tag ${MNN_TAG}）
if [ ! -d "mnn" ]; then
  echo "Cloning MNN ${MNN_TAG}..."
  git clone --depth 1 --branch "${MNN_TAG}" https://github.com/alibaba/MNN.git mnn
  cd mnn
  if [ -f .gitmodules ]; then
    git submodule update --init --recursive
  fi
  git checkout -B "${MNN_FORK_BRANCH}"
  apply_lightspot_llm_encoder_patch
  cd ..
elif [ "$UPDATE_MODE" = true ]; then
  echo "Updating MNN to ${MNN_TAG} (fork branch ${MNN_FORK_BRANCH})..."
  cd mnn
  git fetch origin "${MNN_TAG}" "${MNN_FORK_BRANCH}" 2>/dev/null || git fetch origin "${MNN_TAG}"
  if git show-ref --verify --quiet "refs/heads/${MNN_FORK_BRANCH}"; then
    git checkout "${MNN_FORK_BRANCH}"
  elif git show-ref --verify --quiet "refs/remotes/origin/${MNN_FORK_BRANCH}"; then
    git checkout -B "${MNN_FORK_BRANCH}" "origin/${MNN_FORK_BRANCH}"
  else
    git checkout -B "${MNN_FORK_BRANCH}" "${MNN_TAG}"
    apply_lightspot_llm_encoder_patch
  fi
  if [ -f .gitmodules ]; then
    git submodule update --init --recursive
  fi
  cd ..
  echo "MNN updated to $(cd mnn && git rev-parse --short HEAD) on branch $(cd mnn && git branch --show-current)."
else
  echo "MNN already present, skipping. Use --update to pull ${MNN_TAG} and re-apply patches."
fi

# --rebuild：删除已编 .so 和 CMake 构建目录以强制干净重编译
if [ "$REBUILD_MODE" = true ]; then
  if [ -d "$MNN_LIBS_DIR" ]; then
    echo "Removing $MNN_LIBS_DIR for rebuild..."
    rm -rf "$MNN_LIBS_DIR"
  fi
  BUILD_CACHE="$MNN_DIR/project/android/build_64_lightspot"
  if [ -d "$BUILD_CACHE" ]; then
    echo "Removing CMake build cache $BUILD_CACHE for clean rebuild..."
    rm -rf "$BUILD_CACHE"
  fi
fi

# 检查是否已编译（通过检查输出目录）
if [ -d "$MNN_LIBS_DIR" ] && [ -n "$(ls -A "$MNN_LIBS_DIR"/*.so 2>/dev/null)" ]; then
  echo "MNN libraries already built in $MNN_LIBS_DIR, skipping build."
  echo "Use --rebuild to force rebuild (enables encoder cache etc.). Use --update to pull latest MNN source."
  exit 0
fi

# 进入 MNN 的 project/android 目录
cd "$MNN_DIR/project/android"

# 尝试定位 cmake / ninja（优先使用 Android SDK 自带版本，避免本机未安装）
SDK_DIR_FOR_TOOLS=""
if [ -f "$ROOT/local.properties" ]; then
  SDK_DIR_FOR_TOOLS="$(grep '^sdk\.dir=' "$ROOT/local.properties" | head -n 1 | cut -d'=' -f2- | tr -d '\r' | sed 's/^[[:space:]]*//;s/[[:space:]]*$//' || true)"
fi
if [ -z "${SDK_DIR_FOR_TOOLS:-}" ] && [ -n "${ANDROID_HOME:-}" ]; then
  SDK_DIR_FOR_TOOLS="$ANDROID_HOME"
fi

# 与 app/build.gradle.kts externalNativeBuild.cmake.version 同一钉点，不用本机 PATH 上的其它 CMake。
CMAKE_VERSION_PIN="4.1.2"
CMAKE_BIN=""
NINJA_BIN=""
if [ -n "${SDK_DIR_FOR_TOOLS:-}" ] && [ -x "${SDK_DIR_FOR_TOOLS}/cmake/${CMAKE_VERSION_PIN}/bin/cmake" ]; then
  CMAKE_BIN="${SDK_DIR_FOR_TOOLS}/cmake/${CMAKE_VERSION_PIN}/bin/cmake"
  NINJA_BIN="${SDK_DIR_FOR_TOOLS}/cmake/${CMAKE_VERSION_PIN}/bin/ninja"
fi

if [ -z "${CMAKE_BIN:-}" ] || [ ! -x "${CMAKE_BIN:-}" ]; then
  echo "Error: cmake not found. Please install CMake or ensure Android SDK has CMake installed."
  echo "Hint: Android Studio -> SDK Manager -> SDK Tools -> CMake"
  exit 1
fi
if [ -z "${NINJA_BIN:-}" ] || [ ! -x "${NINJA_BIN:-}" ]; then
  echo "Error: ninja not found. Please install Ninja or ensure Android SDK has CMake installed (it ships ninja)."
  echo "Hint: Android Studio -> SDK Manager -> SDK Tools -> CMake"
  exit 1
fi

# 准备构建参数（A1/E1：ARM82 + SME2 + 单库 + KleidiAI + 16KB 页面对齐）
# MNN_ARM82：ARMv8.2 FP16；MNN_SME2：ARM SME2 指令加速（运行时检测，不支持的设备自动 fallback）
BUILD_ARGS=(
  "-DMNN_BUILD_LLM=true"
  "-DMNN_LOW_MEMORY=true"
  "-DMNN_CPU_WEIGHT_DEQUANT_GEMM=true"
  "-DMNN_SUPPORT_TRANSFORMER_FUSE=true"
  "-DMNN_OPENCL=true"
  "-DMNN_VULKAN=OFF"
  "-DMNN_ARM82=true"
  "-DMNN_SME2=ON"
  "-DMNN_HEXAGON=ON"
  "-DMNN_SEP_BUILD=OFF"
  "-DMNN_KLEIDIAI=ON"
)

# 1.4.9.14：应用推理只有 OpenCL / Hexagon / CPU。不再按本机 SDK 打开 QNN 或 NeuroPilot 后端。

# 创建构建目录
BUILD_DIR="build_64_lightspot"
mkdir -p "$BUILD_DIR"
ensure_kleidiai_deps "$MNN_DIR/project/android/$BUILD_DIR/_deps"
cd "$BUILD_DIR"

# 调用 MNN 的 build_64.sh，传入我们的参数
echo "Building MNN for Android arm64-v8a..."
"${CMAKE_BIN}" -G Ninja \
  -DCMAKE_MAKE_PROGRAM="${NINJA_BIN}" \
  ../../../ \
  -DCMAKE_TOOLCHAIN_FILE="$ANDROID_NDK/build/cmake/android.toolchain.cmake" \
  -DCMAKE_BUILD_TYPE=Release \
  -DANDROID_ABI="arm64-v8a" \
  -DANDROID_STL=c++_static \
  -DCMAKE_SHARED_LINKER_FLAGS="-Wl,-z,max-page-size=16384" \
  -DMNN_USE_LOGCAT=false \
  -DMNN_BUILD_BENCHMARK=OFF \
  -DMNN_USE_SSE=OFF \
  -DMNN_BUILD_TEST=OFF \
  -DANDROID_NATIVE_API_LEVEL=android-21 \
  -DMNN_BUILD_FOR_ANDROID_COMMAND=true \
  -DNATIVE_LIBRARY_OUTPUT=. \
  -DNATIVE_INCLUDE_OUTPUT=. \
  "${BUILD_ARGS[@]}"

verify_kleidiai_deps "_deps"

JOBS="$(sysctl -n hw.ncpu 2>/dev/null || echo 4)"
"${CMAKE_BIN}" --build . --config Release -j "${JOBS}"

# 复制生成的 .so 文件到目标目录
mkdir -p "$MNN_LIBS_DIR"
echo "Copying MNN libraries to $MNN_LIBS_DIR..."
find . -name "*.so" -type f -exec cp {} "$MNN_LIBS_DIR/" \;

# 验证是否成功
if [ -z "$(ls -A "$MNN_LIBS_DIR"/*.so 2>/dev/null)" ]; then
  echo "Error: No .so files found after build. Build may have failed."
  exit 1
fi

echo "MNN build completed successfully!"
echo "Libraries are available at: $MNN_LIBS_DIR"
ls -lh "$MNN_LIBS_DIR"/*.so

# APK 打包走 app/src/main/jniLibs/；须与 third_party 同步，否则 CMake copy 未触发时 Release 仍带旧 libMNN.so
JNILIBS_DIR="$ROOT/app/src/main/jniLibs/arm64-v8a"
if [ -f "$MNN_LIBS_DIR/libMNN.so" ]; then
  mkdir -p "$JNILIBS_DIR"
  cp -f "$MNN_LIBS_DIR/libMNN.so" "$JNILIBS_DIR/libMNN.so"
  echo "Synced libMNN.so -> $JNILIBS_DIR/libMNN.so"
fi
