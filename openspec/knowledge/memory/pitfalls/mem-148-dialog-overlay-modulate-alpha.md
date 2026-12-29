---
type: Implementation Pitfall
title: UnifiedDialog Overlay 卡片进场 `graphicsLayer { alpha }` 须 `CompositingStrategy.Modu
description: UnifiedDialog Overlay 卡片进场 `graphicsLayer { alpha }` 须 `CompositingStrategy.ModulateAlpha`；默认 Offscreen 会首开底板采空。Haze 已移除
tags: [req-to-deliver, memory, pitfalls]
timestamp: 2026-08-29T00:00:00Z
mem_id: mem-148
confidence: high
scene: dialog-overlay-modulate-alpha
sources: v14718-agp-compose-coil-bump; memory-okf-dedup
---

UnifiedDialog Overlay 卡片进场 `graphicsLayer { alpha }` 须 `CompositingStrategy.ModulateAlpha`；默认 Offscreen 会首开底板采空。Haze 已移除，禁止借此加回 Haze

# Related

- 汇总：[Project Memory](/memory/index.md)
