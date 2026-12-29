---
type: Implementation Pitfall
title: `suspend fun` 不自动切 IO 线程；`listPendingInsightGenerationItems` 在主线程跑 207 条正文过滤致 Da
description: `suspend fun` 不自动切 IO 线程；`listPendingInsightGenerationItems` 在主线程跑 207 条正文过滤致 Davey 1220ms / Skipped 72 frames，须在 suspen
tags: [req-to-deliver, memory, pitfalls]
timestamp: 2026-07-01T00:00:00Z
mem_id: mem-036
confidence: high
scene: suspend-fun-io-dispatch
sources: ai-insight-batch-filter-fix
---

`suspend fun` 不自动切 IO 线程；`listPendingInsightGenerationItems` 在主线程跑 207 条正文过滤致 Davey 1220ms / Skipped 72 frames，须在 suspend 入口 `withContext(Dispatchers.IO)` 把重过滤与 I/O 移出主线程

# Related

- 汇总：[Project Memory](/memory/index.md)
