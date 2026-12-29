# app-architecture-snapshot

## Purpose

Documents architecture snapshots and panel layout conventions for performance-sensitive UI paths in LightSpot.

## Requirements

### Requirement: Architecture snapshot documented

This change MUST include an architecture snapshot in the change design artifact describing UI component layering (unified / business / screen / panel shell), AppContainer as an assembly graph only, the three Activity-scoped owners, constructor injection via `*Dependencies` + Factory (no Hilt/Koin), file-size budgets (new files ≤ 500 lines), and the seven-stage overhaul. Full migration off AppContainer reads is **in scope**. Design MUST NOT list “full AppContainer migration” as an explicit non-goal.

#### Scenario: Developer reads design artifact

- **WHEN** a developer opens the change design document
- **THEN** they MUST find the layering, owner table, injection pattern, size budgets, and stage order
- **AND** they MUST NOT find a non-goal that forbids migrating AppContainer reads out of data/UI

### Requirement: MyAiProfile ViewModel boundary

我的习惯 page MUST use a dedicated ViewModel for profile and refresh state instead of reading `AppContainer` directly from Composables. 本要求推广到全部设置子页与首页：任何 Screen Composable MUST NOT 直读 `AppContainer.*DataStore` / `*Repository` / `*Coordinator` 获取页面数据，MUST 经本页 ViewModel；仅进程门控/导航壳层调用（`setUiPerformanceProtected` / `appResumedFlow` / `ensureEmbeddingLoaded`）豁免。

#### Scenario: Screen consumes UiState

- **WHEN** `MyAiProfileScreen` is displayed
- **THEN** profile data and refresh UI state MUST be provided by `MyAiProfileViewModel`
- **AND** navigation callbacks MUST remain orchestrated at Screen layer

#### Scenario: Any settings screen consumes its own ViewModel

- **WHEN** 任一设置子页 Screen 组合
- **THEN** 页面数据 MUST 来自本页 ViewModel
- **AND** Screen MUST NOT 直读 `AppContainer` 数据层（豁免清单除外）

#### Scenario: HomeScreen consumes ViewModel slices

- **WHEN** `HomeScreen` 组合
- **THEN** 页面数据 MUST 来自 `HomeViewModel` 切片 StateFlow
- **AND** Screen MUST NOT 直读 `AppContainer` 数据层（豁免清单除外）

#### Scenario: Design documents data flow

- **WHEN** developer reads change `design.md`
- **THEN** it MUST include MyAiProfile Screen → ViewModel → DataStore/Scheduler diagram

### Requirement: Panel list height aligns with panel max fraction

Panel feed lists MUST derive maximum scrollable height from the same max-height fraction convention as UnifiedPanel, not an independent fixed dp constant.

#### Scenario: Info selection on varying screen heights

- **WHEN** the info selection panel is shown on devices with different screen heights
- **THEN** the list maximum height MUST align with the panel max height fraction minus header spacing

### Requirement: Manual QA full matrix for component migration

Manual QA for this change MUST cover all GlobalPanel types across portrait and landscape plus entry screens documented in `manual-qa.md`, reflecting full `ui/components` migration scope.

#### Scenario: QA checklist scope

- **WHEN** manual QA is prepared for this change
- **THEN** it MUST include tag selection, info selection, AI insight scope, and hidden tags panels in both orientations and MUST include smoke paths for SummaryCard, podcast cards, and article images affected by import moves

### Requirement: Rotation remount state preservation architecture

The adaptive UI layer SHALL preserve in-page state across portrait/landscape remount. User-visible rotation and memory behavior MUST match the rotation pack recorded on the pre-branch mainline install. Sharing one settings L2 content composition between portrait and landscape is allowed. Changing BackHandler or substack push-pop **user-visible** routes is forbidden unless the rotation pack is updated with an explicit user decision.

#### Scenario: Remount does not reset hoisted list scroll

- **WHEN** a settings L2 page with hoisted list scroll rotates
- **THEN** main list scroll position SHALL remain as before rotation
- **AND** the rotation pack vs the pre-branch mainline install SHALL still pass

