---
type: Explore Notes
title: Explore — v14809-home-subscription-settings-vm
description: Phase 1 探索结论（req-to-deliver）。
tags: [req-to-deliver, explore, phase-1]
timestamp: 2026-09-05T10:50:00+08:00
change: v14809-home-subscription-settings-vm
---

# Explore — v14809-home-subscription-settings-vm

## 一句话

把首页「整页重算」改成「谁变谁重绘」，把设置子页从「页面直接翻仓库」改成「页面只问本页管家」，顺手删掉一个没人进的旧设置页，版本升到 1.4.8.09。

## 需求来源

- 本会话已确认计划：`~/.cursor/plans/首页订阅与设置vm_30ab4435.plan.md`
- 用户已书面授权：必做 1/2/3/5、删死页 `DeepSeekSettingsScreen.kt`、版本 1.4.8.09、更新 README/UPGRADE、debug+release 编译清零错误与警告。

## graphify

- `graphify_bootstrap: exists`（`graphify-out/graph.json` 已在，未重建）
- query 命中：`AppContainer`（community 8，god node）、`HomeScreen()`（community 4）、`HomeViewModel.kt`、各设置 Screen、`SettingsL2Content()`。结论与主线程 grep 一致。

## investigator

- `investigator: skipped` — 用户已指明文件/模块（≤5 组路径：HomeScreen/HomeViewModel、各设置 Screen、迁移/钉点测试），主线程 Read/grep 即可，未另派子代理。

## 代码事实（已核对）

### 首页（必做 1/2/3）

- `HomeScreen.kt`（约 756 行起 `fun HomeScreen`）顶层同时订 VM 切片与 DataStore：
  - 已走 VM：`feedState` / `searchState` / `summaryState` / `articleMetaState` / `toastState` / `displayCopyState` / `inboxTriageUiState`（VM 487–508 行已 `map{}.distinctUntilChanged()` 切片）。
  - 仍直读 `AppContainer`：`topicClassificationDataStore`（status/tagToTopic/customTopics，863–865）、`aiUserProfileDataStore`（866）、`articleInsightDataStore.allEntriesFlow`（874）、`readLaterDataStore.allEntriesFlow`（877）、`inboxTriageDataStore.triageDoneLinksFlow`（924）等。
- `HomeViewModel` 已有可复用切片：`topicClassificationTagToTopic/CustomTopics/HiddenTags`（511–513）；内部已收 `triageDoneLinksFlow` 进私有 `triageDoneLinksState`（1478–1479）但未公开。
- 速览卡片只取 `quickConclusion/relevanceReason/changeSummary` 三字段（HomeScreen 约 1907–1909、2057–2059），却订整库 `allEntriesFlow` → 任一 link 写入触发整页重组。
- `ArticleInsightDataStore.observe(link)` 已存在（约 75 行），但 `map { it[link] }` 在他 link 更新时仍发射 → 必须 `distinctUntilChanged()`。
- 分流候选 `buildInboxTriageCandidates`（HomeScreen 415 行）在 Screen `LaunchedEffect`（927–938）又算一遍；VM 已有 items+readLinks+doneLinks 且内部已调用同函数（约 1522/1549/1570/3105）。
- 推理任务列表已用 per-task flow 修过同类问题（`InferenceTaskListQueueBindings.rememberForegroundQueueTask` + `InferenceTaskCoordinator.taskStateFlows`），是本波速览改造的现成范式。

### 设置子页（必做 5）

- 无 VM、Screen 直读 `AppContainer`：`RssSettingsScreen`（5 处）、`MoreSettingsScreen`（9）、`CloudLlmSettingsScreen`（14）、`ConfigImportExportScreen`（约 61 处，导出/导入依赖成串）。
- 已有 VM 但 Screen 仍直读：`DataCleanupScreen`（`autoCleanMmapOnGarbage` 497/540）、`AiCapabilitySettingsScreen`（`ensureEmbeddingLoaded`）、`MyAiProfileScreen`（`cachedItemsFlow`/`readLinks`/`favoriteLinks`）。
- 已干净不扩：`LlmSettingsScreen`、`PodcastPersonalizationScreen`、`PermissionCheckScreen`、`SettingsScreen`（纯导航）。
- 死页：`DeepSeekSettingsScreen.kt` 无调用方；L2 路由 `deepseek` 实际打开端侧 `LlmSettingsScreen`（`SettingsL2Content` 90–95）。删除后须从 `SettingsCardRowConventionTest.buttonLockedSources`（约 215 行）移除该路径。

### 版本 / 迁移 / 钉点

