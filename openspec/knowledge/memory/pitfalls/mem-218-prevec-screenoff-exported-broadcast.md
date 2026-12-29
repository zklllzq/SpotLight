---
type: Implementation Pitfall
title: 息屏/亮屏/解锁是系统广播，动态注册必须 `RECEIVER_EXPORTED`；`NOT_EXPORTED` 在 ColorOS 上丢事件
description: 息屏/亮屏/解锁是系统广播，动态注册必须 `RECEIVER_EXPORTED`；`NOT_EXPORTED` 在 ColorOS 上丢事件
tags: [req-to-deliver, memory, pitfalls]
timestamp: 2026-09-01T00:00:00Z
mem_id: mem-218
confidence: high
scene: prevec-screenoff-exported-broadcast
sources: v14806-ai-search-semantic-priority
---

息屏/亮屏/解锁是系统广播，动态注册必须 `RECEIVER_EXPORTED`；`NOT_EXPORTED` 在 ColorOS 上丢事件

# Related

- 汇总：[Project Memory](/memory/index.md)
