---
type: Implementation Pitfall
title: Compose 1.12 的 `localToWindow`、`positionInWindow`、`localToRoot`、`positionInRoot`
description: Compose 1.12 的 `localToWindow`、`positionInWindow`、`localToRoot`、`positionInRoot`、`localToScreen`、`positionOnScreen` 读到根偏
tags: [req-to-deliver, memory, pitfalls]
timestamp: 2026-11-22T00:00:00Z
mem_id: mem-294
confidence: high
scene: compose-112-window-coord-cache
sources: v15006-miniplayer-dark-page-motion; v14908-debug-only-podcast-edge-blur; supersedes:mem-282
supersedes: mem-282
---

Compose 1.12 的 `localToWindow`、`positionInWindow`、`localToRoot`、`positionInRoot`、`localToScreen`、`positionOnScreen` 读到根偏移缓存，漏掉布局阶段的负向摆放（横屏列表伸进侧栏的 `place(-侧栏宽)`），结果偏一个侧栏宽。树外光晕和 HDR 采样槽同样禁止用这些接口。必须走坐标链（`localToWindowByCoordinateChain` 等）；整块矩形只走一次 `unclippedBoundsInWindowByCoordinateChain`，禁止逐角各走一遍，也禁止加固定像素补偿。守卫 `WindowPositionByCoordinateChainGuardTest`，例外只减不增

# Related

- 汇总：[Project Memory](/memory/index.md)
