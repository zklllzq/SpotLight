---
type: Implementation Pitfall
title: Animatable 禁改裸 Dispatchers.Main（无 MonotonicFrameClock 会闪退）；光晕消散须 withFrameNanos 
description: Animatable 禁改裸 Dispatchers.Main（无 MonotonicFrameClock 会闪退）；光晕消散须 withFrameNanos 且单帧最多吃 16ms
tags: [req-to-deliver, memory, pitfalls]
timestamp: 2026-08-18T00:00:00Z
mem_id: mem-139
confidence: high
scene: glow-release-frame-cap
sources: v14716-npu-mainlite-cleanup-glow-feed-cache
---

Animatable 禁改裸 Dispatchers.Main（无 MonotonicFrameClock 会闪退）；光晕消散须 withFrameNanos 且单帧最多吃 16ms

# Related

- 汇总：[Project Memory](/memory/index.md)
