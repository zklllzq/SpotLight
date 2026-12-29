---
type: Delivery Constraint
title: worker 须在 launch 前同步置 batchJob 并原子 claim workQueue；禁止 launch 体内才赋值导致 merge 清空 pe
description: worker 须在 launch 前同步置 batchJob 并原子 claim workQueue；禁止 launch 体内才赋值导致 merge 清空 pending
tags: [req-to-deliver, memory, constraints]
timestamp: 2026-06-30T00:00:00Z
mem_id: mem-021
confidence: high
scene: ai-insight-worker-claim
sources: ai-insight-batch-handoff-scheduler
---

worker 须在 launch 前同步置 batchJob 并原子 claim workQueue；禁止 launch 体内才赋值导致 merge 清空 pending

# Related

- 汇总：[Project Memory](/memory/index.md)
