# Memory candidates — v14706-overlay-backdrop-follow-hand

- [实现陷阱] 页内 overlay backdrop blur 须在 draw 阶段读强度并设到 `GraphicsLayer.renderEffect`（或 `homeSnapshotLayer`）；composition 传 Float + 外层 graphicsLayer 与离屏 snapshot 缓存会导致不跟手 | scene: overlay-backdrop-blur-draw-phase | source: Phase5 logcat+真机 | confidence: high
- [实现陷阱] Panel blur 强度须与 window dimAmount 同源 `unifiedPanelScrimAlpha(sheetFraction)`，禁止单独 fraction 曲线 | scene: overlay-backdrop-scrim-sync | source: Phase5 | confidence: high
- [边界与禁区] 统一 Panel/Dialog 背后模糊禁止 `FLAG_BLUR_BEHIND`；页内 RenderEffect + window dimAmount 暗色遮罩 | scene: overlay-backdrop-no-window-blur | source: Phase5 | confidence: high
