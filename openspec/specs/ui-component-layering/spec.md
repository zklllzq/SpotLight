# ui-component-layering

## Purpose

Defines the three-layer UI component taxonomy (unified / business / screen-local) and migration rules after removing the legacy `ui/components` package.

## Requirements

### Requirement: Three-layer component taxonomy

The codebase SHALL organize UI components into exactly three layers: `ui/unified` (visual/interaction infrastructure), `ui/business` (cross-screen business UI), and screen-local components under `ui/screens`.

#### Scenario: Unified layer has no data imports

- **WHEN** a file resides under `ui/unified`
- **THEN** it MUST NOT import `com.xmankevin.lightspot.data.*` or subscribe to `AppContainer` data stores

#### Scenario: Business layer may use domain models

- **WHEN** a file resides under `ui/business`
- **THEN** it MAY import domain/data models and render business UI but MUST NOT implement GlobalPanel shell infrastructure

### Requirement: No components package re-export

After this overhaul, `ui/components` MAY contain only the unified panel shell and host. It MUST NOT keep business panel bodies or a compatibility re-export of the old components package.

#### Scenario: Import paths updated

- **WHEN** panel-owner migration is finished
- **THEN** business panel content MUST live under `ui/business`
- **AND** production sources under `ui/components` MUST be only the panel shell/host

### Requirement: Full components migration inventory

All 61 Kotlin source files previously under `ui/components` MUST be migrated and classified per the change design inventory table.

#### Scenario: Migration completeness check

- **WHEN** implementation is finished
- **THEN** zero production `.kt` files remain in `app/src/main/java/com/xmankevin/lightspot/ui/components/`

### Requirement: Cursor rules reflect taxonomy

The project MUST update `unified-components.mdc` and `code-standards.mdc` to document the three-layer taxonomy and remove the SummaryCard visual exception.

#### Scenario: Developer reads unified-components rule

- **WHEN** a developer reads `unified-components.mdc`
- **THEN** they MUST find unified vs business separation rules and MUST NOT find SummaryCard listed as a Material Card exception

### Requirement: My Habits page group cards unified

The "我的习惯" (MyAiProfileScreen) page groups — 阅读洞察 / 近期阅读 — MUST use `UnifiedSectionLabel` group labels + `UnifiedCard` content cards (not `UnifiedCardContainer` with card-internal custom Row titles). 关注主题、关注标签、排斥主题、不感兴趣样例 MUST NOT 再各自单独成组。阅读洞察组标签右侧 MUST 走统一组标签右侧能力，显示当前周期档位。Internal tags MUST continue using `UnifiedTag`. Recent reads list items MUST use `FeedCard` (Feed cache–backed, no duplicate FeedItem storage) with per-item navigation; subtitle shows read depth + diversion tags via `FeedCardMetaPreview`. 近期阅读 MUST 只外露最新三条；超过三条时其余 MUST 进入习惯页上的查看更多。并入本页的阅读洞察各组 MUST 同样使用 `UnifiedSectionLabel` + `UnifiedCard`。

#### Scenario: All groups use UnifiedSectionLabel + UnifiedCard

- **WHEN** the user opens the "我的习惯" page
- **THEN** each remaining group MUST render a `UnifiedSectionLabel` group label followed by a `UnifiedCard` content card
- **AND** MUST NOT use card-internal custom Row titles for group headers
- **AND** 阅读洞察各组 MUST 使用同一套组标题和卡片
- **AND** MUST NOT 再单独成组展示关注主题、关注标签、排斥主题、不感兴趣样例

#### Scenario: Recent reads FeedCard per-item click

- **WHEN** the user taps an individual recent-read `FeedCard` inside the 近期阅读 card
- **THEN** the per-item click handler MUST fire (navigating to the article)
- **AND** the parent `UnifiedCard` MUST NOT use whole-card navigation that intercepts item clicks

#### Scenario: Recent reads preview only the latest three

- **WHEN** 我的习惯页有超过三条近期阅读
- **THEN** 习惯页 MUST 只外露最新三条
- **AND** 其余 MUST 能从查看更多进入

### Requirement: Page chrome unified components glass layering

Unified interactive components listed in `liquid-glass-rendering` MUST live in `ui/unified/` without `data.*` imports. Glass backgrounds MUST be a separate `matchParentSize` layer under foreground content (border, press scale, Popup). MUST NOT alter `unified-components.mdc` frozen margins.

#### Scenario: UnifiedCapsuleButton glass layer

- **WHEN** `UnifiedCapsuleButton` renders in top bar filter row
- **THEN** glass background MUST be behind icon/text/border layers
- **AND** `contentPadding` and row height MUST remain at frozen defaults

### Requirement: 统一输入框底板色与阴影

