---
type: Verification Rule
title: 调试会话门禁若只听安装事件，会漏记同日重装，把旧 session 当成新的。安装时间以 `dumpsys package lastUpdateTime` 为准
description: 调试会话门禁若只听安装事件，会漏记同日重装，把旧 session 当成新的。安装时间以 `dumpsys package lastUpdateTime` 为准
tags: [req-to-deliver, memory, verification]
timestamp: 2026-11-22T00:00:00Z
mem_id: mem-302
confidence: high
scene: debug-session-install-time
sources: v15006-miniplayer-dark-page-motion
---

调试会话门禁若只听安装事件，会漏记同日重装，把旧 session 当成新的。安装时间以 `dumpsys package lastUpdateTime` 为准

# Related

- 汇总：[Project Memory](/memory/index.md)
