---
type: Implementation Pitfall
title: 本机 ImageReader 可能不支持 RGBA_FP16/RGBA_1010102；内联 HDR 须 `SurfaceView.setDesiredHdrH
description: 本机 ImageReader 可能不支持 RGBA_FP16/RGBA_1010102；内联 HDR 须 `SurfaceView.setDesiredHdrHeadroom` + GLES/AGSL 输出 peak>1，禁依赖 lockH
tags: [req-to-deliver, memory, pitfalls]
timestamp: 2026-07-18T00:00:00Z
mem_id: mem-114
confidence: high
scene: per-layer-hdr-gles
sources: v14709-local-hdr-display-arch
---

本机 ImageReader 可能不支持 RGBA_FP16/RGBA_1010102；内联 HDR 须 `SurfaceView.setDesiredHdrHeadroom` + GLES/AGSL 输出 peak>1，禁依赖 lockHardwareCanvas 的 8bit Paint

# Related

- 汇总：[Project Memory](/memory/index.md)
