---
type: Delivery Constraint
title: AI 速览 merge：skip 桶仅 prune existingPending；`listPendingInsightGenerationItems` 候选
description: AI 速览 merge：skip 桶仅 prune existingPending；`listPendingInsightGenerationItems` 候选不得被 skip 过滤。preserve 禁止 skip/processed 幽
tags: [req-to-deliver, memory, constraints]
timestamp: 2026-06-30T00:00:00Z
mem_id: mem-020
confidence: high
scene: ai-insight-batch-merge
sources: ai-insight-batch-handoff-scheduler; memory-okf-dedup; supersedes:mem-024
supersedes: mem-024
---

AI 速览 merge：skip 桶仅 prune existingPending；`listPendingInsightGenerationItems` 候选不得被 skip 过滤。preserve 禁止 skip/processed 幽灵；queueEmpty 禁止 retain；dismiss 仅当 newPending 为空

# Related

- 汇总：[Project Memory](/memory/index.md)
