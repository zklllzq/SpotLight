---
type: Delivery Constraint
title: taskId 重复致 LazyColumn key crash 须状态层 `enqueueForegroundTask` 守卫 + UI 层 `toForegr
description: taskId 重复致 LazyColumn key crash 须状态层 `enqueueForegroundTask` 守卫 + UI 层 `toForegroundStructure` 去重双层防御；单层无法覆盖历史预览与运行态竞态
tags: [req-to-deliver, memory, constraints]
timestamp: 2026-07-01T00:00:00Z
mem_id: mem-033
confidence: high
scene: lazycolumn-key-dedup
sources: inference-queue-bug-b-crash-prevec-npu-refactor
---

taskId 重复致 LazyColumn key crash 须状态层 `enqueueForegroundTask` 守卫 + UI 层 `toForegroundStructure` 去重双层防御；单层无法覆盖历史预览与运行态竞态

# Related

- 汇总：[Project Memory](/memory/index.md)
