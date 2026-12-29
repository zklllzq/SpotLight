# Apply evidence — v14807-data-upgrade-podcast-experience

## Task 1.3 过时源码守卫

**mem 自检**：mem-204（删随包装 NPU 开关）、mem-211/212（DCS 文档/sidecar 能力保留）、mem-042（只改测试、不对照 HEAD 还原产品代码）。

### RED

- 状态：失败（旧断言，非 typo）
- 命令：`./gradlew :app:testReleaseUnitTest --tests V14803VersionPinGuardTest --tests V14805VersionPinGuardTest --tests V14716NpuLiteCleanupGuardTest`
- 关键输出：`9 tests completed, 3 failed`
  - `V14803VersionPinGuardTest.versionNameAndCode_14803`：当前包已是 1.4.8.06，仍要求 `versionName = "1.4.8.03"`
  - `V14805VersionPinGuardTest.versionNameAndCode_14805`：仍要求 `versionName = "1.4.8.05"`
  - `V14716NpuLiteCleanupGuardTest.cmakeDoesNotCopyNpuRuntime`：仍要求 `LIGHTSPOT_PACK_NPU_RUNTIME` 开关存在（与 mem-204 相反）

### GREEN

- 状态：通过
- 命令：同上三类 + `V14801VersionPinGuardTest`
- 关键输出：`BUILD SUCCESSFUL in 4s`；XML `failures="0"`
  - V14803：4 tests
  - V14805：4 tests
  - V14716：7 tests
  - V14801：1 test
- 产品代码未改。V14803/V14805 改为锁 UPGRADE 历史章节与对应 capability/sidecar；V14716 改为断言随包 NPU 开关与复制块不存在。

### BUILD

- 状态：通过（本 task 范围即上述 release unit tests）
- 命令：同 GREEN
- 关键输出：`BUILD SUCCESSFUL`，exit 0

## Task 1.2 改前行为/性能基线

**mem 自检**：mem-043（debug 包名 `com.xmankevin.lightspot.debug`）、mem-076（采卡顿时不关玻璃）、mem-035/189（列表重组只记观察，不改订阅）、mem-107（不改播客 LazyListState）、mem-151（本轮未开第二 Kotlin compile）、mem-042（未改 SharedPreferences / 未对照 HEAD 还原）。

**设备**：OPPO PMA120，序列号 `3B164D00Z7M00000`，Android 17，电量 70%，电池温度 39.1℃。已装 debug `1.4.8.06-debug`（`versionCode=14806`，`lastUpdateTime=2026-09-01 00:11:35`）与 release `1.4.8.06`（`lastUpdateTime=2026-09-01 00:56:29`）。本轮测量只冷启动 **debug**，**没有** `installDebug`、**没有**改 `last_version_code`。

原始落盘（macOS）：

- `~/Desktop/adb-logs/v14807-baseline-1.2-historical.log`（`-d -b all`）
- `~/Desktop/adb-logs/v14807-baseline-1.2-live.log`（实时 `-b all`）
- gfxinfo / meminfo / media_session / uidump 同目录 `v14807-baseline-1.2-*`

### 代码侧：升级进度阶梯（`UpgradeMigrationManager`）

相邻升级可见百分比**不是**按真实工作量从 0 连续增长，而是写死阶梯：

| 阶段文案 | 写死进度 |
|---|---|
| 准备中 | 0 |
| 迁移缓存 | 10 |
| 升级数据 | 50 |
| 初始化播客与语音 | 60 |
| 准备正文块 | 70 |
| 升级日程卡片 | 78 |
| 升级 SVG 插图 | 80 |
| 整理译文存储 | 82 |
| 刷新展示文案 | 84 |
| 不感兴趣向量副本 | 86 |
| 建立搜索索引 | 88（快速路径也会直接跳到 88） |
| 即将完成 | 90 |
| 完成 | 100 |

首个可见百分比常落在 78–88，与「从 0 按本次工作量走」不符。

### 真机：升级首个可见百分比

