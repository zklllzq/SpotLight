---
type: Implementation Pitfall
title: `STALENESS_CAPABILITY_DISABLED` stub 不得 `shouldReuse`；re-enable 须 purge + `markR
description: `STALENESS_CAPABILITY_DISABLED` stub 不得 `shouldReuse`；re-enable 须 purge + `markRescheduleBatchPending`
tags: [req-to-deliver, memory, pitfalls]
timestamp: 2026-06-30T00:00:00Z
mem_id: mem-027
confidence: high
scene: capability-insight-stub
sources: foreground-capability-lifecycle
---

`STALENESS_CAPABILITY_DISABLED` stub 不得 `shouldReuse`；re-enable 须 purge + `markRescheduleBatchPending`

# Related

- 汇总：[Project Memory](/memory/index.md)