- 当前 `app/build.gradle.kts`：`versionCode = 14808` / `versionName = "1.4.8.08"`（224–225）。
- `LightSpotMigrationManifest.declarations()` 含 `14808 noStorageChanges = true`；本波新增 `14809 noStorageChanges = true`（无存储格式变化）。
- `V14808VersionPinGuardTest` 目前锁「当前包=1.4.8.08」→ 须历史化（对齐 `V14807VersionPinGuardTest`：只锁 UPGRADE 章节，不锁当前包）；新建 `V14809VersionPinGuardTest`。
- `StorageReleaseManifest14807Test` 增补 `14808→14809` 相邻无存储步骤。
- `MigrationRegistryVersionWindowTest` 里的 `14809` 是假清单夹具（`podcast_bgm_v14809`），与真实 manifest 无关，不混改。

## 历史记忆核对

| mem | 结论 |
|---|---|
| mem-035 per-task-state-flow | **已核对** — 速览改造照此范式（per-link flow + diff），禁整 Map 订阅 |
| mem-094 feed-warmup-prefer-warmed | 已核对 — 不动预热/defer/lastLoaded 时序 |
| mem-007 cold-start-feed-stable | 已核对 — 不动稳定窗 defer 语义 |
| mem-013 feed-pending-flush | 已核对 — 不动 flush 时序 |
| mem-101 ui-performance-protect-window | 已核对 — 保护窗只让 PreVec 错峰；本波不改 |
| mem-138 / mem-216 / mem-217 端侧并发与 AI 搜索 | 已核对 — 不动推理调度 |
| mem-189 provide-unified-list-scroll | 已核对 — 设置子页滚动仍走 `ProvideUnifiedListScroll`，不另起 |
| mem-058 display-copy-gateway | 已核对 — 不新增裸文案格式化 |
| mem-020 / mem-023 AI 速览 merge/scheduler | 已核对 — 不在 VM 裸 merge/clear pending |
| mem-182 regression-guard-needs-memory | 已核对 — 新增源码守卫须对应 memory/spec-drift（本波守卫对应既有「Screen 禁直读」架构决策） |
| mem-151 no-parallel-kotlin-compile | 已核对 — debug/release 编译串行跑，不并行 |
| mem-176 four-pillar-version-gate | 已核对 — 该门禁针对岛/HDR/Live 版本；本波 1.4.8.09 为订阅/设置重构，不涉四项，但 bump 仍须用户明示（已明示） |
| mem-056 / mem-038 / mem-057 测试对齐业务现实 | 已核对 — 改行为须同步改单测；测试数据对齐业务现实 |
| mem-042 no-rollback | 已核对 — 不擅自 restore/对照 HEAD |
| mem-181 memory-conflict-ask-user | 已核对 — 本波未发现与既有 mem 矛盾 |
| glass/anr/chip/dialog 等域包 | 不适用 — 本波不改 unified chrome / 玻璃 / chip 边距 / 弹窗宽度 |

## 核心问题 / 约束 / 风险

- **核心问题**：首页顶层订阅过宽（整库 Map、重复订 VM 已有数据），后台一写就整页重组；设置子页直读单例，不可测。
- **约束**：不降玻璃/动效；不拆 HomeViewModel；不动推理 Coordinator/预热/滚动保护；不改 chip 冻结边距；编译不并行。
- **风险**：
  1. 换订阅口首帧初值不一致 → 闪空/闪旧（对齐 bootstrap / `Eagerly` 初值）。
  2. 分流候选并入 VM 后，占位高度/`restoreFinished`/`usingFallback`/defer 回归（只并计算，不改判定）。
  3. 速览 per-link 若漏 `distinctUntilChanged` 等于没修。
  4. 删死页后 `SettingsCardRowConventionTest` 找不到文件误红（同步改清单）。
  5. 版本钉点/迁移测试连带红（历史化 14808 + 新建 14809 + manifest 14809）。

## 建议 change / surface

- surface：`mobile-native`（Android App，无网页）。
- change：`v14809-home-subscription-settings-vm`（已建目录与 state）。

## 未决问题

- 本关无新增未决问题（版本号、删死页、设置范围均已在计划阶段由用户拍板）。

## 拟写入的文件路径

- 本 Phase 不写方案文件（proposal/design/tasks 属 Phase 3）。explore 结论仅供 Phase 2/3 消费。

## 产出路径

- `openspec/changes/v14809-home-subscription-settings-vm/explore-notes.md`
- `openspec/changes/v14809-home-subscription-settings-vm/.req-deliver-state.json`
