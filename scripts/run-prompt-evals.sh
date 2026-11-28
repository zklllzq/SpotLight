#!/usr/bin/env bash
set -e

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT_DIR"

MODE="${1:-smoke}"

case "$MODE" in
  smoke)
    ./gradlew :app:testDebugUnitTest \
      --tests com.xmankevin.lightspot.util.TranslationOutputGuardTest \
      --tests com.xmankevin.lightspot.util.ContentOutputGuardTest \
      --tests com.xmankevin.lightspot.eval.PromptEvalsTest
    ;;
  full)
    ./gradlew :app:testDebugUnitTest \
      --tests com.xmankevin.lightspot.util.TranslationOutputGuardTest \
      --tests com.xmankevin.lightspot.util.ContentOutputGuardTest \
      --tests com.xmankevin.lightspot.eval.PromptEvalsTest
    ;;
  *)
    echo "Usage: $0 [smoke|full]"
    exit 1
    ;;
esac
