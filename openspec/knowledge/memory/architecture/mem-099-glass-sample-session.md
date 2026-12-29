---
type: Architecture Anchor
title: L1 采样收敛为 `GlassSampleSession` + `GlassSampleRole`（Page/TopBarList/MenuSample/Car
description: L1 采样收敛为 `GlassSampleSession` + `GlassSampleRole`（Page/TopBarList/MenuSample/Card/OverlayExport/Gallery）；薄委托现有 Compositi
tags: [req-to-deliver, memory, architecture]
timestamp: 2026-07-12T00:00:00Z
mem_id: mem-099
confidence: high
scene: glass-sample-session
sources: v14707-glass-pipeline-arch
---

L1 采样收敛为 `GlassSampleSession` + `GlassSampleRole`（Page/TopBarList/MenuSample/Card/OverlayExport/Gallery）；薄委托现有 CompositionLocal，禁旁路 `LiquidGlassBlurBackendPolicy` 或合并 Page/Overlay 源；单测须锁 resolve 与 legacy 等价

# Related

- 汇总：[Project Memory](/memory/index.md)
