---
type: Implementation Retrospective
title: Implementation — v14720-island-livephoto-article-media
description: Phase artifact (implementation-retrospective.md) for change v14720-island-livephoto-article-media.
tags: [req-to-deliver, implementation, phase-5, v14720-island-livephoto-article-media]
timestamp: 2026-08-25T19:53:18Z
change: v14720-island-livephoto-article-media
---
# Implementation Retrospective

## Bug 修复链

- **横屏左栏光晕抖动**：`triggerReleaseRipple` defer 路径 `releaseAnimProgress=-1` 维持按压扩张 → 松手改 `releaseAnimProgress=0` + `deferClockUntilFirstGlow`；`showPress` 不再因 `awaitingFirstGlowPresentation` 重开。

## 组件回归风险

- 正文 HDR 角标：`decodedHasGainmap` 在 `ArticleImageBlockContent`；HEIC 解码在 `LivePhotoStillHost`（`HdrStillBitmapDecoder`），单测须分文件锁。
- 预览 dataModel：`ImageCachePersistPolicy.shouldResolveRepositoryForArticlePreviewDisplay` 恒 false → 预览恒走 URL。

## 反复修改与试错

- 滑条轨道 `catalogLiquidSliderInactiveRail`（`drawBackdrop` 自采样）→ HWUI 无限递归闪退，已回退仅 thumb 白面 + gutter。

## 最终行为

- v14720：岛 / Live / 表 hero / HDR 标 / Catalog 控件 + 横屏 HDR 采样跟手 + 左栏光晕消散时序修复；版本 `1.4.7.20` / `14720`。