- debug `app_version.last_version_code=14806`，`upgrade_migration.last_version_code=14806`，`dcs_formatter_v2_refreshed=true`
- 13:57:37 冷启动 `am start` MainActivity；live log **没有** `UpgradeMigration` / 「准备中⋯」/ 升级进度壳
- 结论：这台机已经迁完当前 14806，**不改数据就拍不到**相邻升级第一帧百分比。本项仍以代码阶梯为可复现依据；要录像需用户授权把 `last_version_code` 调低（会动这台机的升级状态）

### 真机：播客播放 / 暂停 / 切歌

| 动作 | MediaSession | 卡片文案 |
|---|---|---|
| 未播 | `NONE` position=0 | 可见卡均为 `00:00` +「播放」 |
| 播第一首约 6s | `PLAYING` position=5156，标题「收菜鸟，放速卖通：蒋凡重划阿里电商版图」 | 当前卡 `00:05` +「暂停」；邻卡仍 `00:00` +「播放」 |
| 暂停 | `PAUSED` position=**17985（未清零）** | 可见卡全部回到 `00:00` +「播放」（界面进度与 session 不一致） |
| 切第二首约 5s | `PLAYING` position=2436，`active item id=1`，标题换成 ChatGPT/Meta 那条 | 当前卡走秒；其它卡 `00:00` |

字幕：卡片层 dump 没有「字幕」控件，本轮未进全屏，字幕高亮未采到。

### 真机：列表卡顿与重组

- 资讯列表（冷启动后立刻纵滑 5 次）：`Total frames=238`，Janky **79 (33.19%)**，50/90/95th = 18/61/73ms，Missed Vsync=52
- 播客列表（已热、切 Tab 后纵滑 4 次）：`Total frames=461`，Janky **3 (0.65%)**，50/90/95th = 12/14/15ms，Missed Vsync=0
- `PodcastScrollPerf`：进入播客页 `recompose#1/#2`；点播放前 `recompose#3`（`playing=false` 但已有 `currentId`，`posMs=0`）。之后播放约 20s **没有** `#4` 及以上，说明整页没有跟着 400ms 进度 tick 重组；滚动只有 `listScroll idx=` 日志

### 真机：单主音轨 CPU / PSS / underrun

- 冷启动闲置（未播）：TOTAL PSS **696598 KB**，Graphics **179017**，Native Heap **168472**
- 播放中：TOTAL PSS **795045 KB**，Graphics **207605**，Native Heap **224644**；`top` **28.5% CPU**
- `media.audio_flinger` 进程行：`numTracks=1 writeErrors=0 underruns=8 overruns=139`（进程累计，含本次播放约 27s `Track` actual_seconds）

### 真机项状态

- 已采：播放/暂停/切歌、列表卡顿、重组计数、CPU/PSS/underrun、机型与温度
- 未采：相邻升级第一帧百分比录像（需改 `last_version_code`）、全屏字幕高亮

## Task 1.4 lintDebug

## Task 1.4 lintDebug

**mem 自检**：mem-076/087（不拆 Backdrop/形变/tint-only）、mem-115（HDR 门控不改已验收行为）、mem-151（lint 与单测串行）、用户决策 `switch-to-windowinfo`（按压行程改用窗口实际尺寸）。

### 改法摘要

- Gradle Wrapper 9.5.0 → 9.7.1（用户授权），AGP 仍 9.3.1；`V14718ToolchainPinGuardTest` 锁 `gradle-9.7.1-bin.zip`
- NewApi / composition 读 StateFlow / Autoboxing / 顶栏滚动观察等向前修，不改 HDR/Live/Backdrop/Slider 手感
- ModifierParameter：把 `modifier` 调到第一个可选参数；双 Modifier 槽位仅函数级 `@Suppress("ModifierParameter")`（非 baseline、非全局禁用）
- 按压行程屏幕尺寸：按用户选择把 `rememberUnifiedInteractiveChromeScreenSizePx` 改为 `LocalWindowInfo.current.containerSize`

### GREEN

- 状态：通过
- 命令：`./gradlew :app:lintDebug`
- 关键输出：`BUILD SUCCESSFUL in 1m 19s`；`app/build/reports/lint-results-debug.txt` 为 `No issues found.`（0 error / 0 warning / 0 hint）

### BUILD

