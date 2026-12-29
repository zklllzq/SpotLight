---
type: Implementation Pitfall
title: 调度/触发锁不得覆盖整轮长运行（分钟级），否则阻塞期间全部触发；触发层只做节流判定即入运行层队列（合并、串行、结束后最新快照补轮）
description: 调度/触发锁不得覆盖整轮长运行（分钟级），否则阻塞期间全部触发；触发层只做节流判定即入运行层队列（合并、串行、结束后最新快照补轮）
tags: [req-to-deliver, memory, pitfalls]
timestamp: 2026-09-06T00:00:00Z
mem_id: mem-240
confidence: high
scene: scheduler-lock-no-long-run
sources: v14810-system-fixes
---

调度/触发锁不得覆盖整轮长运行（分钟级），否则阻塞期间全部触发；触发层只做节流判定即入运行层队列（合并、串行、结束后最新快照补轮）

# Related

- 汇总：[Project Memory](/memory/index.md)
