---
type: Design
title: Design — v14809-home-subscription-settings-vm
description: 首页订阅收窄 + 设置子页 ViewModel 技术设计
tags: [req-to-deliver, design, phase-3]
timestamp: 2026-09-05T11:02:00+08:00
change: v14809-home-subscription-settings-vm
surface: android-native
req-deliver-change: v14809-home-subscription-settings-vm
version-bump-authorized: true
visual-preview-enabled: false
---

## Context

见 proposal.md「Why」。技术现状：

- `HomeViewModel` 已把 `HomeUiState` 切成 `feedState`/`searchState`/`summaryState`/`articleMetaState`/`toastState`/`displayCopyState`/`inboxTriageUiState`（`map{}.distinctUntilChanged()` + `stateIn`）。`HomeScreen` 已订这些片，但顶层仍直读若干 DataStore。
- `HomeViewModelDependencies` 已是 Factory 装配范式（`fromAppContainer`），单测可构造 fake。
- 推理任务列表已用 per-task flow 解决同类重组风暴（`InferenceTaskCoordinator.taskStateFlows` + `rememberForegroundQueueTask`），mem-035。
- `ArticleInsightDataStore.observe(link)` 已存在，但 `map { it[link] }` 在他 link 更新时仍发射。
- 设置子页：`RssSettingsScreen`/`MoreSettingsScreen`/`CloudLlmSettingsScreen`/`ConfigImportExportScreen` 无 VM；`DataCleanupScreen`/`AiCapabilitySettingsScreen`/`MyAiProfileScreen` 有 VM 但 Screen 仍直读。
- 设置 L2 在横屏经 `SettingsL2Content` 挂同一批 Screen；子页切换走 `ChildPaneStackState`。

## Goals / Non-Goals

**Goals:**

- 首页：Screen 只订 VM 切片；速览 per-link；稍后读整表下沉到分流子组；分流候选单源在 VM。
- 设置：每个设置子页只订本页 VM；Screen 禁直读 `AppContainer`（豁免清单除外）。
- 版本 1.4.8.09 + 迁移 noStorageChanges + 钉点测试 + README/UPGRADE。
- debug/release 编译 error/warning 清零。

**Non-Goals:**

- 不拆 `HomeViewModel` 成多 VM（胖 VM + 窄订阅是当前取舍）。
- 不动推理 Coordinator / 预热 / 滚动保护窗 / 玻璃 / 动效 / chip 边距。
- 不改导入/导出、清理、RSS 增删的业务行为。
- 不删 `DeepSeekSettingsScreen` 以外的死代码。

## Decisions

### D1：首页去重——Screen 只订 VM 已有/新公开切片

- `topicClassificationTagToTopic/CustomTopics/HiddenTags` 已在 VM（511–513），Screen 直接改用。
- 新增 VM 公开：`topicClassificationStatus`、`aiUserProfile`、`triageDoneLinks`（内部已有私有 `triageDoneLinksState`，改公开）、`aiInsightReschedulePending`、`homeBatchRunPending`。
- 初值对齐现 `collectAsState(initial=...)`：空 Map / 空 Set / `"idle"` / `false` / `null`，避免首帧闪空（mem-090/091）。
- **备选**：把整份 `HomeUiState` 给 Screen 一次性订——否决，会绑死 feed/Toast 与速览写入。

### D2：速览 per-link——照抄推理列表 per-task 范式

- 新增 `rememberArticleInsightCard(link)`（放 `ui/business/` 或 `HomeScreenComponents.kt` 就近）：内部 `AppContainer.articleInsightDataStore.observe(link).map { 三字段 }.distinctUntilChanged().collectAsState(initial=null)`。
- `HomeScreen` 删除顶层 `allEntriesFlow`；`HomeFeedListItem` 调用点改为传 `link`，卡片内部订阅。
- 搜索态 `items.take(3)` 与 Feed 同 link：各自订阅幂等（只读），`distinctUntilChanged` 保证他 link 写入不发射。
- **备选**：VM 出整份 `Map<String, InsightCardPreview>`——否决，仍是整库订阅（mem-035）。

### D3：稍后读整表下沉到分流子组

- VM 公开 `readLaterEntries: StateFlow<Map<String, ReadLaterEntry>>`（deps 已有 `readLaterDataStore`）。
- 分流「稍后」合表（`InboxTriageContentArea` 或同等子 Composable）内部 collect；`HomeScreen` 第一层不订。
- 文件顶部稍后读整理（581–716）改为调 VM 方法（VM 内 `viewModelScope` + deps）。
- **备选**：整表留在 Screen 顶层——否决，任一稍后读写入触发整页重组。

### D4：分流候选单源在 VM

