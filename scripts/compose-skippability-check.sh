#!/usr/bin/env bash
# Compose 可跳过性预算（docs/architecture/constraints.md ADR-05）。
# 编译器报告在增量编译时只写本轮重编文件，且单测源集编译会覆盖同名报告：
# 必须清掉旧报告、全量编译 release，并立即把报告拷成快照后再比对基线。
# 用法：scripts/compose-skippability-check.sh [-PupdateComposeSkippabilityBaseline]
set -euo pipefail
cd "$(dirname "$0")/.."
rm -rf app/build/compose_reports app/build/compose_skippability
./gradlew :app:compileReleaseKotlin --rerun -Pkotlin.incremental=false
report=$(ls app/build/compose_reports/*-composables.csv)
mkdir -p app/build/compose_skippability
cp "$report" app/build/compose_skippability/release-composables.csv
./gradlew :app:composeSkippabilityCheck "$@"
