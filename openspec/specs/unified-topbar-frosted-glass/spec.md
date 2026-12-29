# unified-topbar-frosted-glass

## Purpose

API 31+ frosted/liquid-glass chrome for `UnifiedTopBar` via `LiquidGlassBackgroundLayer` (Haze 2.0 Solution B). minSdk 31; API ≤ 30 solid fallback removed. Solution C (true liquid glass) deferred per C3 decision — see `liquid-glass-rendering`. **1.4.7.02**: L-shaped frosted composite removed; backplate scroll-linked hide/show removed.

## Requirements

### Requirement: UnifiedTopBar frosted glass on API 31 and above

On Android API 31+ (minimum supported API), `UnifiedTopBar` MUST render its background via `LiquidGlassBackgroundLayer`, which delegates to Haze 2.0 frosted glass (Solution B: `blurRadius=20dp` / `noiseFactor=0.15` / single-layer tint, aligned with 1.4.6.22). The previous API ≤ 30 solid fallback branch MUST be removed. **1.4.7.02**: frosted backplate MUST remain visible at all scroll positions (`LocalFrostedBackplateAlpha` deprecated, constant 1f). L-shaped frosted composite MUST NOT be used; independent top bar and navigation rail frosted layers with unchanged page `hazeSource` sampling.

#### Scenario: Backplate always visible at list top

- **WHEN** the first visible list item is fully below the top bar cover region
- **THEN** frosted backplate MUST remain visible at full alpha
- **AND** chip edge fade mask MUST behave per upper-layer mask rules

#### Scenario: Refactored to LiquidGlassBackgroundLayer

- **WHEN** `UnifiedTopBar` renders on API 31+
- **THEN** it MUST delegate to `LiquidGlassBackgroundLayer` / `FrostedBarBackgroundLayer`
- **AND** MUST NOT duplicate inline `hazeEffect` styling

#### Scenario: Landscape uses independent rail frosted strip

- **WHEN** the app is in landscape with navigation rail visible
- **THEN** top bar and navigation rail MUST render as independent frosted layers
- **AND** MUST NOT composite an L-shaped frosted chrome path

#### Scenario: Article chrome uses same top bar

- **WHEN** article screen displays floating top chrome wrapping `UnifiedTopBar`
- **THEN** the same frosted glass rendering rules MUST apply consistently via `LiquidGlassBackgroundLayer`

### Requirement: 顶栏滚动驱动底板显隐

`UnifiedTopBar` frosted 背板 SHALL 由内容滚动驱动显隐：内容上划超 16dp 后底板柔和淡入，下划回顶部底板柔和淡出。底板 alpha SHALL 经 `animateFloatAsState`（400ms `FastOutSlowInEasing`）0→1 过渡。`LocalFrostedBackplateAlpha` SHALL 重新激活为动画值（不再 deprecated 恒 1f）。滚动判定 SHALL NOT 使用滞回防抖（STOP_3 用户选择 no-hysteresis）。

#### Scenario: 内容上划 16dp 后底板淡入

- **WHEN** 用户在页面内容上划超过 16dp
- **THEN** 顶栏底板 400ms 柔和淡入至完全显示

#### Scenario: 内容下划回顶部底板淡出

- **WHEN** 用户下划回内容顶部（低于 16dp）
- **THEN** 顶栏底板 400ms 柔和淡出至透明

### Requirement: 横屏双栏各自滚动驱动各自底板

横屏双栏（左列表+右文章）下顶栏底板显隐 SHALL 各自栏独立处理：左列表滚动超 16dp 触发左列表区域顶栏底板显隐，右文章滚动超 16dp 触发右文章区域顶栏底板显隐，非整条顶栏联动。

#### Scenario: 横屏左列表滚动触发左栏底板

- **WHEN** 用户横屏下滚动左列表超过 16dp，右文章未滚动
- **THEN** 仅左列表区域顶栏底板淡入，右文章区域顶栏底板不变

### Requirement: 顶栏全盘收归 UnifiedTopBar

应用内所有页面顶栏 SHALL 走 `UnifiedTopBar` 或其封装（`HomeSearchFilterChrome`/`ArticleChrome`/`SettingsSubpageScaffold` 等），禁止单独分支维护的自写顶栏。系统 SHALL 清理无引用死代码 `FrostedLShapeChrome` 与 `UnifiedNavigationRail`。

#### Scenario: 无分支顶栏组件

- **WHEN** 审计应用内所有顶栏用法
- **THEN** 所有顶栏均经 `UnifiedTopBar` 体系，无 `TopAppBar`/`CenterAlignedTopAppBar` 或自写 Row 顶栏

### Requirement: TopBar dual source roles in GlassSampleSession

