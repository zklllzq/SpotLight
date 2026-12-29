---
type: Implementation Pitfall
title: 生产路径禁止依赖 `@VisibleForTests` 入口；页态用 ephemeral，勿把测试可见 API 留在 Release
description: 生产路径禁止依赖 `@VisibleForTests` 入口；页态用 ephemeral，勿把测试可见 API 留在 Release
tags: [req-to-deliver, memory, pitfalls]
timestamp: 2026-09-17T00:00:00Z
mem_id: mem-263
confidence: high
scene: visible-for-tests-not-in-prod
sources: v14903-architecture-overhaul
---

生产路径禁止依赖 `@VisibleForTests` 入口；页态用 ephemeral，勿把测试可见 API 留在 Release

# Related

- 汇总：[Project Memory](/memory/index.md)
