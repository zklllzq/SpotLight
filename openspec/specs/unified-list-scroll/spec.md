# unified-list-scroll Specification

## Purpose

竖屏资讯 / 设置 / 播客等主列表共享统一列表滚动会话入口，对齐 FastScrolling、卡池门控与非 Lazy 设置子页桥，并清除无效 toolbar 写读。

## Requirements

### Requirement: Unified list scroll session entry

The app MUST expose a single Compose entry `ProvideUnifiedListScroll` under `ui/unified/` that establishes `LocalFastScrolling` / `LocalListScrollInProgress` / list scroll session for consumer lists. News, podcast, settings main LazyColumn, and settings Lazy subpage scaffolds MUST obtain FastScrolling through this entry (thin wrappers allowed). DEBUG builds MAY emit `UnifiedListScrollDiag` diagnostics for attach/session/scroll/jank without changing release behavior.

#### Scenario: Settings main list is not a bare LazyColumn session

- **WHEN** `SettingsScreen` main list is composed
- **THEN** it MUST be wrapped by the unified list scroll entry (or a thin wrapper that only calls that entry)
- **AND** MUST NOT rely on an unscoped bare `LazyColumn` without FastScrolling locals

#### Scenario: News and podcast keep thin wrappers

- **WHEN** home feed or podcast list scroll providers are composed
- **THEN** they MAY keep `ProvideNewsFeedListScroll` / `ProvidePodcastListScroll` names
- **AND** those wrappers MUST delegate session establishment to the unified entry
- **AND** news MAY still pass BackToTop Lite session parameters through the wrapper

### Requirement: No uiPerformanceProtected on list scroll edges

List scroll start/stop paths that go through the unified entry MUST NOT call `UiPerformanceCoordinator.setUiPerformanceProtected` (or equivalent) solely because the user is scrolling a list.

#### Scenario: Guard forbids scroll-tied protect window

- **WHEN** unit/source guards for unified list scroll run
- **THEN** they MUST fail if the unified entry (or its thin wrappers) reintroduce scroll-edge `setUiPerformanceProtected` for list scrolling

### Requirement: Card motion skip follows FastScrolling only

Unified cards inside lists under the unified entry MUST NOT flip whole-list `animateItem` / radius tween solely from `LocalListScrollInProgress` slow-scroll edges. Skip-motion MUST follow `LocalFastScrolling` plus programmatic / overlay-hold / pane-drag policies already established for cards.

#### Scenario: Slow scroll does not rebuild whole-table card motion

- **WHEN** the user scrolls slowly with FastScrolling false
- **THEN** list cards MUST NOT globally toggle card motion/radius animation from scroll-in-progress alone

### Requirement: Solution C card backdrop pool gating

When liquid glass Solution C is enabled and the list hosts `UnifiedCard` consumers that need pooled backdrop, the unified entry MUST provide (or nest) the card backdrop pool. When Solution B is active, the pool MUST short-circuit and MUST NOT be created for that list session.

#### Scenario: Scheme B does not build settings card pool

- **WHEN** liquid glass is off (Solution B) and Settings main list is shown
- **THEN** the unified entry MUST NOT require creating a Solution C card backdrop pool

#### Scenario: Scheme C settings main list pools cards

- **WHEN** liquid glass is on (Solution C) and Settings main list shows UnifiedCards
- **THEN** the unified entry MUST enable the card backdrop pool path for that list

### Requirement: Non-Lazy settings subpage scroll bridge

`SettingsSubpageScaffold` (Column + `verticalScroll`) MUST publish a lightweight list-scroll-in-progress bridge compatible with the unified session semantics so glass/card consumers do not see a permanent idle or stuck scrolling state. The bridge MUST NOT invent FastScrolling true without real user scroll. Minimum manual QA coverage MUST include: LLM settings, AI capability settings, Cloud LLM settings, DeepSeek settings.

#### Scenario: Non-Lazy subpage scroll marks in-progress only while scrolling

- **WHEN** the user drags a `SettingsSubpageScaffold` column
- **THEN** scroll-in-progress local MUST become true during the gesture/fling window
- **AND** MUST return to false after settle
- **AND** MUST NOT stay true while idle

#### Scenario: Bridge failure does not fake continuous scrolling

- **WHEN** the non-Lazy bridge cannot observe scroll reliably
- **THEN** it MUST degrade to idle (false) rather than stuck true
- **AND** MUST NOT force FastScrolling true

