---
type: Implementation Pitfall
title: Compose 快照态（collectAsState/remember）判空被编译器误报「Condition is always true」时用 `@Suppr
description: Compose 快照态（collectAsState/remember）判空被编译器误报「Condition is always true」时用 `@Suppress("SENSELESS_COMPARISON")`，不要为消警告加冗余条件
tags: [req-to-deliver, memory, pitfalls]
timestamp: 2026-09-05T00:00:00Z
mem_id: mem-232
confidence: medium
scene: compose-snapshot-senseless-comparison
sources: v14809-home-subscription-settings-vm
---

Compose 快照态（collectAsState/remember）判空被编译器误报「Condition is always true」时用 `@Suppress("SENSELESS_COMPARISON")`，不要为消警告加冗余条件

# Related

- 汇总：[Project Memory](/memory/index.md)
