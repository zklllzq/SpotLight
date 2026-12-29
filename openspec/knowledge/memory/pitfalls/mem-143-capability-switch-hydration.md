---
type: Implementation Pitfall
title: AI 能力开关默认 choice=CLOUD_ONLY 会在 DataStore 就绪前闪开→关；勿用「先默认关」或「先不画开关」；须预读或整页就绪后再首帧渲染
description: AI 能力开关默认 choice=CLOUD_ONLY 会在 DataStore 就绪前闪开→关；勿用「先默认关」或「先不画开关」；须预读或整页就绪后再首帧渲染
tags: [req-to-deliver, memory, pitfalls]
timestamp: 2026-08-22T00:00:00Z
mem_id: mem-143
confidence: high
scene: capability-switch-hydration
sources: v14717-cpu-residency-npu-dead-cleanup
---

AI 能力开关默认 choice=CLOUD_ONLY 会在 DataStore 就绪前闪开→关；勿用「先默认关」或「先不画开关」；须预读或整页就绪后再首帧渲染

# Related

- 汇总：[Project Memory](/memory/index.md)
