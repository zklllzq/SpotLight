# home-feed-subscription-scoping Specification

## Purpose
首页 UI 订阅边界：Screen 只订阅 ViewModel 已切片的 StateFlow；速览/稍后读按 link 或子组订阅；分流候选单源在 ViewModel，避免后台写入触发整页重组。

## Requirements

### Requirement: HomeScreen subscribes only to ViewModel slices

`HomeScreen` MUST 只订阅 `HomeViewModel` 公开的 StateFlow 切片获取页面数据；MUST NOT 在 `HomeScreen` 函数体内直接 `collectAsState` 任何 `AppContainer.*DataStore` 的 Flow（进程门控豁免除外）。

#### Scenario: Topic classification and profile come from ViewModel

- **WHEN** `HomeScreen` 组合
- **THEN** 主题分类状态、tagToTopic、customTopics、AI 画像 MUST 来自 `HomeViewModel` 公开的 StateFlow
- **AND** `HomeScreen` MUST NOT 直接订阅 `AppContainer.topicClassificationDataStore` 或 `AppContainer.aiUserProfileDataStore`

#### Scenario: Process-gating calls are exempt

- **WHEN** `HomeScreen` 需要设置 UI 性能保护窗或响应 app resume
- **THEN** 它 MAY 调用 `AppContainer.setUiPerformanceProtected` / 订阅 `AppContainer.appResumedFlow`
- **AND** 这些进程门控调用 MUST NOT 被守卫误判为数据订阅

### Requirement: Article insight cards subscribe per link

首页速览卡片 MUST 按 link 订阅该条速览（`observe(link)` + `distinctUntilChanged`）；`HomeScreen` MUST NOT 在顶层订阅整份 `allEntriesFlow`。

#### Scenario: Another link's insight update does not recompose this card

- **WHEN** 后台写入 link B 的速览
- **THEN** link A 的卡片 MUST NOT 重组
- **AND** link A 卡片订阅的 Flow MUST NOT 发射新值

#### Scenario: Search and feed may share a link

- **WHEN** 同一 link 同时出现在搜索结果与 Feed 列表
- **THEN** 两处 MAY 各自订阅该 link 的速览
- **AND** 订阅 MUST 为只读，MUST NOT 引入双写

### Requirement: Read-later map is scoped to the triage section

稍后读整表 Map MUST 由 `HomeViewModel` 公开为 StateFlow，并仅在分流「稍后」子组 Composable 内 collect；`HomeScreen` 函数第一层 MUST NOT 订阅整份 `allEntriesFlow`。

#### Scenario: Read-later write does not recompose whole HomeScreen

- **WHEN** 后台写入一条稍后读
- **THEN** `HomeScreen` 根 Composable MUST NOT 因该写入重组
- **AND** 仅分流「稍后」子组 MAY 重组

### Requirement: Inbox triage candidates are computed once in ViewModel

分流候选列表 MUST 在 `HomeViewModel` 内由 `combine` + `distinctUntilChanged` 单源计算（公式与既有 `buildInboxTriageCandidates` 逐字一致：24h 窗、未读、done 过滤）；`HomeScreen` MUST NOT 用 `LaunchedEffect` 重复计算同一候选。

#### Scenario: Candidate output matches golden sample

- **WHEN** 给定相同 items / readLinks / triageDoneLinks
- **THEN** VM 输出的候选 MUST 与 `buildInboxTriageCandidates` 黄金样本逐条一致

#### Scenario: Cold-start placeholder and restore are unchanged

- **WHEN** 冷启动恢复分流卡
- **THEN** 占位高度、`restoreFinished`、`usingFallback` 时序 MUST 与改前一致