- 状态：通过
- 命令：`./gradlew :app:testReleaseUnitTest --tests AnrNoDegradeVisualMotionRegressionTest --tests LiquidGlassBlurBackendAnrRegressionTest --tests InteractiveChromePressBlurNoTintOnlyRegressionTest --tests UnifiedTagPressTransformRegressionTest --tests HdrGlSurfaceSafetyTest --tests HdrSurfaceSafeOverscrollTest --tests HdrGlowReleaseDeferRegressionTest`
- 关键输出：`BUILD SUCCESSFUL in 37s`；XML `failures="0"` `errors="0"`（10+9+4+5+4+5+2 = 39 tests）

## Task 2.1 / 2.2 版本窗口 registry

**mem 自检**：mem-042（不对照 HEAD 还原）；本段只新增 `core/migration`，未删 `UpgradeMigrationManager`（2.6 才切）。

### RED（2.1）

- 状态：失败（缺实现，非 typo）
- 命令：`./gradlew :app:testReleaseUnitTest --tests com.xmankevin.lightspot.core.migration.MigrationRegistryVersionWindowTest`
- 关键输出：`:app:compileReleaseUnitTestKotlin FAILED`；`Unresolved reference 'MigrationRegistry'` / `MigrationWindowKind` / `MigrationReleaseDeclaration`

### GREEN（2.2）

- 状态：通过
- 命令：同上
- 关键输出：`BUILD SUCCESSFUL in 3s`；XML `tests="11"` `failures="0"` `errors="0"`
- 产物：`app/src/main/java/com/xmankevin/lightspot/core/migration/MigrationRegistry.kt`

## Task 2.3 启动门闩 `MigrationStateBootstrap`

**mem 自检**：mem-042（不对照 HEAD 还原）；mem-090（未改 Feed 冷启动旧快照优先）；mem-211（新装只探 `lightspot.db` 与 `feed_cache` 是否存在，不扫空库/译文分片）；mem-151（未并行第二 Kotlin compile）。未实现 2.4 双代 store、未删 `UpgradeMigrationManager`、未 bump 版本。

### RED

- 状态：失败（缺实现，非 typo）
- 命令：`./gradlew :app:testReleaseUnitTest --tests com.xmankevin.lightspot.core.migration.MigrationStateBootstrapTest`
- 关键输出：`:app:compileReleaseUnitTestKotlin FAILED`；`Unresolved reference 'MigrationStateBootstrap'` / `MigrationBootstrapInputs` / `MigrationBootstrapResult`

### GREEN

- 状态：通过
- 命令：同上
- 关键输出：`BUILD SUCCESSFUL in 3s`；XML `tests="7"` `failures="0"` `errors="0"`
- 产物：`app/src/main/java/com/xmankevin/lightspot/core/migration/MigrationStateBootstrap.kt`
- `AppContainer.init`：保留 GGUF 对 `app_version.last_version_code` 的**读**；删除启动即 `putInt("last_version_code")`；在 `feedCacheStore =` 之前 `runFromContext`；`commit()==false` 记 `PersistFailed` 且不写旧键
- catalog 探针（完整清单属 3.1）：`lightspot.db` 或 `files/datastore/feed_cache.preferences_pb` 非空即视为有遗留数据

### BUILD

- 状态：通过
- 命令：同 GREEN
- 关键输出：`BUILD SUCCESSFUL`，exit 0

## Task 3.2 Room / 整包 → 分片纯转换

**mem 自检**：mem-042（未对照 HEAD 还原）；mem-151（单测与 assemble 串行）。

### GREEN

- 状态：通过
- 产物：`LegacyTranslationConversion`；`FeedCacheDataStore.importRoomTranslationsKeepingSource` / `importLegacyIntegralTranslationsKeepingKeys` 在校验前不删源；`deleteLegacyRoomDatabaseAfterValidation` / `clearLegacyIntegralKeysAfterValidation` 仅引擎 cleanup 调用
- 命令：`./gradlew :app:testReleaseUnitTest --tests com.xmankevin.lightspot.core.migration.LegacyTranslationConversionTest --tests com.xmankevin.lightspot.core.migration.ImplicitMigrationEntryGuardTest`
- 关键输出：XML `LegacyTranslationConversionTest` tests=3 failures=0；`ImplicitMigrationEntryGuardTest` tests=1 failures=0；`ColdStartMigrationGateTest` 断言 `AppContainer` 不含 `migrateFromRoomDatabaseIfPresent()`