`UnifiedTextField`/`UnifiedSearchField`/`UnifiedFormField` 容器色 SHALL 对齐 `UnifiedButton` scrim（`frostedChromeBarColor × unifiedButtonScrimAlpha` 0.62/0.45），与嵌入背板（弹窗/顶栏）有区分。系统 SHALL 移除输入框 1dp 阴影（`unifiedTextFieldElevation` = 0），参考统一底部组件阴影规范。

#### Scenario: 输入框在弹窗内与背板区分

- **WHEN** 用户在统一弹窗内查看 `UnifiedFormField`
- **THEN** 输入框底板色与弹窗背板有区分（对齐按钮 scrim），无 1dp 阴影

#### Scenario: 输入框在顶栏内对齐按钮

- **WHEN** 用户在顶栏查看 `CompactToolbarSearchField`
- **THEN** 输入框底板色与顶栏内 `UnifiedButton` 颜色透明度对齐

### Requirement: 统一按钮 disabled 置灰

`UnifiedButton` 系列（`UnifiedCircleButton`/`UnifiedCapsuleButton`/`UnifiedTextActionButton`）disabled 时 SHALL 将 icon 与文字 alpha 置为 0.45（对齐 `ReadDimAlpha`），明示不可点击。系统 SHALL 保持 disabled 态仅改 alpha，禁换 shadow 方案（mem-044）。

#### Scenario: UnifiedCapsuleButton disabled 置灰

- **WHEN** `UnifiedCapsuleButton` 处于 disabled 态
- **THEN** 按钮内 icon 与文字 alpha 0.45 置灰，shadow 方案不变

#### Scenario: UnifiedCircleButton disabled 置灰

- **WHEN** `UnifiedCircleButton` 处于 disabled 态
- **THEN** 按钮整体 alpha 0.45 置灰，icon 随父 alpha 淡化，shadow 方案不变

### Requirement: Interactive chrome z-band contract

The system SHALL define a normative z-band contract for interactive chrome in the Activity single-window VRI: content 0 → child-pane 4-5 → rail 7 → tab 8 → scaffold 9 → panel 10 → topbar-host (list 0 / bar 2) → menu 94 → press-elevate 95 → dialog 96 → orientation-freeze 100. `UnifiedInteractiveChromeElevatedZIndex=95` SHALL be higher than menu (94) and lower than dialog (96). Press elevation SHALL cover the full spring-back duration, not only the pressed frame.

#### Scenario: Pressed tag overlays adjacent menu

- **WHEN** a UnifiedTag is pressed while a UnifiedMenu is visible in the same area
- **THEN** the tag SHALL render at z=95, above the menu at z=94
- **AND** the tag SHALL remain elevated until spring-back completes (scale ≤ 1.001f and |translation| ≤ 0.5f)

#### Scenario: Dialog overlays pressed chrome

- **WHEN** a UnifiedDialog opens while a tag is in spring-back elevation
- **THEN** the dialog SHALL render at z=96, above the elevated chrome at z=95

### Requirement: L4 UnifiedInteractiveChromeHost adoption

The system SHALL consolidate `UnifiedTag` and `UnifiedButton` (Capsule/Circle) interactive chrome into `UnifiedInteractiveChromeHost` (or a shared builder extracted from it). The Host SHALL absorb ClipEscape (for Tag) and hit-visual separation (for Circle/Capsule). Production code MUST NOT use `InteractiveChipPressPopup` (legacy Popup). The `chipPressPopup` parameter on UnifiedTag SHALL be a no-op deprecated parameter.

#### Scenario: Tag uses Host not Popup

- **WHEN** an interactive UnifiedTag is composed
- **THEN** it SHALL route through UnifiedInteractiveChromeHost (or shared builder)
- **AND** MUST NOT mount InteractiveChipPressPopup

#### Scenario: CircleButton hit-visual separation preserved in Host

- **WHEN** a UnifiedCircleButton is composed via Host
- **THEN** the Host SHALL preserve the outer hit-box vs inner visual-box separation
- **AND** the glass/shape SHALL render on the visual box, gestures on the hit box

#### Scenario: ClipEscape absorbed into Host

- **WHEN** a UnifiedTag in a horizontal scroll row overflows on press
- **THEN** the Host SHALL route through UnifiedInteractiveChromeClipEscapeHost
- **AND** the placeholder layer SHALL hideVisual (alpha=0) while the escape layer renders full glass + deform

### Requirement: unified/field 包分层

`ui/unified/field/`（含窗口四角几何纯函数与坐标引用持有者）SHALL 属 unified 层，MUST NOT import `com.xmankevin.lightspot.data.*`。MUST NOT 在 Screen / business 层复制窗口几何变换。

#### Scenario: field 包不依赖 data 层

- **WHEN** 检查 `ui/unified/field/` 下全部源文件
- **THEN** MUST NOT 出现 `com.xmankevin.lightspot.data.*` import

