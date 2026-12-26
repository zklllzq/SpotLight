#!/usr/bin/env bash
# 安装 release：APK 与同一次构建产出的 .dm（Baseline Profile）一起装，装完即 speed-profile，不等系统后台编译。
# 用法:
#   ./scripts/install-release.sh            # 安装 app/build/outputs/apk/release 下现有产物
#   ./scripts/install-release.sh --build    # 先 :app:assembleRelease 再安装
#   ANDROID_SERIAL=<serial> ./scripts/install-release.sh
#
# 只从同一个输出目录取 APK 与 output-metadata.json 指向的 .dm；.dm 被系统忽略（与 APK 不匹配）时以非 0 退出。
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
OUT="$ROOT/app/build/outputs/apk/release"
PKG="com.xmankevin.lightspot"

if [[ "${1:-}" == "--build" ]]; then
  (cd "$ROOT" && ./gradlew :app:assembleRelease --console=plain)
fi

META="$OUT/output-metadata.json"
APK="$OUT/app-release.apk"
[[ -f "$APK" && -f "$META" ]] || { echo "缺少 $APK 或 $META，先构建 release（--build）" >&2; exit 1; }

SDK="$(adb shell getprop ro.build.version.sdk | tr -d '\r')"
DM_REL="$(python3 - "$META" "$SDK" <<'EOF'
import json, sys
meta, sdk = json.load(open(sys.argv[1])), int(sys.argv[2])
for entry in meta.get("baselineProfiles", []):
    if entry["minApi"] <= sdk <= entry["maxApi"]:
        print(entry["baselineProfiles"][0])
        break
EOF
)"
[[ -n "$DM_REL" ]] || { echo "output-metadata.json 没有覆盖 SDK $SDK 的 .dm：release 包未带 Baseline Profile" >&2; exit 1; }
DM="$OUT/$DM_REL"
[[ -f "$DM" ]] || { echo "缺少 $DM" >&2; exit 1; }
[[ "$(basename "$DM" .dm)" == "$(basename "$APK" .apk)" ]] || { echo ".dm 与 APK 主名不一致，系统不会关联：$DM" >&2; exit 1; }

echo "APK: $APK"
echo "DM : $DM (SDK $SDK)"
adb install-multiple -r "$APK" "$DM"

adb shell dumpsys package "$PKG" | grep -E "versionName|lastUpdateTime" | head -2
STATUS="$(grep -m1 "status=" < <(adb shell dumpsys package dexopt | grep -A3 "\[$PKG\]") | tr -d '\r')"
echo "$STATUS"
if [[ "$STATUS" != *"reason=install-dm"* ]]; then
  echo "FAIL: 未按 .dm 编译（.dm 被忽略，可能与 APK 不是同一次构建）" >&2
  exit 1
fi