## Task 3.3 正文块 / 日程卡 / SVG 断点续跑

**mem 自检**：mem-042；未恢复 Worker `runUntilComplete` / `schedule`。

### GREEN

- 状态：通过
- 产物：`ArticleContentConversion`；三类 step 共用 `ArticleBatchCheckpoint`（批 80）；引擎对 `done=false` 循环 execute；Worker 仅 `isComplete` + `clearScheduleResidue`
- 命令：`./gradlew :app:testReleaseUnitTest --tests com.xmankevin.lightspot.core.migration.ArticleBatchMigrationResumeTest --tests com.xmankevin.lightspot.core.migration.ArticleBatchCheckpointTest`
- 关键输出：`ArticleBatchMigrationResumeTest` tests=3 failures=0（articleBlocks / eventCards / svgImages 注入失败后续跑）；`ArticleBatchCheckpointTest` tests=2 failures=0

## Task 3.4 Podcast / Inference / OnDevice LLM / MNN 单入口

### GREEN

- 状态：通过
- 产物：manifest 含 `podcast_settings_v14807` / `inference_history_v14807` / `ondevice_llm_store_v14807` / `mnn_cache_v14807`；MNN execute 只拷贝，validate 后 cleanup 删 cacheDir 源
- 命令：`./gradlew :app:testReleaseUnitTest --tests com.xmankevin.lightspot.core.migration.ImplicitMigrationEntryGuardTest`
- 关键输出：tests=1 failures=0；`AppContainer` 不含 `normalizePodcastTtsToSystemOnly()` / `migrateAndPruneExecutionDetailCache()` / `applyEngineOwnedMigrations()`

## Task 3.8 黄金夹具恢复矩阵

### GREEN

- 状态：通过
- 产物：`app/src/test/resources/legacy-fixtures/recovery-matrix.json` + `payloads/*.txt`；`GoldenFixtureRecoveryMatrixTest`
- 命令：`./gradlew :app:testReleaseUnitTest --tests com.xmankevin.lightspot.core.migration.GoldenFixtureRecoveryMatrixTest`
- 关键输出：XML tests=1 failures=0；catalog-index 全部 fixture 名与矩阵 keys 一致；重复读取哈希与 mtime 不变

## Task 4.2 BootstrapStores / 依赖无环拆包

### GREEN

- 状态：通过
- 产物：`core/startup/bootstrap/BootstrapStores.kt`、`migrationdeps/MigrationDependencies.kt`、`deferred/DeferredRuntime.kt`（持有 `StartupReadyToken`）；`StartupGate.markReady()` 幂等；`LightSpotApp` / `PodcastPlaybackService` `awaitReady`；`startDeferredRuntime(token)`
- 命令：`./gradlew :app:testReleaseUnitTest --tests com.xmankevin.lightspot.core.migration.StartupOwnershipAuditTest --tests com.xmankevin.lightspot.core.migration.ColdStartMigrationGateTest`
- 关键输出：`StartupOwnershipAuditTest` tests=2 failures=0；`ColdStartMigrationGateTest` tests=3 failures=0

## Task 4.7 / 10.4 assembleDebug

**mem 自检**：mem-151（本轮未并行第二个 Kotlin compile）；mem-043（debug 包名 `com.xmankevin.lightspot.debug`）。

### BUILD

- 状态：通过
- 命令：`./gradlew :app:assembleDebug`
- 退出码：0
- 关键输出：`BUILD SUCCESSFUL in 43s`；`44 actionable tasks: 38 executed, 6 up-to-date`
- APK：`/Users/kevincheung/Desktop/Cursor/LightSpot/app/build/outputs/apk/debug/app-debug.apk`（约 158M，mtime 2026-09-01 15:08:29）
- `output-metadata.json`：`applicationId=com.xmankevin.lightspot.debug`，`versionCode=14807`，`versionName=1.4.8.07-debug`

## Task 10.1 迁移 / 启动 / 播客 / 音频串行回归

### BUILD