- `InboxTriageUiState` 增加 `inboxAiCandidates: List<FeedItem>`。
- VM 内 `combine(feedItems, readLinks, triageDoneLinks).distinctUntilChanged().flowOn(Dispatchers.Default)`，公式逐字复用 `buildInboxTriageCandidates`（含 24h 窗、未读、done 过滤）。
- 删除 Screen `LaunchedEffect(feedState.items, mergedReadLinks, inboxTriageDone)`。
- 时序核对：VM combine 与 Screen LaunchedEffect 同源同序；黄金样本单测锁输出；现有 `InboxReadLaterMergeTest`/`InboxTriageCollapsedHeightTest`/`HomeAiInsightBatchLifecycleTest` 锁占位高度与 restore。

### D5：设置子页 VM——Factory 装配，Activity 级作用域

- 新建 `RssSettingsViewModel` / `MoreSettingsViewModel` / `CloudLlmSettingsViewModel` / `ConfigImportExportViewModel`，各带 `Factory`（对齐 `HomeViewModelDependencies.fromAppContainer` 范式）。
- 作用域：**Activity 级**（`viewModel()` 默认挂在宿主），横屏 `SettingsL2Content` 切换子页不丢未保存输入（STOP_2-d-1）。
- `ConfigImportExportViewModel` 经 deps 注入 `appScope` + 前台 Service 引用；导入/导出任务不随子页销毁（STOP_2-d-2）。
- 收干 `DataCleanupScreen`（`autoCleanMmapOnGarbage` 进出 VM）、`AiCapabilitySettingsScreen`（`ensureEmbeddingLoaded` 走 `LlmSettingsViewModel`）、`MyAiProfileScreen`（`cachedItemsFlow`/`readLinks`/`favoriteLinks` 进 VM）。
- 卡内行继续 `UnifiedCardRow`；禁止为接 VM 改 `UnifiedSwitch`。

### D6：「Screen 禁直读」豁免清单（STOP_2-d-5）

守卫测试白名单（仅进程门控/导航壳层，非页面数据订阅）：

- `AppContainer.setUiPerformanceProtected(...)`（`onDispose`）
- `AppContainer.appResumedFlow`（→ `autoRefreshOnResume`）
- `AppContainer.llmTaskRouter.ensureEmbeddingLoaded()`（壳层触发，非订阅）

其余 `AppContainer.*DataStore` / `*Repository` / `*Coordinator` 在 Screen 函数体出现即守卫红。

### D7：删死页

- 删 `DeepSeekSettingsScreen.kt`（用户已授权）；`SettingsCardRowConventionTest.buttonLockedSources` 移除该路径。
- 云端 Key 只在 `CloudLlmSettingsScreen` + 新 `CloudLlmSettingsViewModel`。

### D8：版本 1.4.8.09 + 钉点

- `app/build.gradle.kts`：`versionName = "1.4.8.09"` / `versionCode = 14809`。
- `LightSpotMigrationManifest.declarations()` 追加 `MigrationReleaseDeclaration(versionCode = 14809, noStorageChanges = true)`。
- `V14808VersionPinGuardTest` 历史化（对齐 `V14807`：只锁 UPGRADE 章节，不锁当前包）；新建 `V14809VersionPinGuardTest`。
- `StorageReleaseManifest14807Test` 增补 `14808→14809` 相邻无存储步骤。
- `MigrationRegistryVersionWindowTest` 的 `14809` 是假清单夹具，不混改。

### D9：README / UPGRADE

- UPGRADE 顶部「当前版本」改 1.4.8.09；新增 `## 1.4.8.09（2026-09-05） {#upgrade-14809}`，主题覆盖：首页订阅收窄、设置子页 VM、删死页；写明无存储变化、禁止借本版关模糊/关形变（mem-083）。
- README 首段「当前版本：1.4.8.09」+ 主题句 + 链接到 `#upgrade-14809`。

### D10：编译门禁

- `./gradlew :app:assembleDebug` 与 `:app:assembleRelease` **串行**（mem-151）。
- error 清零；warning 清零（本波新/改文件必须消；第三方历史 warning 确认非本波引入后逐条列出）。

## Risks / Trade-offs

- [换订阅口首帧初值不一致 → 闪空/闪旧] → 初值对齐现 `initial=`；冷启动手验 + 现有 bootstrap 测试。
- [分流候选并入 VM 时机与 Screen 不同 → 占位高度/restore 回归] → 公式逐字不变；黄金样本 + 既有三项分流测试。
- [速览 per-link 漏 `distinctUntilChanged` → 等于没修] → 单测锁「他 link 更新不发射」。
- [删死页后守卫找不到文件] → 同步改 `SettingsCardRowConventionTest` 清单。
- [设置 VM 作用域选错 → 横屏丢输入] → Activity 级 + 手验横屏切换。
- [版本钉点连带红] → 历史化 14808 + 新建 14809 + manifest 14809 一并改。

## Migration Plan

无存储格式变化（`noStorageChanges`）。升级路径 14808→14809 走 manifest 链，无迁移步骤。回滚：git revert 本 change 提交（用户授权后）。

## Open Questions

无（STOP_2 五条已全部在本设计处置）。
