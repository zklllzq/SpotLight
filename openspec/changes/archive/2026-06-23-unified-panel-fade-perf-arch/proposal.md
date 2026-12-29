## Why

LightSpot v1.4.6.15：统一底部面板（`UnifiedPanel` / `GlobalPanelHost`）在长内容可滚动时，内容区上下边缘应有与播客全屏字幕 **相同画法** 的 16dp 渐隐（上层 overlay，非 DstIn）；**内容未溢出、不可滚动时不显示渐隐**。另需梳理架构与性能优先级，本版本以 **文档 + 可验证边界** 交付，避免无限重构。

## What Changes

- **仅统一面板体系**：为 `GlobalPanel` 四类 `*PanelContent` 的可滚动区域补齐上下渐隐（含 `HiddenTagsPanelContent`）。
- **显隐规则**：与现有 `VerticalScrollWithFadeEdge` 一致 — **仅当** 可向上/向下滚动时绘制顶/底 16dp 遮罩；未溢出时不显示。
- **视觉**：对齐播客 `PodcastFullScreen` 字幕区渐变条（`Brush.verticalGradient` + `pointerInteropFilter { false }`）；背景色用面板 `LocalCardPanelBackground` / `containerColor`，非播客 `surface`。
- 新增或扩展 **LazyColumn** 渐隐包装；统一列表区最大高度（消除 `520.dp` 与 `0.75` 屏高错位）。
- `TagSelectionPanelContent`：保持「溢出才渐隐」逻辑；与其他面板 **行为对齐**（非改为常驻淡边）。
- **架构梳理**：在 `design.md` 输出现状分层、性能/动效热点、后续 change 候选；**NOT** 全面拆分 `AppContainer` / `MainActivity`。
- **NOT in scope**：
  - 播客全屏、顶栏、文章页、设置页等非 `UnifiedPanel`/`GlobalPanelHost`/`*PanelContent` 组件；
  - 修改横滑 chip 冻结边距、`InteractiveChipPressPopup` 架构；
  - `androidTest` / Espresso；
  - 未经用户授权的 `versionCode` / `versionName` bump。

## Capabilities

### New Capabilities

- `unified-panel-scroll-fade`: 统一面板可滚动区渐隐（显隐规则、Lazy/Scroll 双形态、范围边界）。
- `app-architecture-snapshot`: 架构现状与性能/动效优先级文档（本 change 交付物，非全面重构）。

### Modified Capabilities

（无 — `openspec/specs/` 尚无存量 spec）

## Impact

- `UnifiedPanel.kt`、`*PanelContent`、`HorizontalScrollFade.kt`（或面板专用 overlay）
- `unified-components.mdc` 组件表
- `manual-qa.md`（四类 GlobalPanel）
- 测试：渐隐显隐条件单元测试
