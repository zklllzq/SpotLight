---
type: Implementation Pitfall
title: 液态形变 reach 用 `min(短边×1.75, 屏幕向×0.34)` 单段 tanh 饱和；禁止内外两段曲线拼接导致跟手割裂
description: 液态形变 reach 用 `min(短边×1.75, 屏幕向×0.34)` 单段 tanh 饱和；禁止内外两段曲线拼接导致跟手割裂
tags: [req-to-deliver, memory, pitfalls]
timestamp: 2026-07-09T00:00:00Z
mem_id: mem-074
confidence: high
scene: interactive-chrome-deform-reach
sources: unified-interactive-chrome-physics
---

液态形变 reach 用 `min(短边×1.75, 屏幕向×0.34)` 单段 tanh 饱和；禁止内外两段曲线拼接导致跟手割裂

# Related

- 汇总：[Project Memory](/memory/index.md)
