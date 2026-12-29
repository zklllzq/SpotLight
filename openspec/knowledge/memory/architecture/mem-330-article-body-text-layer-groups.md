---
type: Architecture Anchor
title: 正文整项只有一层时，补块、图片定尺寸、位图到达都让整篇文字重画。连续文字块按约一屏字数（≤1200 字、≤16 块）合组各占一层；图片、HDR、实况、视频、嵌入
description: 正文整项只有一层时，补块、图片定尺寸、位图到达都让整篇文字重画。连续文字块按约一屏字数（≤1200 字、≤16 块）合组各占一层；图片、HDR、实况、视频、嵌入、公式、SVG、折叠块与含行内图的块不入组不套层；分组前缀稳定，补块不换组。实测
tags: [req-to-deliver, memory, architecture]
timestamp: 2026-12-15T00:00:00Z
mem_id: mem-330
confidence: high
scene: article-body-text-layer-groups
sources: v15101-article-body-perf
---

正文整项只有一层时，补块、图片定尺寸、位图到达都让整篇文字重画。连续文字块按约一屏字数（≤1200 字、≤16 块）合组各占一层；图片、HDR、实况、视频、嵌入、公式、SVG、折叠块与含行内图的块不入组不套层；分组前缀稳定，补块不换组。实测主线程画文字采样 242→15，渲染线程每帧基本不变

# Related

- 汇总：[Project Memory](/memory/index.md)
