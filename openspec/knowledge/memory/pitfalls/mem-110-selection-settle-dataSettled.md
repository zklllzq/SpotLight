---
type: Implementation Pitfall
title: `shouldResetSelection` 的 `dataSettled` 须真实数据就绪（如 `tagToTopic.isNotEmpty()`）；禁止用恒
description: `shouldResetSelection` 的 `dataSettled` 须真实数据就绪（如 `tagToTopic.isNotEmpty()`）；禁止用恒含「全部」的 `topics.isNotEmpty()` 当 settled
tags: [req-to-deliver, memory, pitfalls]
timestamp: 2026-07-14T00:00:00Z
mem_id: mem-110
confidence: high
scene: selection-settle-dataSettled
sources: v14708-rotation-page-state-preserve
---

`shouldResetSelection` 的 `dataSettled` 须真实数据就绪（如 `tagToTopic.isNotEmpty()`）；禁止用恒含「全部」的 `topics.isNotEmpty()` 当 settled

# Related

- 汇总：[Project Memory](/memory/index.md)
