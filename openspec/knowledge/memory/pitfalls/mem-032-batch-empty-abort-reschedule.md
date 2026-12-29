---
type: Implementation Pitfall
title: worker 空退/无成果 requeue 后须立即 `backgroundWorkStateNotifier` 触发 `resumeSchedule`；禁止依
description: worker 空退/无成果 requeue 后须立即 `backgroundWorkStateNotifier` 触发 `resumeSchedule`；禁止依赖外部触发（如 `main-llm-load-end`）恢复，否则出现数十秒空窗
tags: [req-to-deliver, memory, pitfalls]
timestamp: 2026-07-01T00:00:00Z
mem_id: mem-032
confidence: high
scene: batch-empty-abort-reschedule
sources: inference-queue-bug-b-crash-prevec-npu-refactor
---

worker 空退/无成果 requeue 后须立即 `backgroundWorkStateNotifier` 触发 `resumeSchedule`；禁止依赖外部触发（如 `main-llm-load-end`）恢复，否则出现数十秒空窗

# Related

- 汇总：[Project Memory](/memory/index.md)
