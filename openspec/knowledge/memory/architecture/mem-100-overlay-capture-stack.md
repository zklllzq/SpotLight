---
type: Architecture Anchor
title: 嵌套 Dialog/Panel 须 `OverlayCaptureStack` 压栈采外层 overlay backdrop 注入内层 `LocalPageCo
description: 嵌套 Dialog/Panel 须 `OverlayCaptureStack` 压栈采外层 overlay backdrop 注入内层 `LocalPageContentBackdrop`；深度>2 降级 TintOnly；禁 fallba
tags: [req-to-deliver, memory, architecture]
timestamp: 2026-07-12T00:00:00Z
mem_id: mem-100
confidence: high
scene: overlay-capture-stack
sources: v14707-glass-pipeline-arch
---

嵌套 Dialog/Panel 须 `OverlayCaptureStack` 压栈采外层 overlay backdrop 注入内层 `LocalPageContentBackdrop`；深度>2 降级 TintOnly；禁 fallback 链到 page 背后 backdrop

# Related

- 汇总：[Project Memory](/memory/index.md)
