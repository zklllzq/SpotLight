---
type: Architecture Anchor
title: `UiPerformanceCoordinator.uiPerformanceProtected` 仅让 PreVec 错峰；保护窗 bounded（overl
description: `UiPerformanceCoordinator.uiPerformanceProtected` 仅让 PreVec 错峰；保护窗 bounded（overlay 可见 + fling + 280ms tail）；玻璃 blur/lens
tags: [req-to-deliver, memory, architecture]
timestamp: 2026-07-12T00:00:00Z
mem_id: mem-101
confidence: high
scene: ui-performance-protect-window
sources: v14707-glass-pipeline-arch
---

`UiPerformanceCoordinator.uiPerformanceProtected` 仅让 PreVec 错峰；保护窗 bounded（overlay 可见 + fling + 280ms tail）；玻璃 blur/lens/deform 参数不变；chrome 禁订阅端侧推理状态

# Related

- 汇总：[Project Memory](/memory/index.md)
