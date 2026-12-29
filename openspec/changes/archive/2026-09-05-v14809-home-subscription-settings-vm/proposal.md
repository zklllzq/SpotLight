---
type: Proposal
title: v14809-home-subscription-settings-vm
description: 首页订阅收窄 + 设置子页 ViewModel + 1.4.8.09
tags: [req-to-deliver, proposal, phase-3]
timestamp: 2026-09-05T11:00:00+08:00
change: v14809-home-subscription-settings-vm
surface: android-native
---

## Why

首页顶层同时订阅 ViewModel 切片与整库 DataStore Flow（速览 `allEntriesFlow`、稍后读 `allEntriesFlow`、主题分类、画像、分流完成集合），任一后台写入都会触发 `HomeScreen` 整页重组；速览卡片只用三字段却订整库 Map。设置子页（RSS / 更多 / 云端 Key / 导入导出）在 Composable 里直读 `AppContainer`，不可测且与既有「Screen 禁直读」架构决策相悖。此外存在一个无路由死页 `DeepSeekSettingsScreen.kt`。

## What Changes

- **首页去重订阅**：`HomeScreen` 只订 `HomeViewModel` 已切片的 StateFlow；主题分类、画像、分流完成集合、批 pending 等改由 VM 公开（对齐现有 `feedState`/`searchState` 切片模式）。
- **速览按条订阅**：`ArticleInsightDataStore.observe(link)` + `distinctUntilChanged()` 下沉到 `HomeFeedListItem`；`HomeScreen` 删除顶层 `allEntriesFlow`（照抄推理任务列表 per-task flow 范式，mem-035）。
- **稍后读整表下沉**：`readLaterEntries` 收进 VM，仅在分流区块子 Composable collect；文件顶部稍后读整理改为调 VM 方法。
- **分流候选单源**：`buildInboxTriageCandidates` 并入 `InboxTriageUiState`（VM 内 combine + distinctUntilChanged + Default 调度），删除 Screen 重复 `LaunchedEffect`；判定公式逐字不变。
- **设置子页全部经 ViewModel**：新建 `RssSettingsViewModel` / `MoreSettingsViewModel` / `CloudLlmSettingsViewModel` / `ConfigImportExportViewModel`（Factory 装配）；收干 `DataCleanupScreen` / `AiCapabilitySettingsScreen` / `MyAiProfileScreen` 的 Screen 直读。
- **删除死页**（用户已书面授权）：删 `DeepSeekSettingsScreen.kt`，同步从 `SettingsCardRowConventionTest` 清单移除。
- **版本 1.4.8.09**：`versionName` / `versionCode 14809`；迁移 manifest 记 `14809 noStorageChanges`；`V14808` 钉点历史化，新建 `V14809` 钉点。
- **README / UPGRADE 刷新**：新增 `{#upgrade-14809}` 章节，覆盖本波全部主题（mem-083）。
- **编译门禁**：`assembleDebug` + `assembleRelease` error/warning 清零（串行，mem-151）。

**明确不做**：不拆 `HomeViewModel` 成多 VM；不动推理 Coordinator / 预热 / 滚动保护窗；不降玻璃/动效；不改 chip 冻结边距；不动 NPU 设置文案（mem-209）。

## Capabilities

### New Capabilities

- `home-feed-subscription-scoping`：首页 UI 订阅边界——Screen 只订 VM 切片；速览/稍后读按 link 或子组订阅；分流候选单源在 VM。
- `settings-viewmodel-boundary`：设置子页 ViewModel 边界——各设置 Screen 只订本页 VM；Screen 禁止直读 `AppContainer`（进程门控豁免清单除外）。

### Modified Capabilities

- `app-architecture-snapshot`：扩展「Screen 禁直读 AppContainer」从 MyAiProfile 单页推广到全部设置子页 + 首页；新增豁免清单（进程门控）。
- `config-import-export`：导入/导出依赖装配从 Screen 直读 `AppContainer` 改为 `ConfigImportExportViewModel` + Factory 注入（不改变导入/导出行为本身）。
- `version-aware-data-migration`：新增 14809 相邻版本 `noStorageChanges` 声明。

## Impact

- **代码**：`HomeScreen.kt`、`HomeViewModel.kt`、`HomeViewModelDependencies.kt`、`ArticleInsightDataStore`（用法侧）、各设置 Screen、新建 4 个设置 VM、`SettingsCardRowConventionTest`、版本/迁移/钉点文件。
- **API**：无对外 API 变化；无存储格式变化（`noStorageChanges`）。
- **依赖**：无新增库。
- **系统**：`AppContainer` 仍为装配根；推理/预热/滚动保护不动。

## 项目记忆合规

| mem | 本 change 如何遵守 |
|---|---|
| mem-035 per-task-state-flow | 速览改 per-link flow + `distinctUntilChanged`，不订整库 Map |
| mem-090 feed-refresh-second-cold-start | 不动 bootstrap / defer / lastLoaded 时序 |
| mem-091 triage-card-half-height-jump | 分流候选只并计算，不改占位高度 / `restoreFinished` / `usingFallback` 时序 |
| mem-013 / mem-007 / mem-094 / mem-101 | 不动 flush / 稳定窗 / warmedSnapshot / 保护窗 |
| mem-138 / mem-216 / mem-217 | 不动推理调度与 AI 搜索并行路径 |
| mem-189 provide-unified-list-scroll | 设置子页滚动仍走统一入口 |
| mem-182 regression-guard-needs-memory | 新增源码守卫对应既有「Screen 禁直读」架构决策（本 proposal 即 spec-drift 依据） |
| mem-151 no-parallel-kotlin-compile | debug/release 串行编译 |
| mem-176 four-pillar-version-gate | 本波非岛/HDR/Live 版本；bump 已获用户明示 |
| mem-056 / mem-038 / mem-057 | 改行为同步改单测；测试数据对齐业务现实 |
| mem-083 upgrade-full-session-summary | UPGRADE/README 覆盖本波全部主题 |
| mem-047 rules-not-verbal-promise | 「Screen 禁直读」落成源码守卫测试，非口头 |
| mem-042 no-rollback | 不擅自 restore / 对照 HEAD |
| mem-181 memory-conflict-ask-user | 本波未发现与既有 mem 矛盾 |
| mem-209 npu-settings-vocab-keep | 不动设置页 NPU 文案 |

## STOP_2 遗留问题处置（must-fix-before-propose）

1. **设置子页 VM 作用域**：各设置子页 VM 用 **Activity 级**（`viewModel()` 挂在宿主 Activity/NavBackStack 上），横屏切换子页不丢未保存输入；详见 design。
2. **导入/导出中途退出**：`ConfigImportExportViewModel` 持有 `appScope` + 前台 Service 引用（经 deps 注入），导入/导出任务不随子页 VM 销毁；Screen 只订进度 Flow。
3. **速览同 link 去重**：`observe(link).distinctUntilChanged()` 幂等，搜索态与列表态同 link 各自订阅无害（只读，不双写）。
4. **分流候选时序核对**：VM 内 `combine(feedItems, readLinks, triageDoneLinks)` 与 Screen 现 `LaunchedEffect` 同源同序；用黄金样本单测 + 现有 `InboxReadLaterMergeTest` / `InboxTriageCollapsedHeightTest` 锁占位高度与 restore。
5. **「Screen 禁直读」豁免清单**：仅进程门控类——`setUiPerformanceProtected`、`appResumedFlow`、`ensureEmbeddingLoaded`（壳层/导航层调用，非页面数据订阅）；守卫测试按此白名单。
