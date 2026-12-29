---
type: Explore Notes
title: Explore — v14706-overlay-backdrop-follow-hand
description: Phase artifact (explore-notes.md) for change v14706-overlay-backdrop-follow-hand.
tags: [req-to-deliver, explore, phase-1, v14706-overlay-backdrop-follow-hand]
timestamp: 2026-07-07T17:45:02Z
change: v14706-overlay-backdrop-follow-hand
---
# Explore notes — v14706-overlay-backdrop-follow-hand

## 历史记忆核对

- mem-015（面板遮罩/模糊跟手）：**已核对**，本 change 直接落实。
- mem-042（禁止私自 HEAD 还原）：**已核对**，向前修复 blur 链路。
- mem-046（文章回顶动效）：**已核对**，同会话修复 motion suppress。

## 根因（logcat）

- `UnifiedPanel` snapshotFlow / displayFraction / window dim 每帧更新。
- blur 经 composition → `OverlayBackdropHost` → MainActivity Float 传参，draw 未重读 state。
- `homeSnapshotLayer.record + drawLayer` 离屏缓存加剧外层 RenderEffect 不刷新。

## 修复要点

- `updatePanelBackdropFromScrimAlpha` 与 dim 同源。
- `drawWithContent` 内 `panelBlurIntensityState.value` + `homeSnapshotLayer.applyUnifiedOverlayBackdropBlur`。
