# unified-panel-scroll-fade

## Purpose

Unified panel scrollable content uses overflow-only 16dp overlay edge fades aligned with podcast-style upper-layer masks, scoped to GlobalPanel / UnifiedPanel contents.

## Requirements

### Requirement: Panel scroll fade appears only when content overflows

When unified panel scrollable content does not overflow its allocated maximum height, the system MUST NOT display top or bottom fade overlays.

#### Scenario: Content fits without scrolling

- **WHEN** a GlobalPanel content body height is less than or equal to its maximum allocated scroll height
- **THEN** neither top nor bottom fade overlays MUST be visible

#### Scenario: Content overflows downward

- **WHEN** the user can scroll down because content extends below the visible area
- **THEN** a bottom fade overlay MUST appear using a 16dp upper-layer gradient mask

#### Scenario: Content overflows upward

- **WHEN** the user has scrolled down and content exists above the visible area
- **THEN** a top fade overlay MUST appear using a 16dp upper-layer gradient mask

### Requirement: Fade uses overlay not content clipping

Fade overlays MUST be drawn above scrollable content without DstIn clipping of chip press scaling.

#### Scenario: Scroll gestures in fade band

- **WHEN** the user drags within the top or bottom fade band
- **THEN** the underlying scroll container MUST still receive scroll gestures

### Requirement: LazyColumn panel contents use unified fade wrapper

Info selection and AI insight scope panels MUST use the shared Lazy-column fade wrapper instead of a bare LazyColumn without edge fade.

#### Scenario: Long info selection list

- **WHEN** the info selection panel list requires scrolling
- **THEN** edge fade MUST follow the same overflow-only visibility rules as the tag selection panel

### Requirement: Hidden tags panel included

When hidden tags exceed available panel height, the tag region MUST scroll with the same overflow-only edge fade behavior.

#### Scenario: Many hidden tags

- **WHEN** hidden tags overflow the allocated body height below the header
- **THEN** vertical scrolling MUST be enabled with overflow-only top and bottom fade overlays

### Requirement: Scope limited to unified panel system

This capability MUST apply only to UnifiedPanel and GlobalPanelHost panel contents. Other screens and components MUST NOT be modified for scroll fade in this change.

#### Scenario: Non-panel UI unchanged

- **WHEN** the user views podcast fullscreen subtitles or other non-panel scroll areas
- **THEN** those areas MUST retain their existing behavior without changes from this capability

### Requirement: Panel header remains outside fade region

Panel title bars and primary actions MUST remain outside the fade-wrapped scroll region.

#### Scenario: Panel with header and scroll body

- **WHEN** any GlobalPanel content with a header is shown
- **THEN** the header MUST remain fully opaque above the fade-wrapped scroll body

### Requirement: Panel scrim and blur follow sheet drag fraction

When the user drags the UnifiedPanel sheet handle or performs a follow-hand collapse, the backdrop scrim opacity and background blur MUST track the sheet visible fraction continuously.

#### Scenario: Follow-hand expand

- **WHEN** the user drags the panel from hidden toward expanded
- **THEN** scrim darkness and background blur MUST increase proportionally with sheet fraction
- **AND** MUST NOT jump to full brightness before the sheet reaches expanded

#### Scenario: Follow-hand collapse

- **WHEN** the user drags the panel from expanded toward hidden
- **THEN** scrim and blur MUST decrease proportionally until hidden

### Requirement: Panel body scroll does not collapse sheet

Vertical scrolling inside panel body content MUST NOT drive BottomSheet collapse when content overflows.

#### Scenario: Long panel list scroll

- **WHEN** the user scrolls panel body content that exceeds allocated height
- **THEN** only the inner scroll container MUST scroll
- **AND** the sheet MUST NOT collapse from body drag gestures

### Requirement: Handle upward release re-expands partial collapse

When the user partially collapses the panel via the handle and then drags upward before fully hidden, releasing MUST restore expanded state.

#### Scenario: Partial collapse then upward flick

- **WHEN** the user drags the handle down but not to hidden, then drags upward and releases
- **THEN** the panel MUST animate back to expanded
- **AND** MUST NOT continue collapsing to hidden

### Requirement: 统一面板分支收敛

应用内所有用作「面板」的浮层 SHALL 走 `UnifiedPanel` 体系（`GlobalPanelHost` → `UnifiedPanelWithDialogHost` → `UnifiedPanel`），禁止单独分支维护的面板组件。规范允许的全屏媒体 `Dialog` 例外须文档化并加注释引用规范。

#### Scenario: 无分支面板组件

- **WHEN** 审计应用内所有面板/BottomSheet/Popup 用法
- **THEN** 所有面板均经 `UnifiedPanel` 体系，无单独分支维护的自定义面板

### Requirement: 统一面板背后遮罩 dim 与页内 blur

`UnifiedPanel` 背后遮罩 SHALL 使用 window `dimAmount` 暗色遮罩（与 `unifiedPanelScrimAlpha` 同源）。页内 Activity 内容根 SHALL 使用 dim 方案 backdrop blur（`UnifiedOverlayBackdrop` + `RenderEffect` on `homeSnapshotLayer`，禁止 `FLAG_BLUR_BEHIND`），blur 强度 MUST 与 scrim alpha 同步并在 draw 阶段跟手更新。