### Requirement: Menu selection icons stay readable on glass

统一菜单单选/多选选中 icon 的样式与颜色 SHALL 在毛玻璃与液态玻璃背板上保持可读。实现 MUST 只改前景（icon 样式/tint/可选描边或容器）。MUST NOT 为提高对比而调整 Menu glass scrim、blur、Haze 或 Backdrop 参数。

#### Scenario: Selected icon uses strengthened foreground

- **WHEN** 菜单项被选中（单选或多选）
- **THEN** 选中 icon MUST 使用比本 change 前对比更强的前景样式或颜色
- **AND** `LiquidGlassSolutionCStyle.Menu` 与 Haze scrim 常量 MUST 保持不变

### Requirement: Setting row menu anchors to the value control

`UnifiedMenuSettingRow` 弹出的 `UnifiedMenu` MUST 锚定右侧当前值/箭头区域，MUST NOT 锚定整张卡片左缘。落点仍 MUST 走全站唯一 `resolveMenuCornerAlignment`，call site MUST NOT 传 `popupAlignment` 或用 `popupOffset` 硬凑水平位置。

#### Scenario: Menu opens at the trailing control

- **WHEN** 用户点击设置卡片右侧值区或箭头打开菜单
- **THEN** 菜单 MUST 相对该值区定位
- **AND** MUST NOT 贴在卡片左缘

#### Scenario: Single alignment pipeline

- **WHEN** 检查 SettingRow 的菜单调用
- **THEN** MUST NOT 出现 `popupAlignment` 实参
- **AND** 象限决策 MUST 仍调用唯一对齐函数

### Requirement: Selected tab and rail colors stay readable on glass

竖屏底栏与横屏 Rail 的已选中 icon 与文字颜色 SHALL 在玻璃背板上提高对比。未选中态 MUST 保持亮色模式黑 / 暗色模式白。MUST NOT 修改底栏 hazeSource 树或 BottomBar glass 参数。

#### Scenario: Phone tab and rail share selected color API

- **WHEN** 竖屏 TAB 或横屏 Rail 某项被选中
- **THEN** 其 icon 与文字 MUST 使用加强后的选中色
- **AND** 未选中项 MUST 仍为亮黑或暗白

#### Scenario: Bottom bar glass unchanged

- **WHEN** 检查底栏 chrome
- **THEN** `resolveBottomToolbarChromeHaze` 与 BottomBar 液态参数 MUST 不被本 change 改小或关掉

### Requirement: Media badges and fullscreen controls stay on Unified layering

HDR/Live badges MUST live in unified or business display layers without `data.*` in unified. Fullscreen Live play MUST be `UnifiedCircleButton`. Badges MUST NOT use `InteractiveChipPressPopup` or a parallel press-popup stack.

#### Scenario: Badge not a press popup

- **WHEN** HDR or Live badges are shown on an article image
- **THEN** they MUST NOT attach InteractiveChipPressPopup

### Requirement: Catalog liquid controls stay behind Unified APIs

Solution C Catalog `LiquidToggle` / `LiquidSlider` recipes MUST be implemented inside `UnifiedSwitch` / `UnifiedSlider`. Solution C Catalog `LiquidButton` **glass** MUST be implemented inside `UnifiedCapsuleButton` / `UnifiedCircleButton`, while press/drag motion MUST remain the existing unified chrome. Screens MUST NOT import catalog demo components. Circle buttons MUST keep a circle shape.

#### Scenario: Circle button is not converted to capsule

- **WHEN** liquid glass is enabled and a `UnifiedCircleButton` is shown
- **THEN** it MUST use Catalog `LiquidButton` glass with a circle shape, not a capsule, and MUST keep unified chrome press deform

### Requirement: Scrollable lists use unified list scroll entry

Screen and scaffold layers that host primary Lazy lists for home feed, podcast, settings main, or settings Lazy subpages MUST obtain FastScrolling / list scroll session via the unified list scroll capability entry under `ui/unified/`. Long-term duplicate `ProvideFastScrolling` forks at Screen layer as the only session owner are forbidden for those surfaces.

#### Scenario: Settings Lazy scaffold delegates upward

- **WHEN** `SettingsSubpageLazyScaffold` composes its LazyColumn
- **THEN** FastScrolling MUST come from the unified list scroll entry
- **AND** MUST NOT remain a permanent private fork that diverges session rules from home/podcast

### Requirement: Unified chrome profiles

UnifiedButton and UnifiedTag SHALL support UnifiedChromeProfile including PodcastTransport and DenseTag profiles that disable live frosted sampling while preserving interactive chrome and Solution C tokens. Press MUST NOT fall back to tint-only as an ANR cheat. Tag long-press menus SHALL sample the current full page source.

#### Scenario: Podcast card buttons

