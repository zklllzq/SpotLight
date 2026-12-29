## MODIFIED Requirements

### Requirement: 统一面板背后遮罩纯暗色

`UnifiedPanel` 背后遮罩 SHALL 使用 window `dimAmount` 暗色遮罩（与 `unifiedPanelScrimAlpha` 同源）。页内内容根 SHALL 使用 dim 方案 backdrop blur（`UnifiedOverlayBackdrop` + `RenderEffect`，禁止 `FLAG_BLUR_BEHIND`），blur 强度 MUST 与 scrim alpha 同步并在 draw 阶段跟手更新。禁止恢复窗口级 `FLAG_BLUR_BEHIND` 或旧版 8dp Compose 内容根 blur 作为唯一手段。

#### Scenario: 面板拉起背后 dim 与 blur 同步

- **WHEN** 用户拉起或拖动统一面板
- **THEN** window 暗色遮罩与页内 backdrop blur MUST 按同一 scrim 曲线连续变化
- **AND** blur MUST NOT 在 sheet 跟手过程中保持满强度或零强度跳变
