---
type: Implementation Pitfall
title: 调试档位只留 0 自动 / 1 OpenCL / 2 CPU（现经 `lsctl --forced`）；禁止多旧编号映射同一后端。旧 autotest 剧本已拆
description: 调试档位只留 0 自动 / 1 OpenCL / 2 CPU（现经 `lsctl --forced`）；禁止多旧编号映射同一后端。旧 autotest 剧本已拆除，不得加回
tags: [req-to-deliver, memory, pitfalls]
timestamp: 2026-09-10T00:00:00Z
mem_id: mem-205
confidence: high
scene: autotest-three-tiers
sources: v14804-debug-disk-log-npu-dead-cleanup; v14901-app-cli
---

调试档位只留 0 自动 / 1 OpenCL / 2 CPU（现经 `lsctl --forced`）；禁止多旧编号映射同一后端。旧 autotest 剧本已拆除，不得加回

# Related

- 汇总：[Project Memory](/memory/index.md)