- 状态：通过
- 命令：`./gradlew :app:testReleaseUnitTest --tests 'com.xmankevin.lightspot.core.migration.*' --tests 'com.xmankevin.lightspot.core.diagnostics.BoundedDiagnosticLogTest' --tests 'com.xmankevin.lightspot.core.startup.*' --tests 'com.xmankevin.lightspot.data.podcast.*' --tests 'com.xmankevin.lightspot.util.AudioEncoderTest' --tests 'com.xmankevin.lightspot.util.PodcastIntroBedTest' --tests 'com.xmankevin.lightspot.util.PodcastIntroBedRawResourceTest' --tests 'com.xmankevin.lightspot.util.PodcastAudioAssetsTest' --tests 'com.xmankevin.lightspot.data.prefs.PodcastBgmSettingsTest' --tests 'com.xmankevin.lightspot.ui.screens.startup.ColdStartAccessibilityPolicyTest'`
- 退出码：0；`BUILD SUCCESSFUL in 4s`
- 关键输出：上述包 XML 合计 **144 tests, failures=0, errors=0, skipped=0**（随后 `ArticleBatchMigrationResumeTest` 扩为 3 用例再跑，该类 tests=3 failures=0）

## Task 10.2 设置行 / 冷启动守卫 / DCS / 配置导入导出

### BUILD

- 状态：通过
- 命令：串行 `SettingsCardRowConventionTest`、`ColdStartTabAndFeedCardGuardTest`、`DcsMigrationNoOpWriteTest`、`ConfigExportImportPodcastBgmTest`、`ConfigExportImportPodcastCrossfadeTest`、`ConfigExportImportV2RoundTripTest`
- 退出码：0
- XML：10 + 11 + 3 + 3 + 3 + 2 = **32 tests, failures=0**

## Task 10.3 ANR / 液态玻璃四件套

**mem 自检**：mem-076（未为启动/列表关 Backdrop、blur、形变或回弹）。

### BUILD

- 状态：通过
- 命令：`./gradlew :app:testReleaseUnitTest --tests AnrNoDegradeVisualMotionRegressionTest --tests LiquidGlassBlurBackendAnrRegressionTest --tests InteractiveChromePressBlurNoTintOnlyRegressionTest --tests UnifiedTagPressTransformRegressionTest`
- 退出码：0
- XML：10 + 9 + 4 + 5 = **28 tests, failures=0**

## Task 10.5 有界结构化事件信封

### GREEN

- 状态：通过
- 产物：`core/diagnostics/StructuredDiagnostics.kt`（容量 256、脱敏、`runCatching` 吞写失败）；引擎与 `PodcastPlaybackEngine.start()` 发事件
- 命令：`./gradlew :app:testReleaseUnitTest --tests com.xmankevin.lightspot.core.diagnostics.BoundedDiagnosticLogTest`
- 关键输出：XML tests=2 failures=0（滚动容量、runId/mediaId 摘要、写失败不抛）

## Task 4.8 / 1.2 / 4.4 / 9.4 / 10.6 / 11.x 真机项

- **4.8 单测**：`ColdStartAccessibilityPolicyTest` tests=2 failures=0（阶段变化才 live 播报、进度条 contentDescription、48dp 动作区常量）。**真机 TalkBack / 200% 字体 / 旋转 / 切主题 QA 未做**（`adb devices` 空）。
- **1.2**：改前基线部分已写入上文；相邻升级第一帧百分比仍需改机上 `last_version_code`，本轮无设备。
- **4.4 / 9.4 / 10.6 / 11.1–11.4**：本轮 `adb devices` 无已连接设备，未 `installDebug`、未手工验收、未 30 分钟性能门禁、未扬声器/耳机试听。
- **12.3**：上列真机项未过，不得标记 1.4.8.07 完成。

## Task 3.2 Room / 整包 → 分片纯转换

**mem 自检**：mem-042（未对照 HEAD 还原）；mem-151（单测与 assemble 串行）。

### GREEN

- 状态：通过
- 产物：`LegacyTranslationConversion`；`FeedCacheDataStore.importRoomTranslationsKeepingSource` / `importLegacyIntegralTranslationsKeepingKeys` 在校验前不删源；`deleteLegacyRoomDatabaseAfterValidation` / `clearLegacyIntegralKeysAfterValidation` 仅引擎 cleanup 调用
- 命令：`./gradlew :app:testReleaseUnitTest --tests com.xmankevin.lightspot.core.migration.LegacyTranslationConversionTest --tests com.xmankevin.lightspot.core.migration.ImplicitMigrationEntryGuardTest`
- 关键输出：XML `LegacyTranslationConversionTest` tests=3 failures=0；`ImplicitMigrationEntryGuardTest` tests=1 failures=0；`ColdStartMigrationGateTest` 断言 `AppContainer` 不含 `migrateFromRoomDatabaseIfPresent()`

