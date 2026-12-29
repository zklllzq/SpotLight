---
type: Implementation Pitfall
title: CPU mmap 大权重：generate 前仅可 fadvise；禁止 mincore/整文件触页（会挤掉 MNN 工作集：decode 从 ~14 掉到 ~
description: CPU mmap 大权重：generate 前仅可 fadvise；禁止 mincore/整文件触页（会挤掉 MNN 工作集：decode 从 ~14 掉到 ~4 tok/s，二次 generate 干净页被回收致掉档）
tags: [req-to-deliver, memory, pitfalls]
timestamp: 2026-08-17T00:00:00Z
mem_id: mem-132
confidence: high
scene: cpu-mmap-no-touch-pages
sources: v14715-batch1-unified-ai-feed; memory-okf-dedup; supersedes:mem-133
supersedes: mem-133
---

CPU mmap 大权重：generate 前仅可 fadvise；禁止 mincore/整文件触页（会挤掉 MNN 工作集：decode 从 ~14 掉到 ~4 tok/s，二次 generate 干净页被回收致掉档）

# Related

- 汇总：[Project Memory](/memory/index.md)
