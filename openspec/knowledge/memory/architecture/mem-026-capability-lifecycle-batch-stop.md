---
type: Architecture Anchor
title: 能力 disable batch 须 `ForegroundCapabilityLifecycle` + `cancelWithProgress`；禁止 `ev
description: 能力 disable batch 须 `ForegroundCapabilityLifecycle` + `cancelWithProgress`；禁止 `evictTasksForDisabledCapability` 裸 `taskCa
tags: [req-to-deliver, memory, architecture]
timestamp: 2026-06-30T00:00:00Z
mem_id: mem-026
confidence: high
scene: capability-lifecycle-batch-stop
sources: foreground-capability-lifecycle
---

能力 disable batch 须 `ForegroundCapabilityLifecycle` + `cancelWithProgress`；禁止 `evictTasksForDisabledCapability` 裸 `taskCancelled` 清 snapshot

# Related

- 汇总：[Project Memory](/memory/index.md)
