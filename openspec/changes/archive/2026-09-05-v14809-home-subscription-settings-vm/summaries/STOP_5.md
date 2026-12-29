# STOP_5 — 实现（全文）

- change：v14809-home-subscription-settings-vm
- 分支：feat/v14809-home-subscription-settings-vm
- 时间：2026-09-05

## 进度

12/12 任务完成。

## 完成任务

1. 首页去重订阅（VM 公开切片 + HomeScreen 改订 + 守卫）
2. 速览按条订阅（rememberArticleInsightCardFields + distinctUntilChanged）
3. 稍后读整表下沉（viewModel.readLaterEntries）
4. 分流候选单源（InboxTriageUiState.inboxAiCandidates，删 Screen LaunchedEffect）
5. 设置子页新建 VM（RssSettingsViewModel / MoreSettingsViewModel / CloudLlmSettingsViewModel / ConfigImportExportViewModel）
6. 收干 DataCleanup / AiCapability / MyAiProfile Screen 直读
7. 删死页 DeepSeekSettingsScreen + 守卫清单
8. 设置 Screen 禁直读守卫（SettingsScreenNoAppContainerGuardTest）
9. 版本 1.4.8.09 / 14809 + 迁移 noStorageChanges + 钉点（14808 历史化 + 新建 14809）
10. README 与 UPGRADE 刷新（{#upgrade-14809}）
11. 编译门禁 debug+release
12. 文档落点（docs/home-ui-subscription-and-settings-vm.md + architecture-snapshot）

## 测试

45 项全绿（0 失败 0 错误）：

| 测试 | 通过 |
|---|---|
| HomeScreenSubscriptionGuardTest | 5/5 |
| SettingsScreenNoAppContainerGuardTest | 1/1 |
| InboxReadLaterMergeTest | 12/12 |
| InboxTriageCollapsedHeightTest | 2/2 |
| HomeAiInsightBatchLifecycleTest | 6/6 |
| SettingsCardRowConventionTest | 11/11 |
| V14809VersionPinGuardTest | 2/2 |
| V14808VersionPinGuardTest | 2/2 |
| StorageReleaseManifest14807Test | 4/4 |

## 编译

- `:app:assembleDebug` BUILD SUCCESSFUL（app-debug.apk 164.6M）
- `:app:assembleRelease` BUILD SUCCESSFUL（app-release.apk 30.1M）
- error 0；warning 67（基线 68，本波净减 1；本波改动文件无新增 warning）

## manual-qa 完成度

未真机（待 Phase 6）。手验项：冷启动不闪空、分流卡高度不跳、速览生成时列表仍滑、设置各页行为一致、导入导出中途退出仍继续。

## 追加：warning 清零（用户要求）

- 修复后 debug 编译 warning：**1**（基线 68 → 1）。
- 唯一残留：`UnifiedPanel.kt:220` `INVISIBLE_REFERENCE` 抑制告警——**基线既有**（本波未引入），是 M3 internal `showMotionSpec/hideMotionSpec` 覆写的必要抑制，删除会破坏面板动效；保留。
- release 编译：error 0，warning 同样仅剩该 1 条（基线既有）。
- 本波改动文件：无新增 warning；净减 67 条。
- 全套守卫/回归测 45 项仍全绿。
