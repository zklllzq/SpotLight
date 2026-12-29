---
type: Implementation Pitfall
title: ProcessLifecycleOwner 700ms 去抖之外，保活浮层摘除等仍引起 27ms 级 ON_STOP/ON_START 闪烁；ON_STOP 副
description: ProcessLifecycleOwner 700ms 去抖之外，保活浮层摘除等仍引起 27ms 级 ON_STOP/ON_START 闪烁；ON_STOP 副作用（取消前台任务、启动后台运行）须再延迟 ~1s 提交，回前台撤销
tags: [req-to-deliver, memory, pitfalls]
timestamp: 2026-09-06T00:00:00Z
mem_id: mem-239
confidence: high
scene: lifecycle-stable-state-debounce
sources: v14810-system-fixes
---

ProcessLifecycleOwner 700ms 去抖之外，保活浮层摘除等仍引起 27ms 级 ON_STOP/ON_START 闪烁；ON_STOP 副作用（取消前台任务、启动后台运行）须再延迟 ~1s 提交，回前台撤销

# Related

- 汇总：[Project Memory](/memory/index.md)