## Task 3.3 正文块 / 日程卡 / SVG 断点续跑

**mem 自检**：mem-042；未恢复 Worker `runUntilComplete` / `schedule`。

### GREEN

- 状态：通过
- 产物：`ArticleContentConversion`；三类 step 共用 `ArticleBatchCheckpoint`（批 80）；引擎对 `done=false` 循环 execute；Worker 仅 `isComplete` + `clearScheduleResidue`
- 命令：`./gradlew :app:testReleaseUnitTest --tests com.xmankevin.lightspot.core.migration.ArticleBatchMigrationResumeTest --tests com.xmankevin.lightspot.core.migration.ArticleBatchCheckpointTest`
- 关键输出：`ArticleBatchMigrationResumeTest` tests=3 failures=0（articleBlocks / eventCards / svgImages 注入失败后续跑）；`ArticleBatchCheckpointTest` tests=2 failures=0

## Task 3.4 Podcast / Inference / OnDevice LLM / MNN 单入口

### GREEN

- 状态：通过
- 产物：manifest 含 `podcast_settings_v14807` / `inference_history_v14807` / `ondevice_llm_store_v14807` / `mnn_cache_v14807`；MNN execute 只拷贝，validate 后 cleanup 删 cacheDir 源
- 命令：`./gradlew :app:testReleaseUnitTest --tests com.xmankevin.lightspot.core.migration.ImplicitMigrationEntryGuardTest`
- 关键输出：tests=1 failures=0；`AppContainer` 不含 `normalizePodcastTtsToSystemOnly()` / `migrateAndPruneExecutionDetailCache()` / `applyEngineOwnedMigrations()`

## Task 3.8 黄金夹具恢复矩阵

### GREEN

- 状态：通过
- 产物：`app/src/test/resources/legacy-fixtures/recovery-matrix.json` + `payloads/*.txt`；`GoldenFixtureRecoveryMatrixTest`
- 命令：`./gradlew :app:testReleaseUnitTest --tests com.xmankevin.lightspot.core.migration.GoldenFixtureRecoveryMatrixTest`
- 关键输出：XML tests=1 failures=0；catalog-index 全部 fixture 名与矩阵 keys 一致；重复读取哈希与 mtime 不变

## Task 4.2 BootstrapStores / 依赖无环拆包

### GREEN

- 状态：通过
- 产物：`core/startup/bootstrap/BootstrapStores.kt`、`migrationdeps/MigrationDependencies.kt`、`deferred/DeferredRuntime.kt`（持有 `StartupReadyToken`）；`StartupGate.markReady()` 幂等；`LightSpotApp` / `PodcastPlaybackService` `awaitReady`；`startDeferredRuntime(token)`
- 命令：`./gradlew :app:testReleaseUnitTest --tests com.xmankevin.lightspot.core.migration.StartupOwnershipAuditTest --tests com.xmankevin.lightspot.core.migration.ColdStartMigrationGateTest`
- 关键输出：`StartupOwnershipAuditTest` tests=2 failures=0；`ColdStartMigrationGateTest` tests=3 failures=0

## Task 4.7 / 10.4 assembleDebug

**mem 自检**：mem-151（本轮未并行第二个 Kotlin compile）；mem-043（debug 包名 `com.xmankevin.lightspot.debug`）。

### BUILD

- 状态：通过
- 命令：`./gradlew :app:assembleDebug`
- 退出码：0
- 关键输出：`BUILD SUCCESSFUL in 43s`；`44 actionable tasks: 38 executed, 6 up-to-date`
- APK：`/Users/kevincheung/Desktop/Cursor/LightSpot/app/build/outputs/apk/debug/app-debug.apk`（约 158M，mtime 2026-09-01 15:08:29）
- `output-metadata.json`：`applicationId=com.xmankevin.lightspot.debug`，`versionCode=14807`，`versionName=1.4.8.07-debug`

