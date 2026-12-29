---
type: Implementation Pitfall
title: 迷你播放器停止倒计时禁止先 `player.stop()`，否则再点 `resume()` 不会重新 prepare。圆环走完才消失并真正停止。停止图标禁止改红
description: 迷你播放器停止倒计时禁止先 `player.stop()`，否则再点 `resume()` 不会重新 prepare。圆环走完才消失并真正停止。停止图标禁止改红
tags: [req-to-deliver, memory, pitfalls]
timestamp: 2026-11-22T00:00:00Z
mem_id: mem-299
confidence: high
scene: miniplayer-stop-countdown
sources: v15006-miniplayer-dark-page-motion
---

迷你播放器停止倒计时禁止先 `player.stop()`，否则再点 `resume()` 不会重新 prepare。圆环走完才消失并真正停止。停止图标禁止改红

# Related

- 汇总：[Project Memory](/memory/index.md)
