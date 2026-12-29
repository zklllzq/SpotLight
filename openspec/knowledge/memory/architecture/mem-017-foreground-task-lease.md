---
type: Architecture Anchor
title: 前台 AI 须经 `ForegroundTaskExecutor` 租约后再 HTTP/JNI；禁止业务层抢先 `taskStarted`、`reportToI
description: 前台 AI 须经 `ForegroundTaskExecutor` 租约后再 HTTP/JNI；禁止业务层抢先 `taskStarted`、`reportToInferenceTaskList=false` 裸云端请求，禁止单场景补丁或按 
tags: [req-to-deliver, memory, architecture]
timestamp: 2026-06-28T00:00:00Z
mem_id: mem-017
confidence: high
scene: foreground-task-lease
sources: foreground-task-executor-lease; session; memory-okf-dedup; supersedes:mem-018; supersedes:mem-019
supersedes: [mem-018, mem-019]
---

前台 AI 须经 `ForegroundTaskExecutor` 租约后再 HTTP/JNI；禁止业务层抢先 `taskStarted`、`reportToInferenceTaskList=false` 裸云端请求，禁止单场景补丁或按 taskType 特判。并行复现须查 `lease_granted`/`lease_released` 时序，不能只看 UI phase

# Related

- 汇总：[Project Memory](/memory/index.md)
