---
type: Implementation Pitfall
title: Gradle `doLast` 禁止碰 `project` / `projectDir`；路径在配置期用 layout API 收好
description: Gradle `doLast` 禁止碰 `project` / `projectDir`；路径在配置期用 layout API 收好
tags: [req-to-deliver, memory, pitfalls]
timestamp: 2026-09-17T00:00:00Z
mem_id: mem-264
confidence: high
scene: gradle-doLast-no-task-project
sources: v14903-architecture-overhaul
---

Gradle `doLast` 禁止碰 `project` / `projectDir`；路径在配置期用 layout API 收好

# Related

- 汇总：[Project Memory](/memory/index.md)
