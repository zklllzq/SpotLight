---
type: Architecture Anchor
title: `SkipNested` 只禁嵌套 LayerBackdrop，仍须 `withHdrGlassSampleBackdrops`；HDR 角标须在 `Media
description: `SkipNested` 只禁嵌套 LayerBackdrop，仍须 `withHdrGlassSampleBackdrops`；HDR 角标须在 `MediaCapabilityBadgeRow` 内清 SkipNested（禁止 por
tags: [req-to-deliver, memory, architecture]
timestamp: 2026-08-29T00:00:00Z
mem_id: mem-193
confidence: high
scene: skipnested-merges-hdr-slots
sources: v14803-unified-glass-sampling-rss-hdr; memory-okf-dedup; supersedes:mem-197
supersedes: mem-197
---

`SkipNested` 只禁嵌套 LayerBackdrop，仍须 `withHdrGlassSampleBackdrops`；HDR 角标须在 `MediaCapabilityBadgeRow` 内清 SkipNested（禁止 portal）。曾掐静图槽致角标采空、实况因宿主另清仍正常——禁只改验证页或抄实况外包

# Related

- 汇总：[Project Memory](/memory/index.md)
