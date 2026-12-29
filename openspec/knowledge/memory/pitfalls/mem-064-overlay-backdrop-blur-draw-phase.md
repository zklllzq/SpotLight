---
type: Implementation Pitfall
title: 页内 overlay backdrop blur 须在 draw 阶段读强度并设 `GraphicsLayer.renderEffect`（如 homeSnap
description: 页内 overlay backdrop blur 须在 draw 阶段读强度并设 `GraphicsLayer.renderEffect`（如 homeSnapshotLayer）；composition 传 Float + 外层 grap
tags: [req-to-deliver, memory, pitfalls]
timestamp: 2026-07-08T00:00:00Z
mem_id: mem-064
confidence: high
scene: overlay-backdrop-blur-draw-phase
sources: v14706-overlay-backdrop-follow-hand
---

页内 overlay backdrop blur 须在 draw 阶段读强度并设 `GraphicsLayer.renderEffect`（如 homeSnapshotLayer）；composition 传 Float + 外层 graphicsLayer 与离屏 snapshot 会导致不跟手

# Related

- 汇总：[Project Memory](/memory/index.md)
