---
type: Implementation Pitfall
title: ColorOS 上 Activity 已 stop 时进程仍可能 STARTED；须 `MainActivity.onStop` 立刻武装保活，浮层在则 ON_
description: ColorOS 上 Activity 已 stop 时进程仍可能 STARTED；须 `MainActivity.onStop` 立刻武装保活，浮层在则 ON_START 不当作用户回应用
tags: [req-to-deliver, memory, pitfalls]
timestamp: 2026-09-01T00:00:00Z
mem_id: mem-221
confidence: high
scene: prevec-keepalive-activity-onstop
sources: v14806-ai-search-semantic-priority
---

ColorOS 上 Activity 已 stop 时进程仍可能 STARTED；须 `MainActivity.onStop` 立刻武装保活，浮层在则 ON_START 不当作用户回应用

# Related

- 汇总：[Project Memory](/memory/index.md)
