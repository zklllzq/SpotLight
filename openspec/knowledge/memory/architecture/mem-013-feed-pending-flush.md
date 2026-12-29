---
type: Architecture Anchor
title: Feed 刷新 pending visible update 须在稳定窗/UI 保护解除时主动 flush（`schedulePendingFeedRefres
description: Feed 刷新 pending visible update 须在稳定窗/UI 保护解除时主动 flush（`schedulePendingFeedRefreshFlush`），不可仅依赖后续 flow 发射；**flush 写入 UI 后
tags: [req-to-deliver, memory, architecture]
timestamp: 2026-06-28T00:00:00Z
mem_id: mem-013
confidence: high
scene: feed-pending-flush
sources: stabilize-ai-task-routing-and-inference; v14705-postrelease-session-fixes
---

Feed 刷新 pending visible update 须在稳定窗/UI 保护解除时主动 flush（`schedulePendingFeedRefreshFlush`），不可仅依赖后续 flow 发射；**flush 写入 UI 后**须补 post-refresh heavy IO（含预向量化）与 inbox triage bump（`applyDeferredFeedRefreshToUi`）

# Related

- 汇总：[Project Memory](/memory/index.md)
