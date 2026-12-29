---
type: Architecture Anchor
title: 争用单一来源 `NativeInferenceContentionPolicy`。前台任务让路只走 `PreVecWorkBlockers`。档位 CPU/GP
description: 争用单一来源 `NativeInferenceContentionPolicy`。前台任务让路只走 `PreVecWorkBlockers`。档位 CPU/GPU/Hexagon/NONE。同档且主模型已加载才等生成空闲。两边都是 Hexa
tags: [req-to-deliver, memory, architecture]
timestamp: 2026-08-22T00:00:00Z
mem_id: mem-034
confidence: high
scene: prevec-npu-contention-source
sources: inference-queue-bug-b-crash-prevec-npu-refactor; v14717-cpu-residency-npu-dead-cleanup
---

争用单一来源 `NativeInferenceContentionPolicy`。前台任务让路只走 `PreVecWorkBlockers`。档位 CPU/GPU/Hexagon/NONE。同档且主模型已加载才等生成空闲。两边都是 Hexagon 时，让路放开后先卸闲置主模型，向量化再上 DSP。`embeddingTouchesNpu` 不得作让路条件

# Related

- 汇总：[Project Memory](/memory/index.md)
