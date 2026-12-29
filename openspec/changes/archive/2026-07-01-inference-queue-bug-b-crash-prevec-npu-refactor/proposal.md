## Why

`2026-07-01-inference-queue-parallelism-and-layering` 归档后真机验证发现三个后续问题：

1. **Bug B（AI 速览 38 秒空窗）**：AI 速览 batch worker 因「skip no-success / skip empty」空退后，任务被 `requeueForegroundBatchAfterEmptyWorkerAbort` 重新入队，但未立即通知后台调度恢复，只能等待外部触发（如 `main-llm-load-end`），实测出现 38 秒空窗期任务卡在排队中无进展。
2. **LazyColumn key 重复 crash**：AI 速览 batch 任务在竞态下可同时出现在 `runningTasks` 与 `queuedTasks`（或历史预览与运行态），`toForegroundStructure` 未做去重，导致 `LazyColumn` 使用 `inf_fg_$taskId` 作为 key 时抛 `IllegalArgumentException: Key was already used`，应用闪退。
3. **预向量化 NPU 争用判定分散**：`AppContainer.preVecEmbeddingTouchesNpu` + `AppContainer.isMainLlmModelLoadActive()` 的 NPU 争用判定散落在 `AppContainer`、`PreVecWorkBlockers`、`SemanticSearchHelper` 三处，且 `preVecEmbeddingTouchesNpu` 状态归属在 `AppContainer` 而非预向量化模块，违反单一来源原则；当预向量化 embedding 后端为 CPU/OpenCL 时，主 LLM 模型加载期间仍无条件暂停预向量化，造成不必要的中断。

## What Changes

- **Bug B 根治**：`InferenceTaskCoordinator.requeueForegroundBatchAfterEmptyWorkerAbort` 在重新入队后立即调用 `backgroundWorkStateNotifier?.invoke("batch-requeue-after-empty-abort")`，触发 `resumeSchedule`，消除空窗等待外部触发的依赖。
- **LazyColumn key 重复 crash 根治**：
  - `InferenceTaskStateManager.enqueueForegroundTask` 入口守卫：taskId 已在 running 或 queued 时丢弃重复入队并记录 warning 日志。
  - `InferenceTaskListQueueBindings.toForegroundStructure` 防御去重：`runningTaskIds` 去重，`queuedTaskIds` 去重且过滤掉已在 running 的 taskId，保证 UI 侧同一 taskId 不会同时出现在 running 与 queued。
- **预向量化 NPU 争用判定单一来源重构**：
  - `PreVecWorkBlockers` 接管 `embeddingTouchesNpu` 状态（`@Volatile var embeddingTouchesNpu`，private set），提供 `refreshEmbeddingTouchesNpu(dataStore)` 从 `OnDeviceLlmDataStore.embeddingBackendMode` 解析。
  - `PreVecWorkBlockers.isBlockedByMainLlmModelLoad()` 作为 NPU 争用判定的单一来源（`AppContainer.isMainLlmModelLoadActive() && embeddingTouchesNpu`）。
  - `AppContainer` 删除 `preVecEmbeddingTouchesNpu` 字段和 `refreshPreVecEmbeddingTouchesNpu()`，`setMainLlmModelLoadActive` 与 `embeddingBackendMode.collect` 改为委托 `PreVecWorkBlockers`。
  - `SemanticSearchHelper` 的 `shouldAbortPreVectorizationEncodeInCoroutine` / `shouldStopPreVectorizationEncodeNow` 改为调 `PreVecWorkBlockers.isBlockedByMainLlmModelLoad()`。
  - 效果：当预向量化 embedding 后端为 CPU/OpenCL 时，主 LLM 模型加载期间预向量化不再被无条件暂停，可低优先级继续运行。

## Impact

- 影响能力：`ai-task-orchestration`、`inference-task-list-ui`、`pre-vectorization-runtime`。
- 无 schema 变更，无版本字段变更。
- 本次为已归档 change 的后续 bug 修复 + 架构收敛，跳过 Phase 3-6，直接 Phase 7 sync + archive + commit。