### Requirement: Dead toolbar scroll state must not drive composition

Tab shell nestedScroll handlers MUST NOT keep writing a `toolbarVisible`-style state that no longer drives the portrait bottom tab visibility. Bottom tab show/hide MUST continue to use the existing `portraitBottomTabScrollVisible` (or successor) path. Before removing writes, implementation MUST verify no remaining readers of the dead state beyond restore-on-tab-change helpers being deleted with it.

#### Scenario: Portrait bottom tab ignores removed toolbarVisible

- **WHEN** the user scrolls home/podcast/settings lists in portrait
- **THEN** bottom tab visibility MUST still follow the existing non-dead scroll policy
- **AND** MUST NOT regress to depending on the removed toolbarVisible write path

### Requirement: Session WIP absorbed with guards

`HomeSnapshotDrawMode.DirectDraw` for normal scrolling, podcast list card pool + constant snap `animateItem`, and off-screen home tab unload (`composeHomeTabLayer` / keep-alive) MUST ship in the same change as the unified entry, each covered by unit guards or existing regression tests named in tasks.

#### Scenario: DirectDraw remains for normal scroll

- **WHEN** home snapshot layer draws during normal list scrolling (not freeze/blit window)
- **THEN** draw mode MUST remain DirectDraw (`drawContent`) per existing helper contract

### Requirement: 资讯列表超过回顶阈值时按钮必须出现

资讯列表上划超过现有回到顶部阈值时，回到顶部按钮 MUST 出现。系统 MUST NOT 靠改阈值来修「到了阈值却不出现」。浮动回顶在锚点尚未就绪时 MUST NOT 就此放弃登记；锚点从没有变成有时 MUST 补登记一次。滚动过程中 MUST NOT 每帧重新登记。系统 MUST NOT 为此新增采样层、浮动 Host 或高动态层，也 MUST NOT 改变封面预热、列表重组收缩、速览快照、着色器缓存和来源 logo 缓存。切走栏目再回来不是出现按钮的条件。冷启动后用户立刻上滑，只要滚动已经超过现有阈值，按钮 MUST 出现，不得因为首帧列表高度尚未量到而一直不出现。

#### Scenario: 超过阈值就出现

- **WHEN** 用户在资讯列表上划，滚动已经超过现有回到顶部阈值，且列表仍是当前栏目
- **THEN** 回到顶部按钮 MUST 可见

#### Scenario: 锚点晚到仍要登记

- **WHEN** 回到顶部要画到浮动层，而登记时锚点还没有
- **THEN** 锚点一旦就绪，系统 MUST 完成登记
- **AND** MUST NOT 一直等到用户切走栏目再切回来

#### Scenario: 冷启动后立刻上滑

- **WHEN** 用户冷启动后立刻在资讯列表上滑，滚动已经超过现有回到顶部阈值
- **THEN** 回到顶部按钮 MUST 出现
- **AND** MUST NOT 需要再切走栏目才出现

### Requirement: 回顶圆钮只在玻璃层裁圆

回顶圆钮 MUST 只在玻璃层裁成圆形。阴影层 MUST NOT 裁圆，以免 HDR 验证页等场景出现外切正方形阴影。

#### Scenario: 阴影不被裁成方块外框

- **WHEN** 回顶圆钮显示且带平台阴影
- **THEN** 玻璃层 MUST 圆形裁切
- **AND** 阴影层 MUST NOT 被同样裁成正方形外轮廓

### Requirement: Theme change reseeds one frozen home frame

文章盖住首页且首页正在只贴冻结画面时，主题变化 MUST 通过现有的单帧重录闸门再请求一帧。正常滚动时的直接绘制 MUST 保持不变。系统 MUST NOT 改回每帧重录。封面视口预热、列表重组收缩、速览快照、着色器缓存和来源 logo 缓存 MUST NOT 因这一帧重录被改掉。

#### Scenario: Theme change while blitting requests one reseed

- **WHEN** 文章盖住首页，绘制模式是只 blit 冻结画面，用户切换明暗主题
- **THEN** 系统 MUST 再录一帧然后继续 blit
- **AND** MUST NOT 在主题未变时每帧重录

#### Scenario: Normal scroll stays direct draw

- **WHEN** 首页列表在正常滚动，不在冻结窗
- **THEN** 绘制模式 MUST 仍是 DirectDraw
