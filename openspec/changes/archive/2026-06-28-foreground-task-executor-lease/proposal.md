## Why

同为云端时，批量 AI 速览与每日简报等前台任务出现「列表排队」与真实 HTTP/推理执行脱节：速览 batch 绕过 `reportCloudTask` 裸跑云端请求，多摘要入队后抢先 `taskStarted`，协调器 running 组与租约不一致。

## What Changes

- 引入 `ForegroundTaskExecutor` 作为前台 AI 唯一执行门禁（`awaitTurn` / `runWithLease` / batch `acquireTurn`）。
- `InferenceTaskCoordinator` 增加前台租约 API；任意前台任务互斥（不再按云端/端侧双 lane 分裂）。
- `LlmTaskRouter` 消灭 `reportToInferenceTaskList=false` 裸 HTTP；云端路径统一 `ensureTurnOrHeld` / `runWithLease`。
- `OnDeviceTaskQueue`、`SummaryHelper`、播客、`AiProfileScheduler`、云端 AI 搜索经依赖注入使用 executor。
- 单测：租约串行、依赖链、running 组不变量。
- **不修改版本字段**（本次未明示 bump）。
- README / UPGRADE 并入 1.4.6.20 段落说明前台租约行为。

## Capabilities

### Modified Capabilities

- `ai-task-orchestration`: 前台执行租约、统一互斥、业务层不得抢先 Running。

## Impact

- `ForegroundTaskExecutor.kt`（新）
- `InferenceTaskCoordinator.kt`, `LlmTaskRouter.kt`, `OnDeviceTaskQueue.kt`
- `HomeViewModel.kt`, `HomeViewModelDependencies.kt`, `SummaryHelper.kt`
- `AiProfileScheduler.kt`, `PodcastService.kt`, `AppContainer.kt`
- 协调器/租约相关单元测试
