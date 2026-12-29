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
