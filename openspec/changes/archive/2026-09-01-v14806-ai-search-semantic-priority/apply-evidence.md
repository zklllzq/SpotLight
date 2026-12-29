# Apply 证据 · v14806-ai-search-semantic-priority

## Task 1 立刻调度

- RED：`AiSearchDispatchTest` 先锁三分支 + 禁止 `waitForGenerationIdle` + 双 running 例外
- GREEN：`resolveAiSearchDispatch` / `runImmediateWithTaskId` / 交互搜索跳过整段 idle；`canGrant` 允许 1 生成 + 1 搜索
- BUILD：`./gradlew :app:testReleaseUnitTest --tests 'com.xmankevin.lightspot.data.llm.aisearch.AiSearchDispatchTest'` → BUILD SUCCESSFUL

## Task 2 去重

- RED：`AiSearchForegroundDedupTest` 先锁生成+搜索同时 running、刷新同 id 不进两组
- GREEN：`enqueueForegroundTask` 已有同 id 丢弃；`toForegroundStructure` 去重；刷新先 `cancelTask`
- BUILD：`AiSearchForegroundDedupTest` + `ForegroundTaskExecutorLeaseTest` → BUILD SUCCESSFUL

## Task 3 加载豁免

- RED/GREEN：`AiSearchLoadPolicyTest`；`ensureEmbeddingLoaded(interactiveUserSearch=true)` 走豁免
- BUILD：同套单测绿

## Task 4 检索排序

- RED/GREEN：`AiSearchRankingTest` 标题加分不能翻盘子、解析失败下探；首屏超时不再包扩词
- BUILD：同套单测绿

## Task 5 组标签

- RED/GREEN：`AiSearchResultModeTest` + `HomeSectionsDateMapTest` 四档；首页改 `isAiSearchSectionLabel`
- BUILD：`HomeSectionsDateMapTest` 绿

## Task 6 能力管理

- RED/GREEN：`AiSearchCapabilityGateTest`；设置行 `UnifiedMenuSettingRow` 两个值
- BUILD：同套单测绿

## Task 7 Native 连续扫描

- RED/GREEN：`PackedVectorIndexTest` 插入删除后与暴力余弦一致；`SqliteVectorStore.search` 走 packed，不再 Cursor 扫
- BUILD：同套单测绿；`assembleDebug` BUILD SUCCESSFUL

## Task 8 版本

- GREEN：`app/build.gradle.kts` `1.4.8.06` / `14806`
- BUILD：`assembleDebug` BUILD SUCCESSFUL（41s）

## Task 9 文档

- README / UPGRADE 已开 1.4.8.06 块

## Task 10 视觉

- 已跳过（STOP_3 不出图）