## Task 10.1 迁移 / 启动 / 播客 / 音频串行回归

### BUILD

- 状态：通过
- 命令：`./gradlew :app:testReleaseUnitTest --tests 'com.xmankevin.lightspot.core.migration.*' --tests 'com.xmankevin.lightspot.core.diagnostics.BoundedDiagnosticLogTest' --tests 'com.xmankevin.lightspot.core.startup.*' --tests 'com.xmankevin.lightspot.data.podcast.*' --tests 'com.xmankevin.lightspot.util.AudioEncoderTest' --tests 'com.xmankevin.lightspot.util.PodcastIntroBedTest' --tests 'com.xmankevin.lightspot.util.PodcastIntroBedRawResourceTest' --tests 'com.xmankevin.lightspot.util.PodcastAudioAssetsTest' --tests 'com.xmankevin.lightspot.data.prefs.PodcastBgmSettingsTest' --tests 'com.xmankevin.lightspot.ui.screens.startup.ColdStartAccessibilityPolicyTest'`
- 退出码：0；`BUILD SUCCESSFUL in 4s`
- 关键输出：上述包 XML 合计 **144 tests, failures=0, errors=0, skipped=0**（随后 `ArticleBatchMigrationResumeTest` 扩为 3 用例再跑，该类 tests=3 failures=0）

## Task 10.2 设置行 / 冷启动守卫 / DCS / 配置导入导出

### BUILD

- 状态：通过
- 命令：串行 `SettingsCardRowConventionTest`、`ColdStartTabAndFeedCardGuardTest`、`DcsMigrationNoOpWriteTest`、`ConfigExportImportPodcastBgmTest`、`ConfigExportImportPodcastCrossfadeTest`、`ConfigExportImportV2RoundTripTest`
- 退出码：0
- XML：10 + 11 + 3 + 3 + 3 + 2 = **32 tests, failures=0**

## Task 10.3 ANR / 液态玻璃四件套

**mem 自检**：mem-076（未为启动/列表关 Backdrop、blur、形变或回弹）。

### BUILD

- 状态：通过
- 命令：`./gradlew :app:testReleaseUnitTest --tests AnrNoDegradeVisualMotionRegressionTest --tests LiquidGlassBlurBackendAnrRegressionTest --tests InteractiveChromePressBlurNoTintOnlyRegressionTest --tests UnifiedTagPressTransformRegressionTest`
- 退出码：0
- XML：10 + 9 + 4 + 5 = **28 tests, failures=0**

## Task 10.5 有界结构化事件信封

### GREEN

- 状态：通过
- 产物：`core/diagnostics/StructuredDiagnostics.kt`（容量 256、脱敏、`runCatching` 吞写失败）；引擎与 `PodcastPlaybackEngine.start()` 发事件
- 命令：`./gradlew :app:testReleaseUnitTest --tests com.xmankevin.lightspot.core.diagnostics.BoundedDiagnosticLogTest`
- 关键输出：XML tests=2 failures=0（滚动容量、runId/mediaId 摘要、写失败不抛）

## Task 4.8 / 1.2 / 4.4 / 9.4 / 10.6 / 11.x 真机项

- **4.8 单测**：`ColdStartAccessibilityPolicyTest` tests=2 failures=0（阶段变化才 live 播报、进度条 contentDescription、48dp 动作区常量）。**真机 TalkBack / 200% 字体 / 旋转 / 切主题 QA 未做**（`adb devices` 空）。
- **1.2**：改前基线部分已写入上文；相邻升级第一帧百分比仍需改机上 `last_version_code`，本轮无设备。
- **4.4 / 9.4 / 10.6 / 11.1–11.4**：本轮 `adb devices` 无已连接设备，未 `installDebug`、未手工验收、未 30 分钟性能门禁、未扬声器/耳机试听。
- **12.3**：上列真机项未过，不得标记 1.4.8.07 完成。


## Task 11.1 安装 debug 主应用

**mem 自检**：mem-043（只装 `com.xmankevin.lightspot.debug`）；未装 androidTest；mem-151（install 未并行第二 Kotlin compile）。