#### Scenario: 面板拉起背后 dim 与 blur 同步

- **WHEN** 用户拉起或拖动统一面板
- **THEN** window 暗色遮罩与页内 backdrop blur MUST 按同一 scrim 曲线连续变化
- **AND** blur MUST NOT 在 sheet 跟手过程中保持满强度或零强度跳变

#### Scenario: 禁止窗口级 blur behind

- **WHEN** 实现或修改统一面板背后视觉效果
- **THEN** MUST NOT 使用 `FLAG_BLUR_BEHIND` / `blurBehindRadius`
- **AND** 页内 blur 与 window dim 叠加为唯一方案

### Requirement: 统一面板背板毛玻璃生效

`UnifiedPanel` 背板 SHALL 生效毛玻璃模糊效果（Haze 作用在背板）。系统 SHALL 解决 Haze 在独立 VRI（ModalBottomSheet 独立窗口）内的卡死问题。背板毛玻璃的 blur 半径与 tint SHALL 统一引用 `FrostedChrome` token。禁止引入自研 AGSL（mem-040）。

#### Scenario: 面板背板毛玻璃可见且不卡死

- **WHEN** 用户拉起统一面板
- **THEN** 面板背板呈现毛玻璃模糊效果（背后内容经背板模糊），且面板交互不卡顿

### Requirement: 统一面板背板色透明度模糊统一 token

`FrostedChrome.kt` SHALL 提供统一 token `UnifiedPanelDialogBackdropScrimAlpha`（亮暗色）与 `UnifiedPanelDialogBackdropBlurRadius`，替代分散的 `UnifiedOverlaySurfaceScrimAlphaLight/Dark`、`unifiedOverlayContainerColor`、窗口 64 等多源。`UnifiedPanel` 与 `UnifiedDialog` 背板 SHALL 统一引用该组 token。

#### Scenario: 面板与弹窗背板视觉一致

- **WHEN** 用户先后拉起统一面板与统一弹窗
- **THEN** 二者背板颜色、透明度、模糊度一致

### Requirement: 统一面板内容高度未撑满不拉到 max

`UnifiedPanel` 内容未撑满高度上限时 SHALL 紧贴内容高度，不得拉到 `maxHeightFraction`（0.75）上限。系统 SHALL 设 `UnifiedPanelMinContentHeight`（建议 200dp）防止短内容面板过矮。

#### Scenario: 短内容面板紧贴内容高度

- **WHEN** 面板内容仅 1 项（如 1 个隐藏标签）
- **THEN** 面板高度紧贴内容 + 把手 + 标题，不拉到 75% 屏幕高，且不低于 `UnifiedPanelMinContentHeight`

### Requirement: Panel drag and tag press overlay coexistence

When a UnifiedPanel is being dragged and a UnifiedTag inside the panel is pressed simultaneously, the panel drag SHALL set `uiPerformanceProtected=true` to reduce recomposition, while the tag press SHALL retain full chrome deform/glow/blur (no tint-only degradation). The tag z-band (95) SHALL remain above the panel (10). The tag SHALL resolve blur via the OverlayExport role (panel backdrop above), not the page backdrop.

#### Scenario: Tag pressed during panel drag

- **WHEN** a UnifiedTag inside a UnifiedPanel is pressed while the panel is being dragged
- **THEN** the tag SHALL render full deform + glow + glass from the panel overlay backdrop
- **AND** the panel drag scrim/blur SHALL follow the drag fraction (mem-081)
- **AND** the tag SHALL NOT degrade to tint-only

### Requirement: Panel snapshotFlow observation scope narrowed

UnifiedPanel's `snapshotFlow` tracking `sheetState.requireOffset()` SHALL observe only the sheet offset fraction, not the full panel content state. The observation SHALL be scoped to the drag-fraction derivation to minimize recomposition during drag.

#### Scenario: Drag does not recompose full panel content

- **WHEN** the panel is dragged
- **THEN** only the scrim/blur fraction consumers SHALL recompose
- **AND** the panel content body SHALL NOT recompose per-frame

### Requirement: 非全高面板一次拉到内容最终高度

统一面板在拉起完成前，面板内容里会改变高度的过渡 MUST 直接到达最终高度。内容不满面板上限时，面板 MUST 停在内容高度，MUST NOT 在拉起末尾再补拉一截。内容超过上限时，面板 MUST 停在上限高度。

#### Scenario: 内容不满一屏时一次拉到位

- **WHEN** 用户打开一个内容高度低于面板上限的统一面板
- **AND** 面板里的卡片标题或标签会在打开时出现
- **THEN** 面板 MUST 按这些内容出现后的高度一次拉起
- **AND** 拉起结束后 MUST NOT 再因为同一批内容变高而补拉

#### Scenario: 内容超过上限时停在上限

- **WHEN** 用户打开一个内容高度超过面板上限的统一面板
- **THEN** 面板 MUST 拉到上限高度
- **AND** 多出来的内容 MUST 在面板内滚动
