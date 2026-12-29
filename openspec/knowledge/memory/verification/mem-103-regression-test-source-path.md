---
type: Verification Rule
title: Gradle 单测 CWD 常为 `app/`；`locate("MainActivity.kt")` 等须含 `../app/src/...` 回退路径，否则
description: Gradle 单测 CWD 常为 `app/`；`locate("MainActivity.kt")` 等须含 `../app/src/...` 回退路径，否则源码锁假红
tags: [req-to-deliver, memory, verification]
timestamp: 2026-07-12T00:00:00Z
mem_id: mem-103
confidence: high
scene: regression-test-source-path
sources: v14707-glass-pipeline-arch
---

Gradle 单测 CWD 常为 `app/`；`locate("MainActivity.kt")` 等须含 `../app/src/...` 回退路径，否则源码锁假红

# Related

- 汇总：[Project Memory](/memory/index.md)