### Requirement: Landscape settings L2 push navigation animation

Landscape settings L2 SHALL use push-style horizontal transitions for subpage open/close in the right pane, aligned with portrait L2 slide expectations.

#### Scenario: Landscape subpage slide matches portrait intent

- **WHEN** opening the same L2 subpage in landscape and portrait
- **THEN** both orientations SHALL present horizontal slide enter animation (not fade-only replace)

### Requirement: Navigation perf booster timeout end

`NavigationPerfBooster.onNavigationStart` SHALL guarantee a paired `onNavigationEnd` for every start, including non-article-content transitions. For non-`articleContentTransition` starts, a default safe timeout SHALL schedule `onNavigationEnd` (cancelable by an explicit `onNavigationEnd` call) to prevent `Window.setSustainedPerformanceMode(true)` from staying on indefinitely.

#### Scenario: Non-article start auto-ends

- **WHEN** `onNavigationStart` is called without `articleContentTransition=true`
- **THEN** a default safe timeout (800–1500ms range) schedules `onNavigationEnd` unless an explicit `onNavigationEnd` cancels it first

#### Scenario: Article path keeps manual end

- **WHEN** `onNavigationStart(articleContentTransition=true)` is called
- **THEN** existing manual/timeout end behavior is preserved; explicit `onNavigationEnd` cancels the auto-end runnable

#### Scenario: No sustained boost leak

- **WHEN** any navigation start path completes
- **THEN** `setSustainedPerformanceMode(false)` is guaranteed to run; `PowerThermalTelemetry.sustainedBoost` reflects the actual state

#### Scenario: Call site audit

- **WHEN** the change is implemented
- **THEN** all `onNavigationStart` call sites (MainActivity, LightSpotHomeTabPagerLayers, SettingsL2Content, InferenceTaskListScreen, ArticleHelper) are audited to ensure each path has an end or timeout

### Requirement: 架构与持久层治理文档

本 change SHALL 交付业务架构治理文档（分层、耦合点、页面跳转与滑动热点清单及处置）与持久层治理文档（存储总表、查询/写入/快照/清理联动及缺口处置）；热点修复 SHALL 只走架构正修，禁止以降低视觉或动效为代价。

#### Scenario: 文档落盘且热点有处置

- **WHEN** change 进入开发阶段
- **THEN** 两份治理文档落盘于 change 目录，热点清单每项有「修复/缓修+理由」处置

### Requirement: 清理联动缺口对齐

持久层清理 SHALL 保持不感兴趣向量库独立于普通 feed prune（删资讯不得影响 AI 画像数据）；清理数据设置页 SHALL 提供独立的「不感兴趣数据」清理卡片；缓存清理策略与列表 prune 策略 SHALL 保持同一口径，不得出现「列表仍在展示而缓存被清」的分叉。

#### Scenario: 删资讯不动不感兴趣向量

- **WHEN** feed prune 或清理资讯缓存执行
- **THEN** 不感兴趣向量库不受影响，AI 画像/分流数据完整

#### Scenario: 独立清理不感兴趣数据

- **WHEN** 用户在清理数据设置页点击「不感兴趣数据」清理卡片并确认
- **THEN** 不感兴趣向量库与相关 DataStore 被清空，其他数据不受影响

### Requirement: 不感兴趣数据清理卡片形式

清理数据设置页的「不感兴趣数据」卡片 SHALL 遵循设置卡行规范：`UnifiedCard` + `UnifiedCardRow`（左侧标题+说明，右侧带 icon 的 `UnifiedCapsuleButton`，对齐既有清理按钮行范本）；点击 SHALL 弹 `UnifiedDeleteConfirmDialog` 确认；清理完成后 SHALL 给出计数归零与提示反馈。

#### Scenario: 卡片形式合规

- **WHEN** 查看清理数据设置页
- **THEN** 「不感兴趣数据」卡片与其他清理卡片形式一致（CardRow + 胶囊按钮 + 确认弹窗 + 清理后反馈）
