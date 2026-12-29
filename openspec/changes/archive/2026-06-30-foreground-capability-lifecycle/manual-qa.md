## Manual QA — foreground-capability-lifecycle

- [x] 速览运行中设为「不运行」：`onCapabilityDisabled` → `stopForCapabilityDisabled` → `completeTerminal CancelledWithProgress processed=2`
- [x] 禁用路径无 `evictTasksForDisabledCapability`
- [x] 改回启用：`resumeAfterCapabilityReEnabled` → `newPending=25` → `startBatchWorker claimed=true`
- [x] 禁用后 schedule：`schedule skipped: ARTICLE_QUICK_READ disabled`

证据：`scripts/release-capability-toggle-retest.sh` · PMA120 · 2026-06-30 02:55 · commit `25ca8dc8`
