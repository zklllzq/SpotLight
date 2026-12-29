# Phase 5 证据 — v14810-system-fixes

## 第 1 组 LiveUpdate 与画像阶段链

- **1.1 RED**：`testReleaseUnitTest --tests InferencePhaseUpdatePolicyTest` → BUILD FAILED，`Unresolved reference 'InferencePhaseUpdatePolicy'`（功能缺失）；二次 RED：`shouldReportGenerationStart` unresolved。
- **1.1 GREEN**：同上命令 → BUILD SUCCESSFUL（策略 9 用例全绿）。
- **1.2 RED**：`InferenceBackendLabelsTest` 新 3 用例 → 编译失败（`mainLlmLoadedBackend`/`mainLlmInUse` 参数不存在）。
- **1.2 GREEN**：BUILD SUCCESSFUL（含既有 `prefersOnDeviceThenEmbedding` 回归）。
- **1.3 RED**：`InferenceLiveUpdateNotificationTest` → 14 tests, 3 failed（预向量化 title/text 重复）。
- **1.3 GREEN**：BUILD SUCCESSFUL（17 用例全绿）。
- **1.5 RED**：`LiveUpdatePermissionHelperTest` → 编译失败（`resolvePromotedGranted`/`buildPromotedSettingsIntents` 不存在）；修 Robolectric runner 后 1 断言失败（Intent 未 mock）→ 加 `@RunWith(RobolectricTestRunner)`。
- **1.5 GREEN**：BUILD SUCCESSFUL（39 用例全绿）。
- **1.4**：核查表落盘 `summaries/liveupdate-copy-audit.md`（15 项能力逐项 ✓）。
- **BUILD**：`./gradlew :app:assembleDebug` → BUILD SUCCESSFUL in 25s。

## 第 2–4 组 统一组件（圆角/沉浸/菜单）

- **2.1–2.3 RED**：`SystemDisplayCornersTest` 编译失败（组件不存在）→ 修测试导入后断言失败（面板顶角写死、弹窗 24dp）。
- **GREEN**：`SystemDisplayCornersTest` + `UnifiedPanelShapeTest` + `UnifiedDialogWidthRegressionTest` 全绿。
- **3.1 RED**：`UnifiedPanelImmersiveInsetsTest` 断言失败（无 contentWindowInsets 覆写）→ GREEN 全绿。
- **4.1/4.2 RED**：`UnifiedMenuInteractionTest` 编译失败（`shouldActivateOnRelease` 不存在）→ 修测试锚点后 GREEN 全绿。
- **BUILD**：assembleDebug BUILD SUCCESSFUL in 16s。

## 第 5 组 资讯缓存契约

- **5.1/5.5 RED**：`FeedCoverCacheContractTest` 编译失败（`notifyCoverNetworkLoadSucceeded`/`notifyRepositoryPersisted` 不存在）。
- **5.3 RED**：`ArticleBlockCachePolicyTest` 编译失败（策略类不存在）。
- **5.2/5.4 RED**：`ArticleAutoCacheForceScheduleTest` 编译失败（force 参数/纯函数不存在）。
- **GREEN**：Article*/FeedCover*/ImageCachePersistPolicy*/ArticleBlockCachePolicy 全绿（含既有回归）。
- **BUILD**：assembleDebug BUILD SUCCESSFUL in 25s。

## 第 6 组 推理详情

- **6.1/6.2 RED**：`InferenceThermalSnapshotTest` 编译失败（新字段/函数不存在）→ 守卫锚点修正（finishForegroundWork）后 GREEN。
- **6.3/6.4 RED**：`InferenceTimelineColorsTest` 守卫断言失败（统一灰/单行图例）→ GREEN 全绿。
- **BUILD**：assembleDebug BUILD SUCCESSFUL in 16s。

## 第 7 组 不感兴趣与画像

- **RED**：`NotInterestedRssSourceExclusionTest` 编译失败（cleanup 类不存在）。
- **GREEN**：全绿；既有 `subject_includesSourceAndAuthor` 按有意变更改断言（`subject_includesAuthorButNeverRssSource`）。

## 第 8 组 设置治理

- **8.1 RED**：`ExperimentalFeatureVisibilityTest` 编译失败（FeatureFlags 不存在）→ GREEN。
- **8.2 RED**：`InterfaceDisplayGroupTest` 3 断言失败（组名/调试区/DEBUG 闸）→ GREEN；`SettingsCardRowConventionTest` 锚点跟结构更新。
- **BUILD**：assembleDebug BUILD SUCCESSFUL in 23s。

## 第 9 组 架构与持久层

- 9.1/9.2：两份治理文档落盘 `docs/`。
- **9.3 RED**：`DataCleanupNotInterestedCardTest` 编译失败（clearAll 不存在）→ GREEN。
- 9.4/9.6：实现时核实——Factory runBlocking 仅预热缺失兜底（缓修，理由入治理文档）；observe(link) 即守卫锁定范式；HomeScreen 组合体本就合规（守卫全绿）。spec-drift-notes 已记录。
- **9.5 RED**：`ArticleDetailSnapshotRebuildDedupeTest` 断言失败（无在途去重）→ GREEN。
- 9.7：委派子代理清偿 ArticleScreen 13 组直读 → HomeViewModel 切片；新增 `ArticleScreenNoAppContainerGuardTest`；screens+unified 752 单测全绿。
- 9.8：逐页依赖图入治理文档 §6。

## 第 10–11 组 守卫/版本/文档

- **10.1**：规则强制守卫套件 `--rerun-tasks` 全绿（36 tasks executed）。
- **10.2**：本 change 17 个新契约测试类全绿。
- **全量单测**：`testReleaseUnitTest` 3495 tests 全绿（过程中修：NotInterestedConfirmDialogGuardTest 有意变更改断言；V14809 钉点转历史钉点 + 新增 V14810 钉点）。
- **11.1**：versionCode 14809→14810、versionName 1.4.8.09→1.4.8.10。
- **11.2**：UPGRADE 新开 1.4.8.10 块（七主题全覆盖）；README 版本行 + 四功能说明同步。

## STOP_5 双构建门禁

- `assembleDebug` + `assembleRelease`：均 BUILD SUCCESSFUL，错误 0。
- 警告：debug 1 / release 1（同一条）：`UnifiedPanel.kt:225` 抑制 m3 internal `showMotionSpec/hideMotionSpec` 的 INVISIBLE_REFERENCE 元警告（历史遗留；删除抑制即编译错误，m3 1.4.0 该 API 仍 internal；替代只有反射 hack，风险更高）→ 决策项 `stop5-d-build-risk-panel-suppress`。
- 本 change 引入的警告（LlmTaskRouter 多余安全调用）已清零。
- 备注：`--rerun-tasks` 全量重跑曾遇编译器 OOM（环境内存），增量双构建正常；非代码问题。