The system SHALL register two `GlassSampleRole` entries for the top bar: `TopBarList` (the list-area source, consumed by the top bar bar) and `MenuSample` (the outer source covering list + bar overlay + secondary row, consumed by menu overlay). `TopBarSecondaryRowHazeCapture` SHALL be part of the MenuSample role registration so that menu overlay samples include the filter chip row.

#### Scenario: Menu overlay samples filter row

- **WHEN** a UnifiedMenu opens over a top bar with a secondary filter row
- **THEN** the MenuSample role handle SHALL include the secondary row content
- **AND** the menu backdrop blur SHALL show the filter row, not only the list body

#### Scenario: Top bar bar samples list not menu sample

- **WHEN** the UnifiedTopBar bar resolves blur via the session
- **THEN** it SHALL receive the TopBarList role handle, not the MenuSample handle
- **AND** self-sampling (bar sampling the source it registers) SHALL be blocked

### Requirement: Top bar frosted dirty gate input

The top bar frosted consumer SHALL accept `GlassSampleDirtyGate` input (scroll state, press state, overlay state, rotation state, first-frame state) and follow the shell dirty gate policy from `liquid-glass-rendering`. The top bar blur/lens/transform parameters SHALL NOT change.

#### Scenario: Top bar follows shell gate

- **WHEN** shell dirty gate is live
- **THEN** top bar frosted consumer samples live (existing behavior)

#### Scenario: Top bar reuses previous frame when idle

- **WHEN** shell dirty gate is frozen (idle, no overlay, no rotation)
- **THEN** top bar frosted consumer reuses the previous frame's blur sample; visible frosted quality is unchanged

#### Scenario: Top bar forced live during overlay

- **WHEN** a Dialog / Panel / Menu overlay is open or animating
- **THEN** top bar frosted consumer is forced live (no stale frame while glass-on-glass overlay is visible)

### Requirement: Landscape parent top plate reaches the screen's left edge

在横屏父子级里，父栏顶部底板 MUST 延伸到屏幕左边缘。顶板里的标题、按钮和其它内容的位置 MUST 保持不变。延伸段 MUST 保持顶板原有强度，只在竖向底岛和迷你播放器的形状上镂空；镂空边缘 MUST 只有 1 像素抗锯齿，MUST NOT 留渐隐过渡带。岛和播放器按压时的拉伸、缩放和位移 MUST 同步体现在镂空形状上。镂空 MUST 做在现有顶板这一层上，经统一的着色器缓存取用，MUST NOT 新增采样层或高动态渲染层。右栏子页的顶板 MUST NOT 越过父子级分割线。

#### Scenario: Parent plate extends left

- **WHEN** 横屏父栏顶板可见
- **THEN** 底板 MUST 铺到屏幕左边缘
- **AND** 顶板内容 MUST 仍停在原来的位置

#### Scenario: Plate is hollow exactly at the island and the bead

- **WHEN** 竖向底岛或迷你播放器可见
- **THEN** 顶板 MUST 在二者形状内为空、形状外为实
- **AND** 边缘 MUST 只有 1 像素抗锯齿，MUST NOT 有渐隐带
- **AND** MUST 仍使用原来的顶板采样，不得新开采样层或高动态层

#### Scenario: Hollow follows the press deformation

- **WHEN** 用户按住竖向底岛或迷你播放器，使其拉伸、缩放或位移
- **THEN** 顶板镂空 MUST 跟着变成同样的形状和位置

#### Scenario: Child top plate stays in its pane

- **WHEN** 右栏子页有自己的顶板
- **THEN** 该顶板 MUST NOT 画过父子级分割线

### Requirement: Under-rail parent content follows the tab switch

横屏父栏伸进左栏带的内容（顶栏筛选行、列表、顶板）在切换 TAB 的换栏动画期间 MUST 跟着父栏一起位移和淡入淡出，MUST NOT 在动画期间被父栏边界裁掉、到位后才出现。实现 MUST 让承载换栏透明度的图层本身向 start 伸出左栏宽度，MUST NOT 为此修改边距、行高或去掉筛选行的伸出。

#### Scenario: Filter row stays visible while switching tabs

- **WHEN** 横屏父栏顶栏的筛选行有一段在左栏带内，用户切换 TAB
- **THEN** 这一段 MUST 在整个换栏动画中跟着父栏移动和淡入淡出
- **AND** MUST NOT 在动画期间消失

### Requirement: 书房主列表挂统一顶栏与使用时长副标题

书房主列表 MUST 使用与其它主栏目同类的统一顶栏。标题 MUST 为「书房」。副标题 MUST 写明「累计使用」并显示时长，MUST NOT 使用「你的光谱」。列表顶距 MUST 跟随顶栏实测高度。

#### Scenario: 打开书房看到顶栏和时长

- **WHEN** 用户打开书房主列表
- **THEN** 页面 MUST 显示统一顶栏，标题为「书房」
- **AND** 副标题 MUST 写明「累计使用」并显示时长
