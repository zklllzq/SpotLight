---
type: Implementation Pitfall
title: 预向量化看门狗 cancel 批 Job 须 `cancelActiveBatch()` 清 encode/load 标志并 `ensureRunning` 恢
description: 预向量化看门狗 cancel 批 Job 须 `cancelActiveBatch()` 清 encode/load 标志并 `ensureRunning` 恢复主循环；禁止仅 cancel 协程 Job 留 encodeActive 僵尸
tags: [req-to-deliver, memory, pitfalls]
timestamp: 2026-07-07T00:00:00Z
mem_id: mem-062
confidence: high
scene: prevec-watchdog-encode-lock
sources: v14705-postrelease-session-fixes
---

预向量化看门狗 cancel 批 Job 须 `cancelActiveBatch()` 清 encode/load 标志并 `ensureRunning` 恢复主循环；禁止仅 cancel 协程 Job 留 encodeActive 僵尸锁

# Related

- 汇总：[Project Memory](/memory/index.md)
