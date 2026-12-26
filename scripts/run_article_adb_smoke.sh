#!/usr/bin/env bash
# LightSpot：非仪器化文章导航冒烟（assembleDebug + adb install + UiAutomator tap + BACK）
# 不使用 androidTest / 不安装仪器化 APK。
# 用法：./scripts/run_article_adb_smoke.sh [--dry-run] [--serial XXX]
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"
APK_REL="app/build/outputs/apk/debug/app-debug.apk"

SERIAL="${ADB_SERIAL:-}"
DRY=""
PY_ARGS=()
while [[ $# -gt 0 ]]; do
  case "$1" in
    --serial|-s)
      SERIAL="${2:?}"
      shift 2
      ;;
    --dry-run)
      DRY="--dry-run"
      shift
      ;;
    *)
      PY_ARGS+=("$1")
      shift
      ;;
  esac
done

ADB_SH=(adb)
if [[ -n "$SERIAL" ]]; then
  ADB_SH=(adb -s "$SERIAL")
fi

echo "==> :app:assembleDebug"
./gradlew :app:assembleDebug --no-daemon -q

if [[ ! -f "$APK_REL" ]]; then
  echo "MISSING $APK_REL after assemble" >&2
  exit 3
fi

if ! grep -q $'\tdevice$' < <("${ADB_SH[@]}" devices 2>/dev/null); then
  echo "adb: 无已连接设备，已编译 APK 于 $APK_REL，请连 USB/无线调试后重试。" >&2
  exit 4
fi

echo "==> adb install -r (debug 主包)"
"${ADB_SH[@]}" install -r "$APK_REL"

echo "==> 文章导航冒烟"
CMD=(python3 "$ROOT/scripts/adb_article_nav_smoke.py")
[[ -n "${SERIAL:-}" ]] && CMD+=(-s "$SERIAL")
[[ -n "$DRY" ]] && CMD+=("$DRY")
if ((${#PY_ARGS[@]} > 0)); then
  CMD+=("${PY_ARGS[@]}")
fi
"${CMD[@]}"
