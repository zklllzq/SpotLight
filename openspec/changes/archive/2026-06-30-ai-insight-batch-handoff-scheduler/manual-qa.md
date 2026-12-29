## Manual QA — ai-insight-batch-handoff-scheduler

- [x] 依赖链入队：画像 → 分流 → 速览排队（log 02:08:32 merged=27 defer triage）
- [x] 分流完成 handoff：TriageHandoff merged=27 startWorker=true
- [x] 速览进入运行：claimed=true → 生成中 0/27→1/27→2/27→3/27
- [x] 无 dismiss / retain / aborted empty pending
- [x] 用户手动停止：CancelledWithProgress processed=2（预期行为）
- [x] mem-016：中途停止有部分成功历史（本轮未复测，沿用 closeout change）

证据：adb logcat PID 1802 · 2026-06-30 02:08:39–53