- **WHEN** UnifiedPodcastCard renders secondary circle buttons
- **THEN** buttons SHALL use PodcastTransport profile without live backdrop sampling

### Requirement: Settings card rows use UnifiedCardRow

Settings subpages and settings cards that place “left copy + right capsule/circle/current value” MUST use `UnifiedCardRow`. They MUST NOT use a private `Row` + `Arrangement.SpaceBetween` for that pattern. Switch rows MUST keep the existing `Row` + `SpaceBetween` + `UnifiedSwitch` and MUST NOT change `UnifiedSwitch` implementation to satisfy this rule. Multiple action buttons under a form or section title MUST use `FlowRow` + `spacedBy(8.dp)`.

#### Scenario: Cleanup-style action row

- **WHEN** a settings card shows one trailing action capsule
- **THEN** the row MUST be `UnifiedCardRow` with `UnifiedCardTextToTrailingSpacing` 8.dp

#### Scenario: Switch row stays outside CardRow trailing

- **WHEN** a settings card shows a UnifiedSwitch
- **THEN** the switch MUST remain on the original SpaceBetween row
- **AND** `UnifiedSwitch` internals MUST NOT be changed for this convention

### Requirement: Section labels may host two trailing actions without changing frozen padding

`UnifiedSectionLabelItem` MUST accept a second trailing action so heap labels can show 合并+关注 or 忽略+已读. The title MAY wrap. Callers MUST NOT invent a private `Row` + `SpaceBetween` for those two actions. Frozen chip/top-bar padding values MUST stay unchanged.

#### Scenario: Second trailing is a Unified parameter

- **WHEN** a heap section label needs two actions
- **THEN** both MUST be provided through `UnifiedSectionLabelItem`
- **AND** the screen MUST NOT add a private space-between row to host the extra button

### Requirement: 图标从统一表进入页面和业务

页面和业务里正在使用的图标 MUST 改经统一图标表绘制。每个位置 MUST 仍指向原来那张图。页面和业务 MUST NOT 直接引用 Material 图标，也 MUST NOT 在调用处写死图标尺寸字面量。尺寸档和颜色档以现状归纳。实心与线性混用、同义不同图 MUST 逐项点名并登记，MUST NOT 在登记前擅自换成另一张。「全部状态」菜单四项 MUST 仍然没有前置图标。

#### Scenario: 页面不再直接引用材料图标

- **WHEN** 检查页面和业务源码
- **THEN** 这些层 MUST NOT 再直接引用 Material 图标
- **AND** 每个原来的图标位置 MUST 仍画出原来那张图

#### Scenario: 全部状态不加图标

- **WHEN** 用户打开资讯的全部状态菜单
- **THEN** 四项 MUST NOT 出现前置图标

### Requirement: 统一数字栅格按个数和卡宽排布

书房摘要卡、习惯页首卡、阅读洞察里的数字和标签 MUST 走同一套统一数字栅格。该栅格 MUST 放在纯视觉层，MUST NOT 依赖业务数据。列数 MUST 按数据个数和卡片宽度自适应。MUST NOT 把三处都改成固定三格。数字和标签 MUST 垂直居中。首卡仍是主题、标签、不感兴趣、向量。摘要卡仍是本周读过、平均深度、盲点。洞察卡仍是读过、平均深度、盲点。本周计算 MUST 保持原口径。首卡和摘要卡的极光过渡和圆角 MUST NOT 因这次排布改动。该栅格 MUST NOT 自建玻璃采样源。

#### Scenario: 窄卡少列宽卡多列

- **WHEN** 同一组数字在窄卡和宽卡上展示
- **THEN** 列数 MUST 随卡片宽度变化
- **AND** 数字和标签 MUST 垂直居中

#### Scenario: 三处走同一套栅格

- **WHEN** 书房摘要卡、习惯页首卡、阅读洞察都展示数字
- **THEN** 三处 MUST 使用同一套统一数字栅格
- **AND** MUST NOT 各写一套排布

### Requirement: 统一组标签右侧可切换文字按钮或单选菜单

统一组标签右侧 MUST 能按业务显示文字按钮或当前档位。当前档位 MUST 能点开单选统一菜单。分流分组右侧和阅读洞察右侧 MUST 都走这个统一组件，MUST NOT 各做一套。菜单 MUST 走全站统一菜单，MUST NOT 按页面分叉落点。

#### Scenario: 洞察右侧打开单选菜单

- **WHEN** 用户点阅读洞察组标签右侧的当前档位
- **THEN** MUST 弹出单选统一菜单
- **AND** 选中一项后菜单 MUST 收起

#### Scenario: 分流右侧仍走同一组件

- **WHEN** 分流分组组标签右侧显示关注或已关注
- **THEN** 它 MUST 仍走统一组标签右侧
- **AND** MUST NOT 因为洞察改菜单就拆掉分流右侧
