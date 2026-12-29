---
type: Architecture Anchor
title: N 个列表项各自订阅整份 `queueState` 做 N 次 map 会引发重组风暴；须改 per-task flow（coordinator 维护 `Con
description: N 个列表项各自订阅整份 `queueState` 做 N 次 map 会引发重组风暴；须改 per-task flow（coordinator 维护 `ConcurrentHashMap<String, MutableStateFlow<
tags: [req-to-deliver, memory, architecture]
timestamp: 2026-07-01T00:00:00Z
mem_id: mem-035
confidence: high
scene: per-task-state-flow
sources: ai-insight-batch-filter-fix
---

N 个列表项各自订阅整份 `queueState` 做 N 次 map 会引发重组风暴；须改 per-task flow（coordinator 维护 `ConcurrentHashMap<String, MutableStateFlow<InferenceTaskState?>>`，`updateQueueState` 后 diff 旧新只更新变化的 task flow，未变化的 task flow 不发射）

# Related

- 汇总：[Project Memory](/memory/index.md)
