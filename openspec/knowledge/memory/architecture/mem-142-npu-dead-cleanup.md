---
type: Architecture Anchor
title: 旧 QNN/NeuroPilot 拆除后不得再走加载/health/probe；禁止写 `qnn_*.log`；CMake 不得随包拷 QNN/NeuroPil
description: 旧 QNN/NeuroPilot 拆除后不得再走加载/health/probe；禁止写 `qnn_*.log`；CMake 不得随包拷 QNN/NeuroPilot；安静窗保留通用 20s/45s（勿以 NPU 命名）。Hexagon 是现
tags: [req-to-deliver, memory, architecture]
timestamp: 2026-08-22T00:00:00Z
mem_id: mem-142
confidence: high
scene: npu-dead-cleanup
sources: v14717-cpu-residency-npu-dead-cleanup; v14804-debug-disk-log-npu-dead-cleanup
---

旧 QNN/NeuroPilot 拆除后不得再走加载/health/probe；禁止写 `qnn_*.log`；CMake 不得随包拷 QNN/NeuroPilot；安静窗保留通用 20s/45s（勿以 NPU 命名）。Hexagon 是现行 DSP 档，不在这条拆除范围

# Related

- 汇总：[Project Memory](/memory/index.md)
