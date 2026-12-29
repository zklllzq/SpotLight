---
type: Tasks
title: Tasks — v14809-home-subscription-settings-vm
description: 首页订阅收窄 + 设置子页 ViewModel + 1.4.8.09 任务拆分
tags: [req-to-deliver, tasks, phase-3]
timestamp: 2026-09-05T11:05:00+08:00
change: v14809-home-subscription-settings-vm
---

# Tasks — v14809-home-subscription-settings-vm

## 1. 首页去重订阅 · type: behavior

- [x] 1.1 `HomeViewModel` 公开 `topicClassificationStatus` / `aiUserProfile` / `triageDoneLinks` / `aiInsightReschedulePending` / `homeBatchRunPending` StateFlow（初值对齐现 `collectAsState(initial=...)`）；`HomeScreen` 改订这些并删除对应 `AppContainer.*DataStore.collectAsState`；验证：新建守卫测试 `HomeScreenSubscriptionGuardTest` 锁 `fun HomeScreen` 体不含 DataStore `collectAsState`（豁免进程门控），且冷启动手验不闪空
- [x] 1.2 进程门控调用（`setUiPerformanceProtected` / `appResumedFlow` / `ensureEmbeddingLoaded`）保留壳层并写入守卫白名单；验证：守卫测试含豁免清单断言

## 2. 速览按条订阅 · type: behavior

- [x] 2.1 新增 `rememberArticleInsightCard(link)`（`observe(link).map{三字段}.distinctUntilChanged()`）；`HomeFeedListItem` 调用点改为传 link 内部订阅；`HomeScreen` 删除顶层 `articleInsights = allEntriesFlow`；验证：单测 `ArticleInsightObserveDistinctTest` 锁「他 link 更新不发射」
- [x] 2.2 搜索态 `items.take(3)` 与 Feed 同 link 各自订阅（只读）；验证：手验搜索态速览文案与列表一致

## 3. 稍后读整表下沉 · type: behavior

- [x] 3.1 `HomeViewModel` 公开 `readLaterEntries: StateFlow<Map<String, ReadLaterEntry>>`；分流「稍后」子组内部 collect；`HomeScreen` 第一层不订；验证：手验稍后读写入只重组分流子组
- [x] 3.2 文件顶部稍后读整理（581–716）改为调 VM 方法；验证：整理后列表与归档行为与现网一致

## 4. 分流候选单源 · type: behavior

- [x] 4.1 `InboxTriageUiState` 增加 `inboxAiCandidates`；VM 内 `combine + distinctUntilChanged + Dispatchers.Default`，公式逐字复用 `buildInboxTriageCandidates`；删除 Screen 对应 `LaunchedEffect`；验证：黄金样本单测输出逐条一致
- [x] 4.2 跑 `InboxReadLaterMergeTest` / `InboxTriageCollapsedHeightTest` / `HomeAiInsightBatchLifecycleTest` 锁占位高度与 restore；验证：三测全绿

## 5. 设置子页新建 ViewModel · type: behavior

- [x] 5.1 新建 `RssSettingsViewModel` + Factory；`RssSettingsScreen` 改订 VM；验证：RSS 增删改与 `fetchFeedTitle` 行为不变
- [x] 5.2 新建 `MoreSettingsViewModel` + Factory；`MoreSettingsScreen` 改订 VM；验证：自动缓存/HDR/横屏调试/OpenCL 预热行为不变
- [x] 5.3 新建 `CloudLlmSettingsViewModel` + Factory；`CloudLlmSettingsScreen` 改订 VM；验证：DeepSeek/火山 Key、余额、历史行为不变
- [x] 5.4 新建 `ConfigImportExportViewModel` + Factory（deps 注入 `appScope` + 前台 Service 引用）；`ConfigImportExportScreen` 改订 VM；验证：导出进行中退出子页仍继续（手验）

## 6. 收干已有 VM 的 Screen 直读 · type: behavior

- [x] 6.1 `DataCleanupScreen` 的 `autoCleanMmapOnGarbage` 进出 `DataCleanupViewModel`；验证：开关读写行为不变
- [x] 6.2 `AiCapabilitySettingsScreen` 的 `ensureEmbeddingLoaded` 走 `LlmSettingsViewModel`；验证：触发加载行为不变
- [x] 6.3 `MyAiProfileScreen` 的 `cachedItemsFlow` / `readLinks` / `favoriteLinks` 进 `MyAiProfileViewModel`；验证：画像页数据与刷新行为不变

## 7. 删死页 · type: verify-build

- [x] 7.1 删 `DeepSeekSettingsScreen.kt`；从 `SettingsCardRowConventionTest.buttonLockedSources` 移除该路径；验证：全工程无 `DeepSeekSettingsScreen` 引用，`SettingsCardRowConventionTest` 绿

## 8. 设置 Screen 守卫 · type: verify-build

- [x] 8.1 新建 `SettingsScreenNoAppContainerGuardTest`：锁各设置 Screen 的 `@Composable fun *Screen` 函数体不含 `AppContainer.`（豁免清单除外）；验证：守卫绿且对本波改动后的 Screen 生效

## 9. 版本号更新 · type: verify-build

- [x] 9.1 `app/build.gradle.kts` 改 `versionName = "1.4.8.09"` / `versionCode = 14809`；验证：BUILD 产物版本一致
- [x] 9.2 `LightSpotMigrationManifest.declarations()` 追加 `14809 noStorageChanges`；`V14808VersionPinGuardTest` 历史化；新建 `V14809VersionPinGuardTest`；`StorageReleaseManifest14807Test` 增补 14808→14809；验证：相关钉点/迁移测试全绿

## 10. README 与 UPGRADE 刷新 · type: verify-build

- [x] 10.1 UPGRADE 顶部「当前版本」改 1.4.8.09，新增 `{#upgrade-14809}` 章节（覆盖首页订阅、设置 VM、删死页；写明无存储变化、禁关模糊/形变）；README 首段同步；验证：`V14809VersionPinGuardTest` 绿

## 11. 编译门禁 · type: verify-build

- [x] 11.1 串行跑 `./gradlew :app:assembleDebug` 与 `:app:assembleRelease`；验证：两 variant exit 0，error 清零
- [x] 11.2 编译 warning 清零（本波新/改文件必须消；第三方历史 warning 确认非本波引入后逐条列出）；验证：构建日志无本波引入的 `w:`

## 12. 文档落点 · type: verify-build

- [x] 12.1 写入 `docs/home-ui-subscription-and-settings-vm.md`（必做/不做、订阅规则、设置页清单、验收）；同步 `docs/architecture-snapshot-14619.md`「Screen 禁直读」句；验证：文档与实现一致
