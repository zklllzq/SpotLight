---
type: Implementation Pitfall
title: 正文 `ImageBlock` 须经 `ArticleImageBlockContent` 统一入口；静态/GIF 共用 `ArticleImageLoadPh
description: 正文 `ImageBlock` 须经 `ArticleImageBlockContent` 统一入口；静态/GIF 共用 `ArticleImageLoadPhase`，`ImageBlockView` 禁止分叉实现
tags: [req-to-deliver, memory, pitfalls]
timestamp: 2026-06-30T00:00:00Z
mem_id: mem-031
confidence: high
scene: article-body-image-pipeline
sources: article-content-video-fix
---

正文 `ImageBlock` 须经 `ArticleImageBlockContent` 统一入口；静态/GIF 共用 `ArticleImageLoadPhase`，`ImageBlockView` 禁止分叉实现

# Related

- 汇总：[Project Memory](/memory/index.md)
