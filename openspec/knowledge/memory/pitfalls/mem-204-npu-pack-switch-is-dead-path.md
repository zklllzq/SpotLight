---
type: Implementation Pitfall
title: 旧 QNN NPU 不得留「关着的随包装开关」；须删 CMake pack / Gradle SDK 路径。不关 `setup-mnn-llm.sh` 的 `M
description: 旧 QNN NPU 不得留「关着的随包装开关」；须删 CMake pack / Gradle SDK 路径。不关 `setup-mnn-llm.sh` 的 `MNN_QNN`。Hexagon HTP 随包是现行路径，不按本条拆除
tags: [req-to-deliver, memory, pitfalls]
timestamp: 2026-08-30T00:00:00Z
mem_id: mem-204
confidence: high
scene: npu-pack-switch-is-dead-path
sources: v14804-debug-disk-log-npu-dead-cleanup
---

旧 QNN NPU 不得留「关着的随包装开关」；须删 CMake pack / Gradle SDK 路径。不关 `setup-mnn-llm.sh` 的 `MNN_QNN`。Hexagon HTP 随包是现行路径，不按本条拆除

# Related

- 汇总：[Project Memory](/memory/index.md)
