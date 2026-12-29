# Proposal — v14706-overlay-backdrop-follow-hand

## 背景

1.4.7.04 会话补丁后续：统一面板/弹窗背后需 dim + 页内 blur（dim 方案，非 `FLAG_BLUR_BEHIND`）。首版 blur 不跟手；用户真机验收 dim 正常、blur 不同步。

## 目标

- Panel 拉起/收起/拖把手：背后 blur 与 window `dimAmount` 同源 scrim alpha，连续跟手。
- 文章回顶动效与 motion suppress 对齐（会话内已验收）。
- Dialog 页内 backdrop 注册（blur 满强度；enter/exit 渐变暂不做了，用户确认不必）。

## 方案

- `UnifiedOverlayBackdrop` + `OverlayBackdropHost`：scrim alpha 驱动 blur 强度。
- `UnifiedPanelWithDialogHost`：`snapshotFlow` 回调同步 scrim。
- `MainActivity`：`homeSnapshotLayer` draw 阶段读强度并 `applyUnifiedOverlayBackdropBlur`（避免 composition 批处理 + 离屏缓存不刷新）。

## 非目标

- 版本号 bump（versionCode 不变）。
- Dialog blur enter/exit 渐变（用户评估后暂不实施）。
- `HomeBackdropDraw` 抽象（单点调用，暂不抽）。