- 设备：OPPO PMA120，序列号 `3B164D00Z7M00000`，`product:PMA120`
- 命令 1：`./gradlew :app:installDebug` → 退出码 0，`BUILD SUCCESSFUL in 7s`
- 命令 2：`adb install -r app/build/outputs/apk/debug/app-debug.apk`
- **adb 输出**：`Performing Streamed Install` / `Success`
- `dumpsys package com.xmankevin.lightspot.debug`：
  - `versionCode=14807`
  - `versionName=1.4.8.07-debug`
  - `lastUpdateTime=2026-09-01 15:16:32`
- `pm path`：`package:/data/app/~~fzv9e8QZmRMlx0QuTOnJpQ==/com.xmankevin.lightspot.debug-hUvW3bgoud6e2eRjeQ2JdA==/base.apk`
- 未安装 androidTest APK

## Task 4.4 / 4.8 冷启动实现补全（代码；真机 QA 仍未勾）

**mem 自检**：mem-076（启动壳仍无 Backdrop/形变降级）；mem-042（未对照 HEAD 还原）。

### GREEN

- 状态：代码通过；task 4.4/4.8 因缺逐帧录像与 TalkBack 真机 QA **不勾**
- 缺口补齐：
  - 检查阶段不展示升级进度条；仅 Running/Validating/Cleaning/失败显示「已处理 X / 总量 Y」
  - `LaunchedEffect(retryTick)` 不再提前拆系统 Splash；升级 chrome 首帧或首页 `onFirstFrameReady` 才拆
  - 百分比文案 `clearAndSetSemantics`；进度条聚焦才读百分比；阶段变化才 live 播报
  - 失败焦点到错误摘要；退出在左、重试在右；减少动画时用静态进度条
- 命令：`./gradlew :app:testReleaseUnitTest --tests ColdStartAccessibilityPolicyTest --tests ColdStartMigrationGateTest --tests StartupOwnershipAuditTest --tests ColdStartTabAndFeedCardGuardTest --tests MigrationProgressMonotonicTest`
- XML：2+4+2+11+4 tests，failures=0

## 进 Phase 5 前规格缺口接线（代码；未装包、未真机测）

**mem 自检**：mem-042（未对照 HEAD 还原）；mem-151（未并行第二 Kotlin compile）；未 `installDebug`。

先前把探针/游标测绿但没接到真正 step/引擎/生命周期。本轮接到生产路径：

1. **DCS**：`dcs_sidecars_v14807` inspect 走 `DcsDirtyProbe` + `sidecarNeedsPersist`；execute 只 `persistFromFeedItem`/脏文章 sidecar，不再 `persistAll`。
2. **Packed**：inspect 走 `SqliteVectorStore.packedNeedsRebuildForUpgrade()` → `PackedIndexValidity`；有效则跳过重建。
3. **清理**：Room/MNN 源先 `MigrationQuarantine` 同盘隔离；`commitTerminal` 成功后 `gcAfterCommit` + `onTerminalGc`。
4. **StartupGate**：`LightSpotApp` ON_START/ON_STOP 与 MainActivity onResume 业务调度 `awaitReady()` 后再跑。
5. **STALL**：`writerStopped` 即 `failStall`；MainActivity 用 `result.writerReleased`，禁止硬编 `true`。
6. **播放诊断**：旧 transition/BGM preview 拒绝写 `late_transition_rejected`（旧/当前 id + errorClass），不写正文/字幕。

### BUILD

- 命令：`./gradlew :app:testReleaseUnitTest --tests DcsMigrationNoOpWriteTest --tests PackedIndexSkipWhenValidTest --tests MigrationCleanupOrderingTest --tests ColdStartMigrationFailurePolicyTest --tests ColdStartMigrationGateTest --tests StartupOwnershipAuditTest --tests PodcastPlaybackTransitionPolicyTest --tests UpgradeMigrationDcsGuardTest --tests MigrationSingleFlightTest --tests ArticleBatchMigrationResumeTest`
- 结果：`BUILD SUCCESSFUL`，上列 XML `failures="0"`

空间预检已接到工厂：`availableBytes = filesDir.usableSpace`，`spaceBudgetBytes =` 待隔离 Room/MNN 源体积。未勾 12.3；真机 QA 项仍空。
