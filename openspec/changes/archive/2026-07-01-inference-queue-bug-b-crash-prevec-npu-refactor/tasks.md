## 1. Bug B — AI 速览空退后 38 秒空窗根治

- [x] 1.1 `InferenceTaskCoordinator.requeueForegroundBatchAfterEmptyWorkerAbort` 在 `stateManager.updateQueueState` 重新入队完成后，立即调用 `backgroundWorkStateNotifier?.invoke("batch-requeue-after-empty-abort")`，触发 `resumeSchedule` 恢复后台调度。 **BUILD** → **QA**

## 2. LazyColumn key 重复 crash 根治（双层防御）

- [x] 2.1 `InferenceTaskStateManager.enqueueForegroundTask` 入口守卫：taskId 已在 `runningTasks` 或 `queuedTasks` 时丢弃重复入队，记录 `Log.w("InferenceTaskStateManager", "enqueueForegroundTask: drop duplicate taskId=...")`。 **BUILD** → **QA**
- [x] 2.2 `InferenceTaskListQueueBindings.toForegroundStructure` 防御去重：`runningTaskIds` 调 `.distinct()`；`queuedTaskIds` 过滤掉已在 `runningSet` 的 taskId 后再 `.distinct()`。 **BUILD** → **QA**

## 3. 预向量化 NPU 争用判定单一来源重构

- [x] 3.1 `PreVecWorkBlockers` 接管 `embeddingTouchesNpu`：`@Volatile var embeddingTouchesNpu: Boolean = true`（private set），新增 `suspend fun refreshEmbeddingTouchesNpu(dataStore: OnDeviceLlmDataStore)` 从 `EmbeddingBackendPolicy.resolve` 解析。 **BUILD** → **QA**
- [x] 3.2 `PreVecWorkBlockers.isBlockedByMainLlmModelLoad()` 作为 NPU 争用判定单一来源（`AppContainer.isMainLlmModelLoadActive() && embeddingTouchesNpu`）；`isBlockedByOnDeviceWork` 内部改调 `isBlockedByMainLlmModelLoad()`。 **BUILD** → **QA**
- [x] 3.3 `AppContainer` 删除 `preVecEmbeddingTouchesNpu` 字段和 `refreshPreVecEmbeddingTouchesNpu()` 方法；`setMainLlmModelLoadActive` 改调 `PreVecWorkBlockers.isBlockedByMainLlmModelLoad()`；`embeddingBackendMode.collect` 改调 `PreVecWorkBlockers.refreshEmbeddingTouchesNpu(onDeviceLlmDataStore)`；删除未用 import。 **BUILD** → **QA**
- [x] 3.4 `SemanticSearchHelper.shouldAbortPreVectorizationEncodeInCoroutine` / `shouldStopPreVectorizationEncodeNow` 改调 `PreVecWorkBlockers.isBlockedByMainLlmModelLoad()`。 **BUILD** → **QA**

## 4. 编译 + 单测验证

- [x] 4.1 `./gradlew :app:assembleRelease` 编译通过。 **BUILD**
- [x] 4.2 `./gradlew :app:testDebugUnitTest --tests "com.xmankevin.lightspot.data.llm.*" --tests "com.xmankevin.lightspot.data.llm.prevec.*"` 全绿。 **BUILD**

## 5. 诊断日志（Solution 2，观察 Bug A 用）

- [x] 5.1 `ForegroundBatchWorkSession.runWithBatchLease` 加 lease acquire / work returned / CancellationException 三处 `Log.i`/`Log.w` 诊断日志（含 taskId、isActive、cancelRequested、processed、outcome）。 **BUILD**
- [x] 5.2 `AiInsightBatchScheduler.runBatchWorker` 加 work entered / break stale / work exit 三处 `Log.i`/`Log.w` 诊断日志（含 batchId、workerGen、currentGen、stale、workQueueSize、processed、outcome）。 **BUILD**
